package com.qingjizhang.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 随重力气泡图（v2.15.18 起，v2.15.21 重做布局与文字）。
 *
 * 为什么只有「随重力」一种：其它布局（聚拢 / 散开 / 融合）试过预览，
 * 用户觉得做不好，只保留这个——反正物理模拟本身就是最有趣的部分。
 *
 * 实现要点：
 * - **真物理**：每帧算重力、阻尼、边界反弹、球球碰撞，不是预设位置
 * - **只在动的时候跑**：所有球静止后循环自动结束，不白耗电
 * - **静止后还要做位置分离**：单靠速度修正会残留几 px 互相压入，
 *   两个球一叠，字就压在一起了
 * - **面积正比**：半径取 √占比，否则 27% 的球看起来会比 3% 的大十几倍
 * - **水泡质感**：淡色径向渐变 + 投影，并掺入该分类的色相——否则去掉图例后
 *   就分不清哪个球是哪个分类了
 * - **文字按半径分档**：大到小依次是「首字+金额+比例」→「首字+比例」→「比例」→ 不显示，
 *   并且给文字一个比气泡窄的宽度上限，保证永不溢出
 */
@Composable
fun GravityBubbleChart(
    slices: List<DonutSlice>,
    modifier: Modifier = Modifier,
    height: Dp = 176.dp,
    onSliceClick: ((Long) -> Unit)? = null
) {
    // v2.15.21：最多 8 个气泡。再多半径只有十几 dp，字放不下，视觉也成一团
    val items = remember(slices) {
        val positive = slices.filter { it.valueCents > 0 }.sortedByDescending { it.valueCents }
        if (positive.size <= 8) {
            positive
        } else {
            val head = positive.take(7)
            val rest = positive.drop(7)
            head + DonutSlice(
                label = "其他",
                valueCents = rest.sumOf { it.valueCents },
                color = rest.last().color,
                id = 0L
            )
        }
    }
    if (items.isEmpty()) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text(
                "这段时间没有数据",
                fontSize = TypeScale.sub,
                color = Color(0xFF7F8BA0)
            )
        }
        return
    }

    val total = remember(items) { items.sumOf { it.valueCents }.coerceAtLeast(1L) }
    val density = LocalDensity.current

    var boxSize by remember { mutableStateOf(Offset.Zero) }
    // 帧计数：每帧 +1 触发重组，让气泡跟着物理状态重绘
    var tick by remember { mutableIntStateOf(0) }

    val bubbles = remember(items) {
        items.map { s ->
            Bubble(
                id = s.id,
                label = s.label,
                valueCents = s.valueCents,
                color = s.color,
                percent = (s.valueCents * 100.0 / total).toFloat()
            )
        }
    }

    // 首次拿到尺寸时铺开初始状态
    LaunchedEffect(boxSize, items) {
        if (boxSize.x <= 0f || boxSize.y <= 0f) return@LaunchedEffect
        initBubbles(bubbles, boxSize.x, boxSize.y)
        tick++
        var last = 0L
        var running = true
        while (running) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 1f else ((now - last) / 16_666_667f).coerceIn(0.4f, 3f)
                last = now
                running = stepPhysics(bubbles, boxSize.x, boxSize.y, dt)
                tick++
            }
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .onSizeChanged { boxSize = Offset(it.width.toFloat(), it.height.toFloat()) }
    ) {
        // 读一次 tick，确保状态变化触发重组
        @Suppress("UNUSED_EXPRESSION") tick

        // 小的画在上面：大球在底层，压住的只有空白区域，不会盖掉小球上的字
        bubbles.sortedByDescending { it.r }.forEach { b ->
            if (b.r <= 0f) return@forEach
            val d = b.r * 2f
            val dDp = with(density) { d.toDp() }
            val rDp = dDp / 2

            // 文字宽度上限 = 直径的 74%，这样圆的四角留白不会被字顶到
            val textWidth = dDp * 0.74f

            val level = when {
                rDp >= 30.dp -> LabelLevel.FULL
                rDp >= 20.dp -> LabelLevel.CHAR_PCT
                rDp >= 13.dp -> LabelLevel.PCT
                else -> LabelLevel.NONE
            }

            Box(
                Modifier
                    .offset { IntOffset((b.x - b.r).roundToInt(), (b.y - b.r).roundToInt()) }
                    .size(dDp)
                    .shadow(
                        elevation = if (rDp >= 20.dp) 8.dp else 4.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = Color(0xFF8CA3D4).copy(alpha = 0.55f),
                        spotColor = Color(0xFF7E97CD).copy(alpha = 0.65f)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                lerp(Color.White, b.color, 0.03f),
                                lerp(Color.White, b.color, 0.09f),
                                lerp(Color.White, b.color, 0.18f),
                                lerp(Color.White, b.color, 0.30f)
                            ),
                            center = Offset(d * 0.34f, d * 0.27f),
                            radius = d * 0.80f
                        )
                    )
                    .then(
                        if (onSliceClick != null && b.id != 0L)
                            Modifier.clickable { onSliceClick(b.id) }
                        else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (level == LabelLevel.NONE) return@Box

                Column(
                    Modifier.width(textWidth),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (level != LabelLevel.PCT) {
                        Text(
                            b.label.take(1),
                            fontSize = if (level == LabelLevel.FULL) 15.sp else 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF2A3346),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (level == LabelLevel.FULL) {
                        Text(
                            "¥" + Money.text(b.valueCents),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1B2434),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            textAlign = TextAlign.Center
                        )
                    }
                    Text(
                        "${b.percent.roundToInt()}%",
                        fontSize = if (level == LabelLevel.FULL) 10.5.sp else 10.sp,
                        color = Color(0xFF6C7891),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/** 气泡里显示多少文字：越小的球显示越少 */
private enum class LabelLevel { FULL, CHAR_PCT, PCT, NONE }

/** 一个气泡的物理状态 */
private class Bubble(
    val id: Long,
    val label: String,
    val valueCents: Long,
    val color: Color,
    val percent: Float
) {
    var r = 0f
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
}

private const val GRAVITY = 0.55f
private const val BOUNCE_FLOOR = 0.62f
private const val BOUNCE_WALL = 0.55f
private const val DRAG = 0.985f
private const val FLOOR_FRICTION = 0.88f
private const val REST_SPEED = 0.15f
private const val REST_OVERLAP = 0.6f

/**
 * 初始状态：按面积正比算半径，然后从上半部随机位置落下。
 * 半径取 √占比，并整体缩放到「总面积不超过画布 46%」。
 */
private fun initBubbles(bubbles: List<Bubble>, w: Float, h: Float) {
    if (w <= 0f || h <= 0f) return
    val maxPct = bubbles.maxOf { it.percent }.coerceAtLeast(0.01f)
    val sumSq = bubbles.sumOf { (it.percent / maxPct).toDouble() }.toFloat()
    val targetArea = w * h * 0.46f
    val k = sqrt(targetArea / (Math.PI.toFloat() * sumSq)).coerceAtLeast(1f)

    bubbles.forEach { b ->
        b.r = (k * sqrt(b.percent / maxPct)).coerceIn(6f, minOf(w, h) * 0.34f)
        b.x = (b.r + (w - b.r * 2f) * (0.08f + ((b.id % 7).toFloat() / 7f) * 0.84f))
            .coerceIn(b.r, w - b.r)
        b.y = (b.r + h * 0.40f * ((b.id % 5).toFloat() / 5f)).coerceIn(b.r, h - b.r)
        b.vx = ((b.id % 3) - 1) * 1.2f
        b.vy = 0f
    }
}

/**
 * 一帧物理。返回 true 表示还在动，需要继续下一帧。
 *
 * 顺序：积分 → 边界 → 碰撞（法向冲量）→ **纯位置分离**。
 * 最后那步不能省：只靠冲量消不掉残余压入，两个球一旦叠住，里面的字就糊在一起。
 */
private fun stepPhysics(bubbles: List<Bubble>, w: Float, h: Float, dt: Float): Boolean {
    if (w <= 0f || h <= 0f) return false
    var moving = false

    bubbles.forEach { b ->
        b.vy += GRAVITY * dt
        b.vx *= DRAG
        b.vy *= DRAG
        b.x += b.vx * dt
        b.y += b.vy * dt

        val onFloor = b.y + b.r >= h - 0.5f
        if (onFloor) b.vx *= FLOOR_FRICTION

        if (b.x - b.r < 0f) { b.x = b.r; b.vx = -b.vx * BOUNCE_WALL }
        if (b.x + b.r > w) { b.x = w - b.r; b.vx = -b.vx * BOUNCE_WALL }
        if (b.y + b.r > h) { b.y = h - b.r; b.vy = -b.vy * BOUNCE_FLOOR }
        if (b.y - b.r < 0f) { b.y = b.r; b.vy = -b.vy * BOUNCE_WALL }

        if (abs(b.vx) > REST_SPEED || abs(b.vy) > REST_SPEED) moving = true
    }

    // 位置分离 + 法向冲量，跑两轮，第二轮专门收残余压入
    var worstOverlap = 0f
    repeat(2) { pass ->
        for (i in bubbles.indices) {
            for (j in i + 1 until bubbles.size) {
                val a = bubbles[i]
                val b = bubbles[j]
                var dx = b.x - a.x
                var dy = b.y - a.y
                var dist = hypot(dx, dy)
                if (dist < 0.001f) { dx = 0.01f; dy = 0f; dist = 0.01f }
                val minD = a.r + b.r
                if (dist >= minD) continue

                val overlap = minD - dist
                if (overlap > worstOverlap) worstOverlap = overlap

                val nx = dx / dist
                val ny = dy / dist
                val push = overlap / 2f
                a.x -= nx * push; a.y -= ny * push
                b.x += nx * push; b.y += ny * push

                if (pass == 0) {
                    val rel = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny
                    if (rel < 0f) {
                        val imp = rel * 0.52f
                        a.vx += imp * nx; a.vy += imp * ny
                        b.vx -= imp * nx; b.vy -= imp * ny
                        moving = true
                    }
                }
            }
        }
    }

    // 分离可能把球推出边界，收回来
    bubbles.forEach { b ->
        b.x = b.x.coerceIn(b.r, (w - b.r).coerceAtLeast(b.r))
        b.y = b.y.coerceIn(b.r, (h - b.r).coerceAtLeast(b.r))
    }

    if (worstOverlap > REST_OVERLAP) moving = true
    return moving
}
