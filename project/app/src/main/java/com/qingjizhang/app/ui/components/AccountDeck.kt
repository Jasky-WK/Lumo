package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import com.qingjizhang.app.ui.theme.Deck
import com.qingjizhang.app.ui.theme.LocalAppMotion
import kotlin.math.roundToInt

/**
 * 卡堆的几何（v2.90.0）。单位无关 —— 传 px 就是 px，传 dp 值就是 dp。
 *
 * 抽出来单独一个 object 是为了**能被单测**：卡堆的位置一旦算错，
 * 表现是「卡重叠成一坨」或者「中间空一大块」，截图才能发现，太晚。
 * 所有函数都满足：`sel == null` 时退化成「每张露一个 [step]」的普通叠卡。
 */
internal object DeckGeometry {

    /**
     * 除选中项外**最后一张**的下标 —— 抽出态里它留一个 [step] 的头，让人看得出这叠还剩几张。
     * 没有选中项、或整组只有一张时返回 -1。
     */
    fun headIndex(count: Int, sel: Int?): Int =
        if (sel == null || count < 2) -1 else if (sel == count - 1) count - 2 else count - 1

    /** 第 [i] 张卡的目标 top */
    fun top(i: Int, sel: Int?, step: Float, cardH: Float, pile: Float, gap: Float): Float {
        if (sel == null) return i * step
        if (i == sel) return 0f
        // 其余卡按「排除选中项之后的序号」依次压下去
        var k = 0
        for (j in 0 until i) if (j != sel) k++
        return cardH + gap + k * pile
    }

    /** 整组的高度 */
    fun height(count: Int, sel: Int?, step: Float, cardH: Float, pile: Float, gap: Float): Float {
        if (sel == null) return step * count
        // 抽出卡 + 空隙 + (n-2) 条色带 + 堆底露出的一个头
        return if (count >= 2) cardH + gap + pile * (count - 2) + step else cardH
    }

    /**
     * 第 [i] 张卡左右各内缩多少。
     *
     * 收起态用 [layerInset] × 层号（差 1dp 才看得出「一张压一张」）；
     * 抽出态里色带统一用 [pileInset] 且**完全等宽** —— 留层间差会让左边缘出现阶梯。
     *
     * v2.99.0：堆底露头的那张（[head]）**不内缩**。存根的色带摞是缩进去的一摞，
     * 但最底下露头的那张是整卡宽 —— 少了这一条例外，摞底会像被削掉一截。
     */
    fun inset(i: Int, sel: Int?, head: Int, layerInset: Float, pileInset: Float): Float = when {
        sel == null -> layerInset * i
        i == sel -> 0f
        i == head -> 0f
        else -> pileInset
    }
}

/**
 * 账户页的「一叠卡」（v2.90.0）。
 *
 * ## 为什么必须自定义 Layout
 * Compose 里没有「子项互相重叠、但整体只露 46dp」的容器：
 * - `Modifier.offset` 不改变布局占位，父容器仍按整卡高累加；
 * - `Column` 会按每张卡的真实高度撑开，一屏只能放两张。
 *
 * 所以这里统一把每张卡 **measure 成 (宽, [Deck.CardH])**，再按 [Deck.Step] 依次 `place`。
 * 后放置的天然画在上面 —— 卡堆的层序就是这么来的，不需要额外的 z。
 *
 * ## 抽出的语义（**只在组内**）
 * 点本组某一张 → 它移到组顶、完整展开；**本组其余卡**压成 [Deck.Pile] 的色带、
 * 堆底那张留 [Deck.Step] 的头。其他分组一点不动：它们根本不在这个 Layout 里。
 *
 * ## 位置也要动画
 * 容器高度用 `layout(w, h)` 直接给（`layout()` 里不能跑动画），卡片位置由同一个 `progress` 插值，
 * 否则会出现「容器在长、卡在瞬移」。`progress` 的起点是上一次**稳定**的 selected，
 * 连续点两张不同的卡、或者中途收回，都不会跳回原位重来。
 *
 * ## v2.94：高度也由这里接管（对齐存根「顶边固定、只往下长」）
 * 选中的那张不是「换一张高卡」，而是**顶边钉在 0、底边从 [Deck.Step] 放到 [Deck.CardH]**。
 * 子项自己的 `Modifier.height` 会被这里下发的 `Constraints` 夹住，所以生长过程是连续的、
 * 不需要 AccountCard 知道进度。
 *
 * ⚠️ `progress.value` 只能在 **measure 阶段**读。放在 composition 里读，每帧都会重组
 * 整叠卡（19 张卡的文字全部重排）—— 那是 v2.92「卡顿」的头号来源。
 */
@Composable
fun AccountDeck(
    /** 本组账户数 */
    count: Int,
    /** 被抽出的那张在组内的下标；null = 全部收起 */
    selected: Int?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val motion = LocalAppMotion.current

    // 上一次动画结束时的选中项 = 插值起点
    var fromSel by remember { mutableStateOf<Int?>(null) }
    var lastSel by remember { mutableStateOf<Int?>(null) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(selected) {
        fromSel = lastSel
        progress.snapTo(0f)
        progress.animateTo(1f, motion.deckExpand())
        lastSel = selected
    }

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
        content = content
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val cardH = Deck.CardH.toPx()
        val step = Deck.Step.toPx()
        val pile = Deck.Pile.toPx()
        val gap = Deck.PileGap.toPx()
        val layerInset = Deck.LayerInset.toPx()
        val pileInset = Deck.PileInset.toPx()

        // ⚠️ 在这里读动画值：只 invalidate measure，不触发重组
        val t = progress.value
        val from = fromSel
        val to = selected

        // 堆底那张始终留一个卡头，让人看得出这一叠还剩几张
        val headFrom = DeckGeometry.headIndex(count, from)
        val headTo = DeckGeometry.headIndex(count, to)

        // 每张卡在某个选中状态下的高度：选中=整卡，堆底=卡头，其余=压条
        fun targetH(i: Int, sel: Int?): Float = when {
            sel == null -> step
            i == sel -> cardH
            i == DeckGeometry.headIndex(count, sel) -> step
            else -> pile
        }

        // ⚠️ 宽度一律按 w 测量，**不随内缩插值**（内缩走绘制层的 scaleX）。
        // 高度则必须逐张下发：生长动画期间只有 from / to 两张的约束会变，
        // 其余卡约束与上一帧完全相同，LayoutNode 会跳过重测。
        val placeables = measurables.mapIndexed { i, m ->
            val hf = targetH(i, from)
            val ht = targetH(i, to)
            val h = (hf + (ht - hf) * t).roundToInt().coerceAtLeast(1)
            m.measure(Constraints(minHeight = h, maxHeight = h, maxWidth = w))
        }

        val hFrom = DeckGeometry.height(count, from, step, cardH, pile, gap)
        val hTo = DeckGeometry.height(count, to, step, cardH, pile, gap)
        val h = (hFrom + (hTo - hFrom) * t).roundToInt().coerceAtLeast(1)

        layout(w, h) {
            placeables.forEachIndexed { i, p ->
                val iFrom = DeckGeometry.inset(i, from, headFrom, layerInset, pileInset)
                val iTo = DeckGeometry.inset(i, to, headTo, layerInset, pileInset)
                val inset = iFrom + (iTo - iFrom) * t

                val yFrom = DeckGeometry.top(i, from, step, cardH, pile, gap)
                val yTo = DeckGeometry.top(i, to, step, cardH, pile, gap)
                val y = (yFrom + (yTo - yFrom) * t).roundToInt()

                // 内缩 → 等比压窄（以顶部中心为轴，所以左右各让一半，圆角也跟着收）
                val sx = if (w > 0) ((w - inset * 2f) / w).coerceIn(0.2f, 1f) else 1f
                // 抽出的那张必须压在同组所有卡上面。用一个远大于 count 的 z：
                // 组内账户数不受限（19 个账户能全在一组），用 count 当梯子会翻车
                p.placeWithLayer(0, y, zIndex = if (i == to) 1000f else i.toFloat()) {
                    scaleX = sx
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
            }
        }
    }
}
