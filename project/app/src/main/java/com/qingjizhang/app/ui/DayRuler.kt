package com.qingjizhang.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 日牌堆的刻度尺（v2.88.0）。
 *
 * 结构照存根的「一把尺子」：**指针不动，动的是尺子**。这一天固定在屏幕中央，
 * 拖动时整条刻度平移，读起来是「我在翻日子」而不是「我在拖游标」。
 *
 * 尺寸（设计稿实测）：1 天 = 38dp、每天 5 小格 = 7.6dp；长刻度 12dp、短刻度 5dp、宽 1dp。
 * 数字 11sp，选中的那天 17sp 加粗 —— 正好是 [TypeScale] 的 caption / title 两档，
 * 不额外引入字号（见 TypeScaleTest）。
 *
 * 一天 5 格是刻意的：4 格读起来像「一天四段」，5 格是「手指滑过一小段」的节奏。
 */
private val DayWidth = 38.dp
private val RulerHeight = 56.dp

@Composable
fun DayRuler(
    days: List<java.time.LocalDate>,
    /** 全局浮点索引（0 = 窗口第一天），与牌堆共用同一个值 */
    dayIndex: Float,
    /** 有账单的日子：数字下方点一个小圆点 */
    marked: Set<java.time.LocalDate>,
    today: java.time.LocalDate,
    /** 拖动中：直接写浮点索引（跟手） */
    onScrub: (Float) -> Unit,
    /** 松手：外面据此吸附到最近的一天 */
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val tickLong = Ink.copy(alpha = 0.22f)
    val tickShort = Ink.copy(alpha = 0.11f)
    val numColor = Sub
    val numOnColor = Ink
    val dotColor = Primary.copy(alpha = 0.55f)
    val dayPx = with(density) { DayWidth.toPx() }
    val longTickH = with(density) { 12.dp.toPx() }
    val shortTickH = with(density) { 5.dp.toPx() }
    val numTop = with(density) { 20.dp.toPx() }
    val dotTop = with(density) { 44.dp.toPx() }
    val monthTop = with(density) { 32.dp.toPx() }
    val onStyle = TextStyle(fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = numOnColor)
    val offStyle = TextStyle(fontSize = TypeScale.caption, color = numColor)
    val monthStyle = TextStyle(fontSize = TypeScale.caption, color = numColor)
    val onIdx = dayIndex.roundToInt()
    // 拖动起点要读「最新」的索引，不能读 lambda 创建时捕获的那个
    val latestIndex = rememberUpdatedState(dayIndex)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(RulerHeight)
            // ⚠️ 只有横向占优才吃手势：否则首页就滑不动了（这是牌堆最大的坑）
            .pointerInput(days.size) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // ⚠️ 必须在这里快照起点：pointerInput 的 lambda 只创建一次，
                    // 直接读外部 dayIndex 拿到的是首次组合的值，第二次拖动会跳回去
                    val startIndex = latestIndex.value
                    val slop = viewConfiguration.touchSlop
                    var acc = 0f
                    var totalX = 0f
                    var totalY = 0f
                    var lastX = down.position.x
                    var locked: Boolean? = null
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        val dx = ch.position.x - lastX
                        lastX = ch.position.x
                        totalX += dx
                        totalY = ch.position.y - down.position.y
                        if (locked == null && (abs(totalX) > slop || abs(totalY) > slop)) {
                            // 1.2 是设计稿给的判定比：接近 45° 时仍然让给竖滚
                            locked = abs(totalX) > abs(totalY) * 1.2f
                        }
                        if (locked == true) {
                            ch.consume()
                            acc += dx
                            onScrub(startIndex - acc / dayPx)
                        }
                        if (!ch.pressed) break
                    }
                    if (locked == true) onScrubEnd()
                }
            }
    ) {
        val offset = size.width / 2f - (dayIndex + 0.5f) * dayPx
        // 只画看得见的那些：窗口 56 天 × 5 格 = 280 根刻度，全画每帧都在白跑
        val span = ceil(size.width / 2f / dayPx).toInt() + 2
        val from = floor(dayIndex).toInt() - span
        val to = floor(dayIndex).toInt() + span
        for (i in from..to) {
            if (i < 0 || i > days.lastIndex) continue
            val x = offset + i * dayPx
            if (x < -dayPx || x > size.width + dayPx) continue
            val cx = x + dayPx / 2f
            // 长刻度
            drawRect(
                color = tickLong,
                topLeft = Offset(cx - 0.5f, 4.dp.toPx()),
                size = Size(1.dp.toPx(), longTickH)
            )
            // 4 根短刻度
            for (j in 1..4) {
                val sx = x + j * (dayPx / 5f)
                drawRect(
                    color = tickShort,
                    topLeft = Offset(sx - 0.5f, 7.dp.toPx()),
                    size = Size(1.dp.toPx(), shortTickH)
                )
            }
            val d = days[i]
            val on = i == onIdx
            val layout = measurer.measure(
                text = d.dayOfMonth.toString(),
                style = if (on) onStyle else offStyle
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(cx - layout.size.width / 2f, numTop)
            )
            // 每月 1 号在数字下面带一行月份：跨月拖动时 11 月和 12 月的「1 号」才不会看混
            if (d.dayOfMonth == 1) {
                val m = measurer.measure(text = (d.monthValue.toString() + "月"), style = monthStyle)
                drawText(
                    textLayoutResult = m,
                    topLeft = Offset(cx - m.size.width / 2f, monthTop)
                )
            }
            if (marked.contains(d)) {
                drawCircle(
                    color = dotColor,
                    radius = 1.5.dp.toPx(),
                    center = Offset(cx, dotTop)
                )
            }
        }
    }
}
