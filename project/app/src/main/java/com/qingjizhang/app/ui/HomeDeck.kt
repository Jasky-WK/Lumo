package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.ui.components.AmountText
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Line
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.PrimaryBg
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.vm.DeckDay
import kotlin.math.abs
import kotlin.math.roundToInt
import java.time.LocalDate

/** 牌与牌之间的角度 / 缩放（设计稿实测：每层 8.6°、−3%）。 */
private const val DeckAnglePerLayer = 8.6f
private const val DeckScalePerLayer = 0.030f
private val DeckCardW = 176.dp
private val DeckCardH = 240.dp

/**
 * 日牌堆的拖动状态（v2.88.0）。
 *
 * 牌堆和刻度尺**共用同一个浮点索引**，互为镜像：拖尺子时卡跟着转，拖卡时尺子跟着走。
 * 索引是「窗口内第几天」，不是日期 —— 日期每次从 `firstDay + index` 算，
 * 这样跨月、跨年都不用特殊处理。
 */
class DeckScrubState(
    private val minIndex: Int,
    private val maxIndex: Int,
    initial: Int
) {
    internal var float by mutableFloatStateOf(initial.toFloat().coerceIn(minIndex.toFloat(), maxIndex.toFloat()))

    /** 当前停在哪一天（四舍五入后的整数索引） */
    val index: Int get() = float.roundToInt().coerceIn(minIndex, maxIndex)

    fun dragTo(v: Float) {
        float = v.coerceIn(minIndex.toFloat(), maxIndex.toFloat())
    }
}

@Composable
fun rememberDeckScrubState(days: Int, initial: Int): DeckScrubState {
    // min/max 由窗口长度决定；initial 只取一次
    return remember(days) { DeckScrubState(0, (days - 1).coerceAtLeast(0), initial) }
}

/**
 * 首页日牌堆（v2.88.0）。
 *
 * 一张当日票在最前，相邻 8 天在身后扇形展开（`transformOrigin` 在**底边中点**，
 * 所以是「一叠牌摊在桌上」而不是绕中心旋转）。只给最前那张画内容 ——
 * 露出的窄边里塞半截字最难看。
 *
 * 左右拖 = 翻日子，和下面的 [DayRuler] 是同一个 `float`；松手由宿主吸附到整数。
 * 点卡面进那天的账单明细。
 */
@Composable
fun HomeDeck(
    days: List<LocalDate>,
    dayMap: Map<LocalDate, DeckDay>,
    scrub: DeckScrubState,
    today: LocalDate,
    titleOf: (Txn) -> String,
    onOpenDay: (LocalDate) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val anchor = scrub.index
    val half = 4
    Box(
        modifier
            .fillMaxWidth()
            .height(DeckCardH + 12.dp + 56.dp)
    ) {
        // ---- 牌堆本体 ----
        Box(
            Modifier
                .fillMaxWidth()
                .height(DeckCardH)
                // ⚠️ 横向占优才接管；否则首页竖滚会被牌堆吃掉（最大的坑）
                .pointerInput(days.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slop = viewConfiguration.touchSlop
                        val dayPx = 38.dp.toPx()
                        // ⚠️ 起点快照：acc 是「整个手势」的累积位移，如果拿实时的 scrub.float
                        // 去减，会把手势里已经减掉的部分再减一次 —— 拖一格跳三格
                        val startFloat = scrub.float
                        var acc = 0f
                        var totalX = 0f
                        var totalY = 0f
                        var lastX = down.position.x
                        var locked: Boolean? = null
                        var moved = 0f
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            val dx = ch.position.x - lastX
                            lastX = ch.position.x
                            totalX += dx
                            totalY = ch.position.y - down.position.y
                            moved = maxOf(moved, abs(totalX))
                            if (locked == null && (abs(totalX) > slop || abs(totalY) > slop)) {
                                locked = abs(totalX) > abs(totalY) * 1.2f
                            }
                            if (locked == true) {
                                ch.consume()
                                acc += dx
                                scrub.dragTo(startFloat - acc / dayPx)
                            }
                            if (!ch.pressed) break
                        }
                        if (locked == true) {
                            onScrubEnd()
                        } else if (moved < slop) {
                            // 没拖动 = 点了一下卡面：进这一天的账单
                            days.getOrNull(scrub.index)?.let(onOpenDay)
                        }
                    }
                }
        ) {
            for (k in -half..half) {
                val idx = anchor + k
                if (idx < 0 || idx > days.lastIndex) continue
                val date = days[idx]
                // d = 这张牌离指针多远（浮点，跟手连续）
                val d = (idx - scrub.float)
                val ad = abs(d)
                if (ad > 4.8f) continue
                val isFocus = ad < 0.5f
                val layerAlpha = if (ad <= 3f) 1f else (1f - (ad - 3f) * 0.32f).coerceAtLeast(0.4f)
                val day = dayMap[date]
                val shape = ContShapes.of(Radius.card)
                // v2.98.0：整叠牌共用一条「票头」色带 —— 正面最实，越远越淡。
                // 有账的那天用主色，没账的那天用灰，一眼能分出「哪天记过」。
                val hasRecords = day != null && day.count > 0
                val bandAlpha = if (isFocus) 1f else (0.62f - ad * 0.10f).coerceIn(0.22f, 0.62f)
                Box(
                    Modifier
                        // 贴顶：下面 68dp 要留给尺子，牌不能压到刻度上
                        .align(Alignment.TopCenter)
                        .size(DeckCardW, DeckCardH)
                        .zIndex(900f - ad * 10f)
                        .graphicsLayer {
                            rotationZ = d * DeckAnglePerLayer
                            val s = 1f - minOf(ad, 4f) * DeckScalePerLayer
                            scaleX = s
                            scaleY = s
                            alpha = layerAlpha
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                        .shadow(
                            elevation = if (isFocus) 16.dp else 10.dp,
                            shape = shape,
                            clip = false
                        )
                        .clip(shape)
                        .background(CardWhite)
                        // v2.89.0：一叠「白纸」的问题不在内容而在纸本身 ——
                        // 先给每张牌一层极淡的竖向纸纹（底部略暗），主题无关，深色下也成立
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Ink.copy(alpha = 0.022f)
                            )
                        )
                        .then(
                            // 越远越深一档：读作「一叠同一种纸」，不是五种彩色。
                            // v2.98.0：压得比原来浅 —— 叠了四层之后整条边会发闷发脏，
                            // 层次交给色带和阴影去讲，纸面保持干净
                            if (ad < 0.05f) Modifier
                            else Modifier.background(Ink.copy(alpha = minOf(ad, 4f) * 0.022f))
                        )
                ) {
                    // 票头色带：直角满宽，交给外层卡的圆角去裁（账户卡面同一条规矩）
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(if (isFocus) 5.dp else 4.dp)
                            .background(
                                (if (hasRecords) Primary else Sub2).copy(alpha = bandAlpha)
                            )
                    )
                    if (isFocus) {
                        DeckCardFace(
                            date = date,
                            day = day,
                            today = today,
                            titleOf = titleOf,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        // v2.99.0：背面牌的小字加回来（v2.98 删掉是因为 v2.89 的字会被切成半截）。
                        //
                        // 根因不是「不该画字」，是**字放错了位置**：扇形绕底边中点转，前面那张正好盖住
                        // 内侧，露出来的只有外侧那条窄边 —— 顶边处最宽（ad=1 约 36dp），往底部收成 0。
                        // v2.89 把「日期 + 当日支出」写在卡的左上角（内侧），于是只剩半截「8E」。
                        // 现在把字钉在**外侧窄边里**（d>0 靠右、d<0 靠左），并且只写「日 + 周」这种
                        // 一两个字就能读完的内容 —— 30dp 宽也读得完整。
                        DeckCardBack(
                            date = date,
                            hasRecords = hasRecords,
                            outerEnd = d > 0f,
                            alpha = (0.72f - ad * 0.08f).coerceIn(0.34f, 0.72f)
                        )
                    }
                }
            }
        }

        // ---- 指针：从卡内 8dp 穿到日期上沿 ----
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 56.dp - 14.dp)
                .width(3.dp)
                .height(38.dp)
                .clip(ContShapes.pill())
                .background(Primary)
        )

        // ---- 刻度尺 ----
        DayRuler(
            days = days,
            dayIndex = scrub.float,
            marked = dayMap.keys,
            today = today,
            onScrub = { scrub.dragTo(it) },
            onScrubEnd = onScrubEnd,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/** 卡面：日期 → 当日支出 → 笔数/收入 → 三笔样例。 */

/**
 * 牌堆里「背面的那张」上的小字（v2.99.0 恢复，v2.98 曾整块删掉）。
 *
 * 只画「日 + 周」两个字，钉在**外侧窄边**：扇形绕底边中点转，`d > 0` 的牌顶边往右甩，
 * 露出来的是它右侧那条边；`d < 0` 反之。字放在内侧会被前面那张盖成半截 —— v2.89 的教训。
 *
 * 为什么不写金额：那条窄边在顶边处也只有 30 多 dp、往底部收成 0，金额（`¥1,234.00`）
 * 无论如何摆都会溢出；日期数字 + 星期两个字正好读完，「哪天有账」交给票头色带。
 */
@Composable
private fun DeckCardBack(
    date: LocalDate,
    hasRecords: Boolean,
    /** true = 这张牌露的是右边（d > 0），字靠右上；false = 靠左上 */
    outerEnd: Boolean,
    alpha: Float
) {
    Box(
        Modifier
            .fillMaxSize()
            // 顶边 4dp 是票头色带，字从 14dp 往下起；左右只留 6dp，尽量贴着外侧边
            .padding(top = 14.dp, start = 6.dp, end = 6.dp)
            .graphicsLayer { this.alpha = alpha },
        contentAlignment = if (outerEnd) Alignment.TopEnd else Alignment.TopStart
    ) {
        Column(horizontalAlignment = if (outerEnd) Alignment.End else Alignment.Start) {
            Text(
                text = date.dayOfMonth.toString(),
                fontSize = TypeScale.title,
                fontWeight = FontWeight.Bold,
                color = if (hasRecords) Ink else Sub2,
                maxLines = 1
            )
            Text(
                text = "一二三四五六日"[date.dayOfWeek.value - 1].toString(),
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DeckCardFace(
    date: LocalDate,
    day: DeckDay?,
    today: LocalDate,
    titleOf: (Txn) -> String,
    modifier: Modifier = Modifier
) {
    val isToday = date == today
    // v2.98.0：顶部多了 5dp 票头色带，内容整体下移 6dp，别让日期贴着色带
    Column(modifier.padding(start = 15.dp, end = 15.dp, top = 20.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = buildString {
                    if (date.dayOfMonth == 1 || (isToday && date.dayOfMonth <= 7)) {
                        append(date.monthValue).append("月")
                    }
                    append(date.dayOfMonth).append("日 · 周")
                    append("一二三四五六日"[date.dayOfWeek.value - 1])
                },
                fontSize = TypeScale.caption,
                color = Sub
            )
            if (isToday) {
                Spacer(Modifier.width(6.dp))
                Text(
                    "今天",
                    fontSize = TypeScale.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = Primary,
                    modifier = Modifier
                        .clip(ContShapes.pill())
                        .background(PrimaryBg)
                        .padding(horizontal = 7.dp, vertical = 1.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("当日支出", fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.height(2.dp))
        if (day == null || day.count == 0) {
            Text("—", fontSize = TypeScale.display, fontWeight = FontWeight.Bold, color = Sub2)
            Spacer(Modifier.height(4.dp))
            Text(
                if (isToday) "今天还没记账" else "这天没有记录",
                fontSize = TypeScale.caption,
                color = Sub
            )
        } else {
            AmountText(
                cents = day.outCents,
                color = Ink,
                fontSize = TypeScale.display,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Row {
                Text("${day.count} 笔", fontSize = TypeScale.caption, color = Sub)
                if (day.inCents > 0L) {
                    Text(" · 收 ", fontSize = TypeScale.caption, color = Sub)
                    AmountText(
                        cents = day.inCents,
                        color = com.qingjizhang.app.ui.theme.Income,
                        fontSize = TypeScale.caption,
                        fontWeight = FontWeight.SemiBold,
                        forceSign = true
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        // 虚线撕口换成一条 1dp 浅实线：缺口在玻璃 / 深色主题下会露馅（v2.87 票根的教训）
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Line)
        )
        Spacer(Modifier.height(9.dp))
        if (day == null || day.samples.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (isToday) "点右下角 ＋ 记第一笔" else "",
                    fontSize = TypeScale.caption,
                    color = Sub
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                day.samples.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            titleOf(t),
                            fontSize = TypeScale.caption,
                            color = Sub2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = com.qingjizhang.app.util.Money.withSymbol(t.amountCents),
                            fontSize = TypeScale.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = if (t.type == com.qingjizhang.app.data.TxnType.EXPENSE) {
                                com.qingjizhang.app.ui.theme.Expense
                            } else Ink,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
