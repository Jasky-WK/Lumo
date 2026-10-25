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
                        val (radii, positions) = layout(items, size.width.toFloat(), size.height.toFloat())
                        hitTest(offset, positions, radii)
                            ?.let { onSliceClick(items[it].id) }
                    }
                }
            )
    ) {
        val w = size.width
        val h = size.height
        // 半径与位置一起算：半径先按总面积约束缩放，再逐个找空位
        val (radii, positions) = layout(items, w, h)

        items.forEachIndexed { i, slice ->
            val p = positions[i]
            val r = radii[i]
            if (r < 8f) return@forEachIndexed
            // v2.15.3：三层叠出"软"的质感
            // ① 外发光：比主体大 8%，低透明度，让圆边缘不那么硬
            drawCircle(
                color = slice.color.copy(alpha = 0.16f),
                radius = r * 1.08f,
                center = p
            )
            // ② 主体：光心偏左上，模拟从上方打光
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        slice.color.copy(alpha = 1f),
                        slice.color.copy(alpha = 0.82f)
                    ),
                    center = Offset(p.x - r * 0.28f, p.y - r * 0.32f),
                    radius = r * 1.5f
                ),
                radius = r,
                center = p
            )
            // ③ 内高光：上半部一层很淡的白，边缘自然衰减
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0f)
                    ),
                    center = Offset(p.x - r * 0.24f, p.y - r * 0.34f),
                    radius = r * 0.9f
                ),
                radius = r * 0.92f,
                center = Offset(p.x - r * 0.06f, p.y - r * 0.08f)
            )
            // 小气泡塞不下文字，就跳过（宁可不写，也别糊成一团）
            if (r >= 22f) drawBubbleLabel(measurer, slice, r, p, total)
        }
    }
}

/**
 * 半径 + 位置一起算。
 *
 * 两个关键约束（第一版都没做，才导致所有气泡堆在中心）：
 * 1. **半径开方**：面积才正比于金额；半径正比会让 70% 的圆看起来大十几倍。
 * 2. **总面积必须小于画布**：几个大圆加起来就超过画布面积时，怎么排都会重叠。
 *    所以先按「总面积 ≤ 画布 55%」整体缩放，再逐个找位置。
 *
 * 找不到位置时的兜底不是"扔回中心"，而是把这个圆缩小 18% 重试（最多 4 次），
 * 实在放不下才跳过——宁可少画一个，也不能让它们叠成一坨。
 */
private fun layout(items: List<DonutSlice>, w: Float, h: Float): Pair<List<Float>, List<Offset>> {
    if (items.isEmpty()) return emptyList<Float>() to emptyList()
    val maxV = items.first().valueCents.toFloat().coerceAtLeast(1f)
    // 基准半径：短边的 24%。再大就排不下了（5 个圆时）
    val baseR = (minOf(w, h) * 0.24f).coerceAtLeast(10f)
    val radii = items.map { baseR * sqrt(it.valueCents / maxV) }.toMutableList()

    // 总面积约束：所有圆的面积和不超过画布的 55%
    val area = radii.sumOf { (it.toDouble() * it) }.toFloat()
    val limit = w * h * 0.55f
    if (area > limit && area > 0f) {
        val k = sqrt(limit / area)
        for (i in radii.indices) radii[i] *= k
    }

    val cx = w / 2f
    val cy = h / 2f
    val out = ArrayList<Offset>(items.size)

    items.indices.forEach { i ->
        if (i == 0) {
            out.add(Offset(cx, cy))
            return@forEach
        }
        var placed = false
        var tries = 0
        while (!placed && tries < 4) {
            val r = radii[i]
            var angle = 0.0
            var dist = 0f
            val maxDist = maxOf(w, h) * 1.6f
            while (dist < maxDist) {
                val x = cx + (cos(angle) * dist).toFloat()
                val y = cy + (sin(angle) * dist).toFloat()
                if (x - r >= 1f && x + r <= w - 1f && y - r >= 1f && y + r <= h - 1f) {
                    var clear = true
                    for (j in out.indices) {
                        val dx = x - out[j].x
                        val dy = y - out[j].y
                        val minD = r + radii[j] + 6f
                        if (dx * dx + dy * dy < minD * minD) {
                            clear = false
                            break
                        }
                    }
                    if (clear) {
                        out.add(Offset(x, y))
                        placed = true
                        break
                    }
                }
                // 步长要细：粗步长会直接跳过刚好的空位
                angle += 0.12
                dist += 0.8f
            }
            if (!placed) {
                radii[i] *= 0.82f
                tries++
            }
        }
        // 缩到很小还是放不下：这一项不画（用极小半径让它被跳过）。
        // 注意只有失败时才补占位，成功时上面已经 add 过了，否则会和位置列表错位。
        if (!placed) {
            radii[i] = 0f
            out.add(Offset(cx, cy))
        }
    }
    return radii to out
}

/** 点击命中：大圆优先（避免被叠在上面的小圆抢走），半径为 0 的跳过 */
private fun hitTest(point: Offset, positions: List<Offset>, radii: List<Float>): Int? =
    positions.indices
        .filter { radii[it] > 0f }
        .sortedByDescending { radii[it] }
        .firstOrNull { i ->
            val dx = point.x - positions[i].x
            val dy = point.y - positions[i].y
            dx * dx + dy * dy <= radii[i] * radii[i]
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
