package com.qingjizhang.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 随重力气泡图（v2.15.18）。
 *
 * 为什么只有「随重力」这一种：其它布局（聚拢 / 散开 / 融合）试过预览，
 * 用户觉得做不好，只保留这个——反正物理模拟本身就是最有趣的部分。
 *
 * 实现要点：
 * - **真物理**：每帧算重力、阻尼、边界反弹、球球碰撞，不是预设位置
 * - **只在动的时候跑**：所有球静止后循环自动结束，不白耗电
 * - **面积正比**：半径取 √占比，否则 27% 的球看起来会比 3% 的大十几倍
 * - **水泡质感**：淡色径向渐变 + 内层明暗 + 投影，文字用深色（底色浅，白字看不清）
 */
@Composable
fun GravityBubbleChart(
    slices: List<DonutSlice>,
    modifier: Modifier = Modifier,
    height: Dp = 260.dp,
    onSliceClick: ((Long) -> Unit)? = null
) {
    val items = remember(slices) {
        slices.filter { it.valueCents > 0 }.sortedByDescending { it.valueCents }
    }
    if (items.isEmpty()) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text("这段时间没有数据", fontSize = TypeScale.sub, color = Ink.copy(alpha = 0.4f))
        }
        return
    }

    val total = remember(items) { items.sumOf { it.valueCents }.coerceAtLeast(1L) }
    var size by remember { mutableStateOf(Offset.Zero) }
    // 帧计数：每帧 +1 触发重组，让气泡跟着物理状态重绘
    var tick by remember { mutableIntStateOf(0) }

    val bubbles = remember(items) {
        items.map { s ->
            Bubble(
                id = s.id,
                label = s.label,
                valueCents = s.valueCents,
                percent = (s.valueCents * 100.0 / total).toFloat()
            )
        }
    }

    // 首次拿到尺寸时铺开初始状态
    LaunchedEffect(size, items) {
        if (size.x <= 0f || size.y <= 0f) return@LaunchedEffect
        initBubbles(bubbles, size.x, size.y)
        tick++
        var last = 0L
        var running = true
        while (running) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 1f else ((now - last) / 16_666_667f).coerceIn(0.4f, 3f)
                last = now
                running = stepPhysics(bubbles, size.x, size.y, dt)
                tick++
            }
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .onSizeChanged { size = Offset(it.width.toFloat(), it.height.toFloat()) }
    ) {
        // 读一次 tick，确保状态变化触发重组
        @Suppress("UNUSED_EXPRESSION") tick

        bubbles.forEach { b ->
            if (b.r <= 0f) return@forEach
            val d = b.r * 2f
            val labelSize = when {
                b.r > 42f -> 12.5f
                b.r > 30f -> 11f
                else -> 10f
            }
            Box(
                Modifier
                    .offset { IntOffset((b.x - b.r).roundToInt(), (b.y - b.r).roundToInt()) }
                    .size(with(androidx.compose.ui.platform.LocalDensity.current) { d.toDp() })
                    .shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = Color(0xFF8CA3D4).copy(alpha = 0.6f),
                        spotColor = Color(0xFF8CA3D4).copy(alpha = 0.7f)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFDFEFF),
                                Color(0xFFEFF4FE),
                                Color(0xFFDCE7FA),
                                Color(0xFFC9DAF6)
                            ),
                            center = Offset(d * 0.34f, d * 0.27f),
                            radius = d * 0.78f
                        )
                    )
                    .then(
                        if (onSliceClick != null && b.id != 0L)
                            Modifier.clickable { onSliceClick(b.id) }
                        else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (b.r > 26f) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            b.label,
                            fontSize = labelSize.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF232C3D),
                            lineHeight = (labelSize * 1.25f).sp,
                            maxLines = 1
                        )
                        Text(
                            "¥" + Money.text(b.valueCents),
                            fontSize = (labelSize + 1.5f).sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF141C2B),
                            lineHeight = (labelSize * 1.35f).sp,
                            maxLines = 1
                        )
                        Text(
                            "${b.percent.roundToInt()}%",
                            fontSize = (labelSize - 2f).sp,
                            color = Color(0xFF7F8BA0),
                            maxLines = 1
                        )
                    }
                } else if (b.r > 17f) {
                    Text(
                        "${b.percent.roundToInt()}%",
                        fontSize = 10.sp,
                        color = Color(0xFF4A5568),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

/** 一个气泡的物理状态 */
private class Bubble(
    val id: Long,
    val label: String,
    val valueCents: Long,
    val percent: Float
) {
    var r = 0f
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
}

private const val GRAVITY = 0.62f
private const val BOUNCE = 0.66f
private const val FRICTION = 0.991f
private const val REST_SPEED = 0.12f

/**
 * 初始状态：按面积正比算半径，然后从上半部随机位置落下。
 * 半径取 √占比，并整体缩放到「总面积不超过画布 48%」。
 */
private fun initBubbles(bubbles: List<Bubble>, w: Float, h: Float) {
    if (w <= 0f || h <= 0f) return
    val maxPct = bubbles.maxOf { it.percent }.coerceAtLeast(0.01f)
    val sumSq = bubbles.sumOf { (it.percent / maxPct).toDouble() }.toFloat()
    val targetArea = w * h * 0.48f
    val k = sqrt(targetArea / (Math.PI.toFloat() * sumSq)).coerceAtLeast(1f)

    bubbles.forEach { b ->
        b.r = (k * sqrt(b.percent / maxPct)).coerceIn(8f, minOf(w, h) * 0.36f)
        b.x = b.r + (w - b.r * 2f) * ((b.id % 7).toFloat() / 7f + 0.08f).coerceIn(0f, 1f)
        b.y = b.r + (h * 0.42f) * ((b.id % 5).toFloat() / 5f)
        b.vx = ((b.id % 3) - 1) * 1.6f
        b.vy = 0f
    }
}

/**
 * 一帧物理。返回 true 表示还在动，需要继续下一帧。
 *
 * 顺序很重要：先积分 + 边界，再解球球碰撞（位置修正 + 法向速度交换），
 * 否则球会陷进彼此或穿墙。
 */
private fun stepPhysics(bubbles: List<Bubble>, w: Float, h: Float, dt: Float): Boolean {
    if (w <= 0f || h <= 0f) return false
    var moving = false

    bubbles.forEach { b ->
        b.vy += GRAVITY * dt
        b.vx *= FRICTION
        b.vy *= FRICTION
        b.x += b.vx * dt
        b.y += b.vy * dt

        if (b.x - b.r < 0f) { b.x = b.r; b.vx = -b.vx * BOUNCE }
        if (b.x + b.r > w) { b.x = w - b.r; b.vx = -b.vx * BOUNCE }
        if (b.y + b.r > h) { b.y = h - b.r; b.vy = -b.vy * BOUNCE; b.vx *= 0.92f }
        if (b.y - b.r < 0f) { b.y = b.r; b.vy = -b.vy * BOUNCE }

        if (abs(b.vx) > REST_SPEED || abs(b.vy) > REST_SPEED) moving = true
    }

    for (i in bubbles.indices) {
        for (j in i + 1 until bubbles.size) {
            val a = bubbles[i]
            val b = bubbles[j]
            var dx = b.x - a.x
            var dy = b.y - a.y
            var d = hypot(dx, dy)
            if (d < 0.001f) { dx = 0.01f; dy = 0f; d = 0.01f }
            val minD = a.r + b.r
            if (d < minD) {
                val nx = dx / d
                val ny = dy / d
                val push = (minD - d) / 2f
                a.x -= nx * push; a.y -= ny * push
                b.x += nx * push; b.y += ny * push

                val rel = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny
                if (rel < 0f) {
                    val imp = rel * 0.55f
                    a.vx += imp * nx; a.vy += imp * ny
                    b.vx -= imp * nx; b.vy -= imp * ny
                    moving = true
                }
            }
        }
    }
    return moving
}
