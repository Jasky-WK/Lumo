package com.qingjizhang.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.Ink
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 气泡图（v2.15.1）：用「面积」表达金额占比。
 *
 * 关键点：**半径必须开平方**。
 * 如果半径直接和金额成正比，70% 的圆会比 20% 的大 3.5 倍面积（实际是 12 倍），
 * 看起来像"这一类比那一类多十几倍"，视觉严重失真。开方之后面积才严格正比。
 *
 * 排列用螺旋搜索 + 碰撞检测（circle packing），不引入任何第三方库：
 * 从中心出发，按黄金角向外扩散，找到第一个不与已放置圆重叠的位置。
 */
@Composable
fun BubbleChart(
    slices: List<DonutSlice>,
    modifier: Modifier = Modifier,
    height: Dp = 250.dp,
    onSliceClick: ((Long) -> Unit)? = null
) {
    val items = remember(slices) {
        slices.filter { it.valueCents > 0 }.sortedByDescending { it.valueCents }
    }
    if (items.isEmpty()) {
        Text("暂无数据", modifier = modifier.fillMaxWidth(), fontSize = 12.sp, color = Ink)
        return
    }

    val total = items.sumOf { it.valueCents }.coerceAtLeast(1L)
    val measurer = rememberTextMeasurer()
    val desc = buildString {
        append("气泡图，共 ").append(items.size).append(" 项，最大的是 ")
        append(items.first().label).append(" ")
        append(Math.round(items.first().valueCents * 100.0 / total)).append("%")
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = desc }
            .then(
                if (onSliceClick == null) Modifier
                else Modifier.pointerInput(items) {
                    detectTapGestures { offset ->
                        // 布局是纯函数，点击时按当前尺寸重算一遍即可（开销可忽略）
                        val radii = radiiOf(items, size.width.toFloat(), size.height.toFloat())
                        val positions = packCircles(radii, size.width.toFloat(), size.height.toFloat())
                        hitTest(offset, positions, radii)
                            ?.let { onSliceClick(items[it].id) }
                    }
                }
            )
    ) {
        val w = size.width
        val h = size.height
        // 先算半径（开方 → 面积正比），再逐个找位置
        val radii = radiiOf(items, w, h)
        val positions = packCircles(radii, w, h)

        items.forEachIndexed { i, slice ->
            val p = positions[i]
            val r = radii[i]
            if (r < 1f) return@forEachIndexed
            // 中心亮、边缘暗，让圆有球感；颜色沿用图表调色板
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        slice.color.copy(alpha = 0.95f),
                        slice.color.copy(alpha = 0.72f)
                    ),
                    center = Offset(p.x - r * 0.25f, p.y - r * 0.3f),
                    radius = r * 1.35f
                ),
                radius = r,
                center = p
            )
            // 小气泡塞不下文字，就跳过（宁可不写，也别糊成一团）
            if (r >= 22f) drawBubbleLabel(measurer, slice, r, p, total)
        }
    }
}

/** 半径：开方保证「面积 ∝ 金额」，这是气泡图唯一不能省的一步 */
private fun radiiOf(items: List<DonutSlice>, w: Float, h: Float): List<Float> {
    val maxR = (minOf(w, h) * 0.30f).coerceAtLeast(18f)
    val maxV = items.first().valueCents.toFloat().coerceAtLeast(1f)
    return items.map { maxR * sqrt(it.valueCents / maxV) }
}

/** 点击命中：大圆优先，避免被叠在上面的小圆抢走 */
private fun hitTest(point: Offset, positions: List<Offset>, radii: List<Float>): Int? =
    positions.indices.sortedByDescending { radii[it] }.firstOrNull { i ->
        val dx = point.x - positions[i].x
        val dy = point.y - positions[i].y
        dx * dx + dy * dy <= radii[i] * radii[i]
    }

/**
 * 圆填充：按半径从大到小依次放置。
 *
 * 第一个放中心，后面的按黄金角（≈137.5°）螺旋向外找空位——
 * 这个角度能让新圆尽量贴着已有圆排布，不会挤在一条线上。
 */
private fun packCircles(radii: List<Float>, w: Float, h: Float): List<Offset> {
    val cx = w / 2f
    val cy = h / 2f
    val gap = 3f
    val out = ArrayList<Offset>(radii.size)
    radii.forEachIndexed { i, r ->
        if (i == 0) {
            out.add(Offset(cx, cy))
            return@forEachIndexed
        }
        var angle = 0.0
        var dist = 0f
        var best = Offset(cx, cy)
        val maxDist = maxOf(w, h) * 1.2f
        while (dist < maxDist) {
            val x = cx + (cos(angle) * dist).toFloat()
            val y = cy + (sin(angle) * dist).toFloat()
            val inside = x - r >= 2f && x + r <= w - 2f && y - r >= 2f && y + r <= h - 2f
            if (inside) {
                val clear = out.indices.all { j ->
                    val dx = x - out[j].x
                    val dy = y - out[j].y
                    val minD = r + radii[j] + gap
                    dx * dx + dy * dy >= minD * minD
                }
                if (clear) {
                    best = Offset(x, y)
                    break
                }
            }
            angle += 0.34
            dist += 1.6f
        }
        out.add(best)
    }
    return out
}

/** 气泡里的两行字：分类名 + 占比 */
private fun DrawScope.drawBubbleLabel(
    measurer: TextMeasurer,
    slice: DonutSlice,
    r: Float,
    center: Offset,
    total: Long
) {
    val pct = Math.round(slice.valueCents * 100.0 / total).toInt()
    val nameStyle = TextStyle(fontSize = (r / 4.2f).coerceIn(9f, 13f).sp, color = Color.White, fontWeight = FontWeight.SemiBold)
    val pctStyle = TextStyle(fontSize = (r / 5.4f).coerceIn(8f, 11f).sp, color = Color.White.copy(alpha = 0.88f))

    val nameLayout = measurer.measure(slice.label, nameStyle, maxLines = 1)
    val pctLayout = measurer.measure("$pct%", pctStyle, maxLines = 1)
    val totalH = nameLayout.size.height + pctLayout.size.height + 2f
    val top = center.y - totalH / 2f

    drawText(nameLayout, topLeft = Offset(center.x - nameLayout.size.width / 2f, top))
    drawText(
        pctLayout,
        topLeft = Offset(center.x - pctLayout.size.width / 2f, top + nameLayout.size.height + 2f)
    )
}

/** 图例：气泡图下方的一行说明 */
@Composable
fun BubbleLegend(modifier: Modifier = Modifier) {
    Text(
        "气泡面积 = 金额占比",
        modifier = modifier,
        fontSize = 11.sp,
        color = Ink.copy(alpha = 0.55f)
    )
}
