package com.qingjizhang.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.FieldBgAlt
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale

/**
 * 票根行的几何常量（v2.87.0）。
 *
 * 形状必须由**容器**持有（`SwipeRow(shape = Ticket.shape())`），不能由内容自己 clip：
 * 内容层在左滑按钮之上，自己 clip 出来的缺口里会透出按钮的灰底。
 */
object Ticket {

    /** 整行圆角。实测存根是 22dp —— 比卡片（24）小一点，因为它更矮 */
    val Corner = 22.dp

    /** 上下缺口的半径。行高约 62dp，8dp 刚好「看得出是缺口」又不吃掉文字 */
    val Notch = 8.dp

    /** 存根宽度。要放得下 `¥12,345.67` 这种五位数金额 */
    val StubWidth = 100.dp

    fun shape(
        corner: Dp = Corner,
        notch: Dp = Notch,
        stubWidth: Dp = StubWidth
    ): Shape = TicketShape(corner, notch, stubWidth)
}

/**
 * 票根行：把账单行做成「撕下来的一张票」。
 *
 * 左边是主区（暖白），右边是存根（冷白一档），中间**不是虚线** —— 虚线像输入框，
 * 锯齿才像撕下来的。上下各挖一个半圆缺口，缺口跨在两块之间。
 *
 * ```
 * ┌────────────────────────┬╱╲┬──────────────┐
 * │ (icon) 盒马            ╲╱ │  -¥108.40    │
 * │  19:42 · 买菜 · 支     ╱╲ │   日用        │
 * └────────────────────────┴╲╱┴──────────────┘
 * ```
 *
 * 颜色全走 token：主区 [CardWhite]、存根 [FieldBgAlt]。深色主题下自动变成「深一档」，
 * 不是硬编码白 —— 这是它敢在 7 套主题里用的原因。
 */
@Composable
fun TicketRow(
    main: @Composable RowScope.() -> Unit,
    stub: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    stubWidth: Dp = Ticket.StubWidth
) {
    val stubPx = with(LocalDensity.current) { stubWidth.toPx() }
    // 颜色 token 是 @Composable getter，必须在组合期取出来，不能进 DrawScope 再读
    val seamColor = Sub.copy(alpha = 0.22f)
    Box(
        modifier
            .fillMaxWidth()
            // 高度取两区里更高的那个，存根底色才不会比主区短一截
            .height(IntrinsicSize.Min)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(CardWhite),
                verticalAlignment = Alignment.CenterVertically,
                content = main
            )
            Column(
                modifier = Modifier
                    .width(stubWidth)
                    .fillMaxHeight()
                    .background(FieldBgAlt),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.End,
                content = stub
            )
        }
        // 锯齿接缝：一上一下的折线，压在两区交界上
        Canvas(Modifier.matchParentSize()) {
            val x = size.width - stubPx
            val tooth = 3.5.dp.toPx()
            val step = 7.dp.toPx()
            val path = Path().apply {
                moveTo(x, 0f)
                var y = 0f
                var i = 0
                while (y < size.height) {
                    val nx = if (i % 2 == 0) x - tooth else x
                    lineTo(nx, y + step / 2f)
                    y += step
                    i++
                }
                lineTo(x, size.height)
            }
            drawPath(
                path = path,
                color = seamColor,
                style = Stroke(width = 1.1.dp.toPx())
            )
        }
    }
}

/**
 * 带上下两个半圆缺口的圆角矩形。
 *
 * 缺口用 [PathFillType.EvenOdd] 挖穿：外圈是圆角矩形、内圈是两个圆，
 * 奇偶填充下圆内会被判为空 → `clip` 时真的剪掉，而不是拿背景色盖一个圆。
 * （盖圆的办法遇到玻璃、深色背景、照片就露馅，这是不用它的唯一原因。）
 *
 * [stubWidth] 决定缺口落在哪：它必须和 [TicketRow] 的 `stubWidth` 是同一个数。
 */
class TicketShape(
    private val corner: Dp,
    private val notch: Dp,
    private val stubWidth: Dp
) : Shape {

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (size.width <= 0f || size.height <= 0f) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }
        val c = with(density) { corner.toPx() }
        val r = with(density) { notch.toPx() }
        val x = size.width - with(density) { stubWidth.toPx() }
        val path = Path().apply {
            fillType = PathFillType.EvenOdd
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, size.width, size.height),
                    cornerRadius = CornerRadius(c, c)
                )
            )
            // 圆心压在边线上，所以只挖掉半个圆
            addOval(Rect(center = Offset(x, 0f), radius = r))
            addOval(Rect(center = Offset(x, size.height), radius = r))
        }
        return Outline.Generic(path)
    }
}
