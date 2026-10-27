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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 随重力气泡图（v2.15.18 起，v2.15.22 重做动画）。
 *
 * 两个关键点，都是踩过的坑：
 *
 * 1. **每帧的所有值都必须走 Compose 快照。**
 *    v2.15.21 把位置存在普通可变字段里，靠一个 tick 计数器「假装」触发重绘——
 *    这种写法在真机上不可靠，表现就是「完全没有动画，直接是堆好的结果」。
 *    现在每帧把位置打包成不可变的 [RenderBubble] 列表整体替换，Compose 必然感知到。
 *
 * 2. **物理单位是 dp/秒，不是「像素/帧」。**
 *    按帧算的话，120Hz 屏上速度会快一倍；而且「每帧加一点重力」这种写法算出来的
 *    落地时间只有半秒，肉眼几乎看不到过程。
 *
 * 另外：所有球静止后循环自动结束，不会一直在后台跑动画耗电。
 */
@Composable
fun GravityBubbleChart(
    slices: List<DonutSlice>,
    modifier: Modifier = Modifier,
    height: Dp = 236.dp,
    onSliceClick: ((Long) -> Unit)? = null
) {
    // 最多 8 个气泡：再多半径只剩十几 dp，字放不下，视觉也成一团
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
            Text("这段时间没有数据", fontSize = TypeScale.sub, color = Color(0xFF7F8BA0))
        }
        return
    }

    val total = remember(items) { items.sumOf { it.valueCents }.coerceAtLeast(1L) }
    val densityScope = LocalDensity.current
    val density = densityScope.density

    var boxSize by remember { mutableStateOf(Offset.Zero) }
    // 渲染用的不可变快照：每帧整体替换，Compose 一定能感知到
    var frameBubbles by remember { mutableStateOf<List<RenderBubble>>(emptyList()) }

    LaunchedEffect(boxSize, items) {
        val w = boxSize.x
        val h = boxSize.y
        if (w <= 0f || h <= 0f) return@LaunchedEffect

        val bodies = items.map { s ->
            BubbleBody(
                id = s.id,
                label = s.label,
                valueCents = s.valueCents,
                color = s.color,
                percent = (s.valueCents * 100.0 / total).toFloat()
            )
        }
        // 先按面积正比算半径，再摆位（半径不知道就没法保证不越界）
        assignRadii(bodies, w, h)
        bodies.forEachIndexed { i, b -> b.place(i, bodies.size, w, h, density) }

        frameBubbles = bodies.toRender()

        var last = 0L
        var running = true
        while (running) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f
                else ((now - last) / 1_000_000_000.0).toFloat().coerceIn(0.008f, 0.05f)
                last = now
                running = bodies.step(w, h, dt, density)
                frameBubbles = bodies.toRender()
            }
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .onSizeChanged { boxSize = Offset(it.width.toFloat(), it.height.toFloat()) }
    ) {
        frameBubbles.forEach { b ->
            val full = b.r * 2f
            val fullDp = with(densityScope) { full.toDp() }
            val rDp = fullDp / 2

            // 文字宽度上限 = 直径 74%：圆的四角是留白，占满直径会让字顶到弧线外
            val textWidth = fullDp * 0.74f
            val level = when {
                rDp >= 32.dp -> LabelLevel.FULL
                rDp >= 20.dp -> LabelLevel.LABELED
                rDp >= 14.dp -> LabelLevel.MINI
                else -> LabelLevel.NONE
            }

            Box(
                Modifier
                    .offset { IntOffset((b.x - b.r).roundToInt(), (b.y - b.r).roundToInt()) }
                    .size(fullDp)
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
                            center = Offset(full * 0.34f, full * 0.27f),
                            radius = full * 0.80f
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
                    // 分类名：最多 3 个字，字号自适应，放不下就减字（v2.15.23）
                    when (level) {
                        LabelLevel.FULL, LabelLevel.LABELED -> {
                            fitLabel(b.label, textWidth, if (level == LabelLevel.FULL) 13f else 11f, 8.5f)
                                ?.let { (txt, size) ->
                                    Text(
                                        txt,
                                        fontSize = size,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF2A3346),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Clip,
                                        textAlign = TextAlign.Center
                                    )
                                }
                        }
                        LabelLevel.MINI -> {
                            // 最小档：两个字也放不下就退回百分比
                            fitLabel(b.label.take(2), textWidth, 9f, 7.5f)?.let { (txt, size) ->
                                Text(
                                    txt,
                                    fontSize = size,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF2A3346),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                    textAlign = TextAlign.Center
                                )
                            } ?: Text(
                                "${b.percent.roundToInt()}%",
                                fontSize = 9.sp,
                                color = Color(0xFF6C7891),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                                textAlign = TextAlign.Center
                            )
                        }
                        else -> {}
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
                    if (level == LabelLevel.FULL || level == LabelLevel.LABELED) {
                        Text(
                            "${b.percent.roundToInt()}%",
                            fontSize = if (level == LabelLevel.FULL) 10.5.sp else 9.5.sp,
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
}

private enum class LabelLevel { FULL, LABELED, MINI, NONE }

/**
 * 在 textWidth 里放下最多 3 个字：字号按「宽度 ÷ 字数」自适应，封顶 maxSp；
 * 连最小字号都放不下就减字，一个字也放不下返回 null。
 * 中文字宽 ≈ 字号，所以直接用 dp 宽度除以字数（留 6% 余量防顶边）。
 */
private fun fitLabel(label: String, textWidth: Dp, maxSp: Float, minSp: Float): Pair<String, TextUnit>? {
    val t = label.take(3)
    for (n in t.length downTo 1) {
        val size = (textWidth.value * 0.94f / n).coerceAtMost(maxSp)
        if (size >= minSp) return t.take(n) to TextUnit(size, TextUnitType.Sp)
    }
    return null
}

/** 一帧要画的东西，全部是不可变值——替换整个列表就一定会触发重组 */
private data class RenderBubble(
    val id: Long,
    val label: String,
    val valueCents: Long,
    val color: Color,
    val percent: Float,
    val r: Float,
    val x: Float,
    val y: Float
)

/** 物理本体。位置存在这里，每帧转成 [RenderBubble] 快照给 UI */
private class BubbleBody(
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

    /**
     * 摆到初始位置：横向按槽位铺开（避免全叠在中间），纵向错落三档，
     * 落下来就有先后，像一串球接连掉下去，而不是同时出现。
     */
    fun place(index: Int, count: Int, w: Float, h: Float, density: Float) {
        val slot = w / count
        x = (slot * (index + 0.5f)).coerceIn(r, (w - r).coerceAtLeast(r))
        y = (r + h * 0.05f * (index % 3)).coerceIn(r, (h - r).coerceAtLeast(r))
        vx = ((index % 3) - 1) * 120f * density
        vy = 0f
    }
}

private fun List<BubbleBody>.toRender(): List<RenderBubble> =
    map { RenderBubble(it.id, it.label, it.valueCents, it.color, it.percent, it.r, it.x, it.y) }

// ---- 物理常量，单位都是「dp / 秒」 ----
private const val GRAVITY_DP = 1150f        // 重力加速度
private const val BOUNCE_FLOOR = 0.50f      // 落地反弹保留比例（越小越沉闷）
private const val BOUNCE_WALL = 0.42f       // 撞墙反弹
private const val AIR_DRAG = 1.1f           // 水平空气阻力（每秒衰减比例）
private const val FLOOR_FRICTION = 5.0f     // 触地滚动摩擦（每秒衰减比例）
private const val REST_SPEED_DP = 8f        // 低于这个速度算静止
private const val MICRO_BOUNCE = 3f         // 速度低于 rest 的这么多倍就不弹了，直接贴地
private const val REST_OVERLAP = 0.6f

/**
 * 半径按面积正比分配（√占比），整体缩放到「总面积不超过画布 46%」。
 * 不这么做的话，33% 的球看起来会比 2% 的大十倍以上。
 */
private fun assignRadii(bodies: List<BubbleBody>, w: Float, h: Float) {
    if (bodies.isEmpty() || w <= 0f || h <= 0f) return
    val maxPct = bodies.maxOf { it.percent }.coerceAtLeast(0.01f)
    val sumSq = bodies.sumOf { (it.percent / maxPct).toDouble() }.toFloat()
    val targetArea = w * h * 0.38f
    val k = sqrt(targetArea / (Math.PI.toFloat() * sumSq)).coerceAtLeast(1f)
    val cap = minOf(w, h) * 0.32f
    bodies.forEach { b ->
        b.r = (k * sqrt(b.percent / maxPct)).coerceIn(6f, cap)
    }
}

/**
 * 一帧物理。返回 true 表示还在动，需要继续下一帧。
 *
 * 顺序：积分 → 边界 → 碰撞（法向冲量）→ **纯位置分离**。
 * 最后那步不能省：只靠冲量消不掉残余压入，两个球一旦叠住，里面的字就糊在一起。
 */
private fun List<BubbleBody>.step(w: Float, h: Float, dt: Float, density: Float): Boolean {
    if (w <= 0f || h <= 0f) return false
    var moving = false
    val gravity = GRAVITY_DP * density
    val restSpeed = REST_SPEED_DP * density
    val microBounce = MICRO_BOUNCE * restSpeed
    val airKeep = (1f - AIR_DRAG * dt).coerceIn(0f, 1f)
    val floorKeep = (1f - FLOOR_FRICTION * dt).coerceIn(0f, 1f)

    forEach { b ->
        b.vy += gravity * dt
        b.vx *= airKeep
        b.x += b.vx * dt
        b.y += b.vy * dt

        // 落地：小到自己都弹不起来的反弹直接抹成 0，否则球会在底部无限微颤，循环永远停不下来
        if (b.y + b.r >= h) {
            b.y = h - b.r
            val bounced = -b.vy * BOUNCE_FLOOR
            b.vy = if (abs(bounced) < microBounce) 0f else bounced
            b.vx *= floorKeep
        }
        if (b.y - b.r < 0f) { b.y = b.r; b.vy = abs(b.vy) * BOUNCE_WALL }
        if (b.x - b.r < 0f) { b.x = b.r; b.vx = abs(b.vx) * BOUNCE_WALL }
        if (b.x + b.r > w) { b.x = w - b.r; b.vx = -abs(b.vx) * BOUNCE_WALL }

        if (abs(b.vx) > restSpeed || abs(b.vy) > restSpeed) moving = true
    }

    var worstOverlap = 0f
    repeat(2) { pass ->
        for (i in indices) {
            for (j in i + 1 until size) {
                val a = this[i]
                val b = this[j]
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
    forEach { b ->
        b.x = b.x.coerceIn(b.r, (w - b.r).coerceAtLeast(b.r))
        b.y = b.y.coerceIn(b.r, (h - b.r).coerceAtLeast(b.r))
    }

    if (worstOverlap > REST_OVERLAP) moving = true
    return moving
}
