package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.HeatCell
import com.qingjizhang.app.data.HeatMetric
import com.qingjizhang.app.data.HeatmapModel
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalAppColors
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money
import java.time.LocalDate

// 格子几何：13dp 方块 + 3dp 缝（pitch 16dp）。再小就点不准，再大 53 列要滚很远。
private val HeatCellDp = 13.dp
private val HeatGapDp = 3.dp
private val HeatGutterDp = 18.dp
private val HeatMonthBandDp = 15.dp

/**
 * v2.44.0：格子向下长出的「柱身」高度。
 *
 * 为什么只有 4dp：格子本身才 13dp，柱身再高就会盖住下一行（行距只有 16dp）。
 * 4dp 刚好吃掉 3dp 的缝隙并在视觉上「托出一块厚度」，又不会糊到邻居。
 */
private val HeatLiftDp = 4.dp

/** 四档渐变的插值权重：0 档单独用底色，1~4 档由底色往品牌色走 */
private val HeatSteps = floatArrayOf(0f, 0.30f, 0.54f, 0.78f, 1f)

/**
 * 一年记账热力图（v2.24）。
 *
 * 抄的是厘米记账 `ReportHeatmapKt` 的**规则**，不是像素：
 * - 颜色由 **P95 繁忙阈值** 分 5 档（见 [HeatmapModel.levelOf]），不是除以最大值；
 * - 指标切换（金额 / 笔数）是**逐格颜色 lerp**，不重建网格 —— 重建会闪一下白；
 * - 月份标记只保留「换月那一列」，前两个挨太近就丢掉第一个，否则标签叠字。
 *
 * 手机上 53 列铺不下，所以整块**横向滚动**并默认停在最右侧（最近的日子）。
 * 点有记录的格子 → 跳那天的账单列表。
 */
@Composable
fun HeatmapChart(
    model: HeatmapModel,
    metric: HeatMetric,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val textMeasurer = rememberTextMeasurer()
    val base = FieldBg
    val subColor = Sub
    val motion = LocalAppMotion.current

    fun colorOf(level: Int): Color =
        if (level <= 0) base else lerp(base, c.primary, HeatSteps[level.coerceIn(0, 4)])

    // 指标切换时同一格从「金额档颜色」插到「笔数档颜色」
    val mix by animateFloatAsState(
        targetValue = if (metric == HeatMetric.AMOUNT) 0f else 1f,
        animationSpec = motion.quick(420),
        label = "heatMetric"
    )

    val scroll = rememberScrollState()
    val today = remember { LocalDate.now() }
    // 默认停到最右边（今天）。要等宽度量出来再滚，否则 maxValue 还是 0
    LaunchedEffect(model.weeks, scroll.maxValue) {
        if (model.weeks > 0 && scroll.maxValue > 0) scroll.scrollTo(scroll.maxValue)
    }

    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            // v2.28.0：口径写清楚是「近一年」——格子铺的是今天往前 365 天，
            // 不是自然年 1 月 1 日到今天。写「全年」会让人对着 1 月的数字莫名其妙。
            Text(
                if (metric == HeatMetric.AMOUNT) "近一年支出 " + Money.withSymbol(model.totalAmountCents)
                else "近一年 " + model.totalCount + " 笔",
                fontSize = TypeScale.title,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
            Spacer(Modifier.weight(1f))
            Text("记账 ${model.activeDays} 天", fontSize = TypeScale.caption, color = Sub)
        }

        if (model.isEmpty) {
            // v2.73.0：空态统一走 InlineEmpty（原来是 110dp 定高 Box + 一行灰字）
            InlineEmpty(
                icon = Icons.Rounded.GridOn,
                title = "还没有可以铺进热力图的数据",
                hint = "记几笔之后这里会按天亮起来"
            )
            return@Column
        }

        Spacer(Modifier.height(10.dp))

        // 一整年的列宽（dp）：左侧星期栏 + 每周一格
        val contentWidth = HeatGutterDp +
            (HeatCellDp + HeatGapDp) * model.weeks.coerceAtLeast(1) + 4.dp

        // v2.74.0（无障碍）：格子是 drawRoundRect 画的，一个语义节点都没有 —— 读屏走过去是空白。
        // 挂一句整体结论（多少天有记录 / 多少笔 / 合计多少），逐格点按本身靠坐标，读屏无法替代。
        val heatA11y = buildString {
            append("记账热力图，")
            append(model.activeDays).append(" 天有记录，共 ")
            append(model.totalCount).append(" 笔")
            if (metric == HeatMetric.AMOUNT) {
                append("，合计 ").append(Money.withSymbol(model.totalAmountCents))
            }
            append("。左右滑动查看每日明细")
        }

        Box(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(scroll)
        ) {
            Canvas(
                Modifier
                    .semantics { contentDescription = heatA11y }
                    // 关键：在 horizontalScroll 里必须给**确定宽度**，
                    // 用 fillMaxWidth 只会拿到视口宽度，超出部分直接被裁掉、滚不动
                    .width(contentWidth)
                    // v2.44.0：高度多留 HeatLiftDp，给格子下面的「柱身」腾地方
                    .height(HeatMonthBandDp + HeatCellDp * 7 + HeatGapDp * 6 + HeatLiftDp)
                    .pointerInput(model) {
                        // PointerInputScope 本身就是 Density，直接在这里换算，
                        // 别把密度写死成 1f —— 那样在所有真机上都点不准
                        val pitch = (HeatCellDp + HeatGapDp).toPx()
                        val gutter = HeatGutterDp.toPx()
                        val band = HeatMonthBandDp.toPx()
                        detectTapGestures { pos ->
                            if (pos.x < gutter || pos.y < band) return@detectTapGestures
                            val week = ((pos.x - gutter) / pitch).toInt()
                            val day = ((pos.y - band) / pitch).toInt()
                            if (day !in 0..6 || week < 0 || week >= model.weeks) return@detectTapGestures
                            val cell = model.cells.getOrNull(week * 7 + day) ?: return@detectTapGestures
                            if (cell.count > 0 || cell.amountCents > 0L) onDayClick(cell.date)
                        }
                    }
            ) {
            val cell = HeatCellDp.toPx()
            val gap = HeatGapDp.toPx()
            val pitch = cell + gap
            val gutter = HeatGutterDp.toPx()
            val band = HeatMonthBandDp.toPx()
            val radius = CornerRadius(cell * 0.28f, cell * 0.28f)

            // 星期标签：只画一/三/五/日，7 行全画会挤成一片
            listOf(0 to "一", 2 to "三", 4 to "五", 6 to "日").forEach { (row, label) ->
                val layout = textMeasurer.measure(label, TextStyle(fontSize = TypeScale.caption, color = subColor))
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(
                        x = (gutter - layout.size.width) / 2f,
                        y = band + row * pitch + (cell - layout.size.height) / 2f
                    )
                )
            }

            // 月份标记
            model.marks.forEach { mark ->
                val layout = textMeasurer.measure(mark.label, TextStyle(fontSize = TypeScale.caption, color = subColor))
                drawText(textLayoutResult = layout, topLeft = Offset(gutter + mark.week * pitch, 0f))
            }

            // 格子（v2.44.0：立体柱 —— 顶面 + 柱身 + 顶部高光，像一排天际线）
            val liftPx = HeatLiftDp.toPx()
            model.cells.forEach { heat ->
                val x = gutter + heat.week * pitch
                val y = band + heat.day * pitch
                val lvAmount = model.levelOf(heat, HeatMetric.AMOUNT)
                val lvCount = model.levelOf(heat, HeatMetric.COUNT)
                val amountColor = colorOf(lvAmount)
                val countColor = colorOf(lvCount)
                val face = when {
                    mix <= 0f -> amountColor
                    mix >= 1f -> countColor
                    else -> lerp(amountColor, countColor, mix)
                }
                // 档位也要跟着 mix 插值，柱子高度才不会在切换指标时跳一下
                val level = lvAmount + (lvCount - lvAmount) * mix
                // 0 档（当天没记账）不长柱子：空日子应该是一片平地面，不是一排矮墩
                val lift = if (level <= 0.01f) 0f else liftPx * (level / 4f)

                if (lift > 0.05f) {
                    // 柱身：顶面同色的半透明版。用 alpha 而不是 lerp 到黑 ——
                    // 深色主题下 lerp 到黑会变成一块看不清的黑柱
                    val sideW = cell * 0.64f
                    drawRoundRect(
                        color = face.copy(alpha = 0.55f),
                        topLeft = Offset(x + (cell - sideW) / 2f, y + cell * 0.72f),
                        size = Size(sideW, lift + cell * 0.28f),
                        cornerRadius = CornerRadius(cell * 0.16f, cell * 0.16f)
                    )
                }

                drawRoundRect(
                    color = face,
                    topLeft = Offset(x, y),
                    size = Size(cell, cell),
                    cornerRadius = radius
                )
                // 顶面高光：一条贴着上沿的亮线。没有它，柱身看起来像「拖影」；
                // 有了才读成「一块有厚度的方柱被光打到上面」
                if (level > 0.01f) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.16f + 0.10f * (level / 4f)),
                        topLeft = Offset(x + cell * 0.16f, y + cell * 0.12f),
                        size = Size(cell * 0.68f, cell * 0.16f),
                        cornerRadius = CornerRadius(cell * 0.08f, cell * 0.08f)
                    )
                }
                // 今天描一圈品牌色，不填色（填色会盖掉档位信息）
                if (heat.date == today) {
                    drawRoundRect(
                        color = c.primary,
                        topLeft = Offset(x, y),
                        size = Size(cell, cell),
                        cornerRadius = radius,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }
        }
        }

        Spacer(Modifier.height(9.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("少", fontSize = TypeScale.caption, color = Sub)
            Spacer(Modifier.size(5.dp))
            repeat(5) { lv ->
                Canvas(Modifier.size(11.dp)) {
                    drawRoundRect(
                        color = colorOf(lv),
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(size.width * 0.28f, size.width * 0.28f)
                    )
                }
                Spacer(Modifier.size(3.dp))
            }
            Text("多", fontSize = TypeScale.caption, color = Sub)
            Spacer(Modifier.weight(1f))
            Text(
                if (metric == HeatMetric.AMOUNT) "P95 " + Money.withSymbol(model.busyAmountCents) + " / 天"
                else "P95 " + model.busyCount + " 笔 / 天",
                fontSize = TypeScale.caption,
                color = Sub
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            "颜色按「日常水平（P95）」分档，不按最高的一天——否则一笔房租就把整年压成白色。",
            fontSize = TypeScale.caption,
            color = Sub,
            lineHeight = 15.sp
        )
    }
}
