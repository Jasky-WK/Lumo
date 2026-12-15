package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.StackedBarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.qingjizhang.app.ui.theme.AppMotionLevel
import com.qingjizhang.app.ui.theme.LocalAppMotion
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.colors
import com.qingjizhang.app.util.Money
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 分类气泡图。
 *
 * v2.24 换掉了「球从上面掉 + 冲量碰撞」的物理模拟（落点随机、小分类被挤到角落、静止前跑几十帧），
 * 改成照厘米记账 `ReportCategoryBubblesKt` 的**确定性圆打包**。
 *
 * v2.55.0 · 两件事：
 *
 * **① 三种形态**（厘米 `layout_mode` 0/1/2 那套）：
 * - [BubbleLayout.PACKED] 堆叠：球大、贴底密堆、互不重叠 —— 一眼看出谁占大头；
 * - [BubbleLayout.SPACED] 散开：球中等、铺满画布、互不重叠 —— 看「分布」而不是「比例」；
 * - [BubbleLayout.GRAVITY] 漂浮：球小、零散悬在空中、各自缓慢上下浮 —— 最松弛的形态。
 * 右上角一颗小按钮循环切换（形态跟着页面记在 savedInstanceState 里）。
 *
 * **② 球本身重画**，照厘米的三层：
 * 1. 径向渐变底（左上一团亮 → 右下主色最浓）；
 * 2. 左上 45° 的白高光（玻璃球的反光面）；
 * 3. 底部内反光（光在球底聚起来，边缘一圈更亮）。
 * 文字照旧三行居中：分类名 / 金额 / 占比，字号按圆半径自适应。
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
                // v2.86.1：「其他」是多类合并，没有单一 id。以前用 0，而 0 也是「未分类」的 id ——
                // 调用方按 id 回查切片时会拿错片、或者把「其他」当未分类下钻。
                id = -1L,
                drillable = false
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
    val motion = LocalAppMotion.current
    val densityScope = LocalDensity.current
    val density = densityScope.density

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var layoutIndex by rememberSaveable { mutableIntStateOf(0) }
    val layout = BubbleLayout.of(layoutIndex)

    // 布局结果：与 items 一一对应的半径 + 圆心（画面坐标，px）
    val placed = remember(items, boxSize, layout) {
        if (boxSize.width <= 0 || boxSize.height <= 0) emptyList()
        else {
            val weights = items.map { it.valueCents.toFloat() / total }
            when (layout) {
                BubbleLayout.PACKED -> packBubbles(
                    weights, boxSize.width.toFloat(), boxSize.height.toFloat(),
                    minRadius = 16f * density,
                    maxRadius = minOf(boxSize.width, boxSize.height) * 0.34f
                )
                BubbleLayout.SPACED -> spacedBubbles(
                    weights, boxSize.width.toFloat(), boxSize.height.toFloat(),
                    minRadius = 14f * density,
                    maxRadius = minOf(boxSize.width, boxSize.height) * 0.26f
                )
                BubbleLayout.GRAVITY -> gravityBubbles(
                    weights, boxSize.width.toFloat(), boxSize.height.toFloat(),
                    minRadius = 12f * density,
                    maxRadius = minOf(boxSize.width, boxSize.height) * 0.20f
                )
            }
        }
    }

    // 每个球一个入场进度（可打断、互不阻塞）；关闭档直接就位
    val enters = remember(placed) { List(placed.size) { Animatable(if (motion.enabled) 0f else 1f) } }
    LaunchedEffect(placed, motion.level) {
        if (!motion.enabled) {
            enters.forEach { it.snapTo(1f) }
            return@LaunchedEffect
        }
        enters.forEach { it.snapTo(0f) }
        val spec = motion.menuBody(
            spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
            liteMillis = 160
        )
        enters.forEachIndexed { i, a ->
            launch {
                delay(i * 55L) // 错开一点点，落下来才有先后
                a.animateTo(1f, spec)
            }
        }
    }

    // 静止后的呼吸：只在标准 / 完整档保留，精简与关闭档不跑持续动画
    val phase = if (motion.level == AppMotionLevel.Standard || motion.level == AppMotionLevel.Full) {
        val breath = rememberInfiniteTransition(label = "bubbleBreath")
        val p by breath.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing)),
            label = "bubblePhase"
        )
        p
    } else 0f
    // 漂浮态的振幅放大 3 倍：球小、位置散，轻微浮动才看得出来
    val ampScale = if (layout == BubbleLayout.GRAVITY) 3.2f else 1f
    val amp = boxSize.width * 8e-4f * (1f + density) * ampScale

    // v2.74.0（无障碍）：气泡是自绘的圆形，读屏只能逐个念球里的字，听不出「这张图讲了什么」。
    // 在容器上挂一句总览：先说结论（几项、前三名），再让用户往下逐个球走。
    // 不做 mergeDescendants —— 合并会把每颗球的点击并进一个节点，就没法单独点了。
    val chartA11y = remember(items, total) {
        val top = items.take(3).joinToString("，") { s ->
            s.label + " " + Money.withSymbol(s.valueCents)
        }
        "资金分布气泡图，共 " + items.size + " 项：" + top
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .onSizeChanged { boxSize = it }
            .semantics { contentDescription = chartA11y }
    ) {
        if (placed.isEmpty()) return@Box

        val dark = colors.isDark
        val labelColor = if (dark) Color.White.copy(alpha = 0.92f) else Color(0xFF2A3346)
        val numberColor = if (dark) Color.White else Color(0xFF1B2434)

        placed.forEachIndexed { i, p ->
            val slice = items[i]
            val full = p.r * 2f
            val fullDp = with(densityScope) { full.toDp() }
            val rDp = fullDp / 2
            val percent = (slice.valueCents * 100.0 / total).toFloat()

            val level = when {
                rDp >= 32.dp -> LabelLevel.FULL
                rDp >= 20.dp -> LabelLevel.LABELED
                rDp >= 14.dp -> LabelLevel.MINI
                else -> LabelLevel.NONE
            }
            // 文字宽度上限 = 直径 74%：圆的四角是留白，占满直径会让字顶到弧线外
            val textWidth = fullDp * 0.74f
            // 底色：左上亮、右下浓。用同色系 lerp 而不是 "白 + 色" 两个极端，
            // 否则球的中间是一圈灰白，看着像塑料球而不是糖果球。
            val deep = if (dark) lerp(slice.color, Color.Black, 0.28f) else slice.color

            Box(
                Modifier
                    .size(fullDp)
                    .graphicsLayer {
                        val prog = enters[i].value
                        val bx = p.cx + sin(2.1f * i + phase) * amp
                        // 入场：从画布上方 90% 处落到目标点
                        val targetY = p.cy + cos(1.7f * i + 0.8f * phase) * amp
                        val by = targetY - (1f - prog) * size.height * 0.9f - (1f - prog) * p.r
                        translationX = bx - p.r
                        translationY = by - p.r
                        alpha = 0.25f + 0.75f * prog
                        // 落下时略微压扁一点，落地瞬间更像"球"而不是"圆片"
                        val squash = 1f + (1f - prog) * 0.06f
                        scaleX = squash
                        scaleY = 2f - squash
                    }
                    .shadow(
                        elevation = if (rDp >= 20.dp) 7.dp else 4.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = slice.color.copy(alpha = 0.30f),
                        spotColor = slice.color.copy(alpha = 0.36f)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                lerp(Color.White, slice.color, 0.10f),
                                lerp(Color.White, slice.color, 0.30f),
                                lerp(Color.White, deep, 0.62f),
                                lerp(Color.White, deep, 0.86f)
                            ),
                            center = Offset(full * 0.32f, full * 0.26f),
                            radius = full * 0.86f
                        )
                    )
                    // 高光 + 底部内反光：底色之上、文字之下（drawContent 把文字画回来）
                    .drawWithContent {
                        val w = size.width
                        val h = size.height
                        // ① 左上 45° 反光面（厘米是 52% 白 → 透明 → 12% 色）
                        drawCircle(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (dark) 0.30f else 0.52f),
                                    Color.Transparent,
                                    slice.color.copy(alpha = 0.12f)
                                ),
                                start = Offset(0f, 0f),
                                end = Offset(w, h)
                            )
                        )
                        // ② 底部内反光：光在球底积水，边缘一圈亮起来（厘米是 85% → 14% → 48%）
                        drawCircle(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (dark) 0.10f else 0.20f),
                                    slice.color.copy(alpha = 0.34f)
                                ),
                                startY = h * 0.42f,
                                endY = h
                            )
                        )
                        drawContent()
                    }
                    .then(
                        bubbleClickHandler(slice, onSliceClick)?.let { action ->
                            Modifier.clickable(onClick = action)
                        } ?: Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (level == LabelLevel.NONE) return@Box

                Column(
                    Modifier.width(textWidth),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (level) {
                        LabelLevel.FULL, LabelLevel.LABELED -> {
                            fitLabel(slice.label, textWidth)
                                ?.let { (txt, size) ->
                                    Text(
                                        txt,
                                        fontSize = size,
                                        fontWeight = FontWeight.SemiBold,
                                        color = labelColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Clip,
                                        textAlign = TextAlign.Center
                                    )
                                }
                        }
                        LabelLevel.MINI -> {
                            fitLabel(slice.label.take(2), textWidth)?.let { (txt, size) ->
                                Text(
                                    txt,
                                    fontSize = size,
                                    fontWeight = FontWeight.SemiBold,
                                    color = labelColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                    textAlign = TextAlign.Center
                                )
                            } ?: Text(
                                "${percent.roundToInt()}%",
                                fontSize = TypeScale.caption,
                                color = labelColor.copy(alpha = 0.8f),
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
                            "¥" + Money.text(slice.valueCents),
                            fontSize = TypeScale.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = numberColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (level == LabelLevel.FULL || level == LabelLevel.LABELED) {
                        Text(
                            "${percent.roundToInt()}%",
                            fontSize = TypeScale.caption,
                            color = labelColor.copy(alpha = 0.78f),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // 形态切换：右上角一颗小方块，点一次换一种，图标就是当前形态
        // v2.74.0：视觉 28dp 不变，外面套 40dp 命中区（28dp 点按太容易落空）
        Box(Modifier.align(Alignment.TopEnd)) {
            Box(
                Modifier
                    .size(40.dp)
                    .clickable(onClickLabel = "切换气泡形态") {
                        layoutIndex = (layoutIndex + 1) % BubbleLayout.entries.size
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(ContShapes.of(9.dp))
                        .background(colors.field.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        layout.icon,
                        contentDescription = "切换气泡形态，当前${layout.label}",
                        tint = colors.sub,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

/**
 * 气泡的点击回调：只要提供 onSliceClick 就能点，不再按 id 排除。
 *
 * v2.86.1 起 `id = 0` 是真实可下钻的「未分类」，`id = -1` 才是合并出来的「其他」；
 * 旧条件 `slice.id != 0L` 会把未分类气泡误禁掉。是否可下钻交给调用方按 [DonutSlice.drillable] 判断
 * （与其他不可下钻的提示保持一致）。
 */
internal fun bubbleClickHandler(
    slice: DonutSlice,
    onSliceClick: ((Long) -> Unit)?
): (() -> Unit)? = onSliceClick?.let { cb -> { cb(slice.id) } }

/** 气泡的三种形态（对齐厘米记账 `layout_mode` 0/1/2） */
enum class BubbleLayout(val label: String, val icon: ImageVector) {
    PACKED("堆叠", Icons.Rounded.StackedBarChart),
    SPACED("散开", Icons.Rounded.BubbleChart),
    GRAVITY("漂浮", Icons.Rounded.BlurOn);

    companion object {
        fun of(index: Int): BubbleLayout = entries.getOrElse(index % entries.size) { PACKED }
    }
}

private enum class LabelLevel { FULL, LABELED, MINI, NONE }

/** 打包结果：圆半径与圆心（画面坐标，px，y 向下） */
internal data class PackedBubble(val r: Float, val cx: Float, val cy: Float)

/**
 * 底部对齐圆打包（幂等、无随机）。
 *
 * @param weights 各分类占比（已归一化，和 = 1）
 * @return 与 weights 同序的圆；放不下时整体等比缩小后再试，最多 8 轮
 */
internal fun packBubbles(
    weights: List<Float>,
    width: Float,
    height: Float,
    minRadius: Float,
    maxRadius: Float
): List<PackedBubble> {
    if (weights.isEmpty() || width <= 0f || height <= 0f) return emptyList()

    var scale = 1f
    repeat(8) {
        val radii = radiiOf(weights, width, height, minRadius, maxRadius, scale)
        val packed = tryPack(radii, width, height)
        if (packed != null) return packed
        scale *= 0.88f // 整体缩小再试，保证最终一定能放下
    }
    // 兜底：极窄画布（比如折叠屏分栏）时按顺序贴底横排，宁可挤也不返回空
    val r = minRadius
    return weights.indices.map { i ->
        val x = (r + i * (r * 2.05f)).coerceAtMost((width - r).coerceAtLeast(r))
        PackedBubble(r, x, height - r)
    }
}

/**
 * v2.55.0 · **散开**形态：球沿黄金角螺旋铺满画布，再跑几轮斥力把重叠推开。
 *
 * 为什么是螺旋：直接按网格排会让最大的球永远在左上角，看着像表格而不是「分布」；
 * 黄金角（137.5°）能保证任意 n 个点的方向都不扎堆，这是植物叶子在茎上的排列方式。
 */
internal fun spacedBubbles(
    weights: List<Float>,
    width: Float,
    height: Float,
    minRadius: Float,
    maxRadius: Float
): List<PackedBubble> {
    if (weights.isEmpty() || width <= 0f || height <= 0f) return emptyList()
    val n = weights.size
    val maxW = weights.max().coerceAtLeast(1e-6f)
    val short = minOf(width, height)

    var scale = 1f
    repeat(6) {
        val radii = weights.map { w ->
            (short * 0.185f * sqrt(w / maxW) * scale).coerceIn(minRadius, maxRadius)
        }
        val xs = FloatArray(n)
        val ys = FloatArray(n)
        // 黄金角螺旋初值：半径按 sqrt(i/n) 张开，画布是扁的所以纵向压 0.86
        for (i in 0 until n) {
            val ang = i * 2.3999632f
            val rr = sqrt((i + 0.6f) / n) * short * 0.42f
            xs[i] = width / 2f + cos(ang) * rr
            ys[i] = height / 2f + sin(ang) * rr * 0.86f
        }
        relax(xs, ys, radii, width, height)
        if (spacedOk(xs, ys, radii)) {
            return List(n) { i -> PackedBubble(radii[i], xs[i], ys[i]) }
        }
        scale *= 0.86f
    }
    // 兜底：散不开就退回打包，宁可挤成堆也不能返回空
    return packBubbles(weights, width, height, minRadius, maxRadius)
}

/**
 * v2.55.0 · **漂浮**形态：球更小、位置由索引的确定性伪随机决定、允许互相穿插。
 *
 * 不做物理下落 —— 那一套落点随机、还要跑几十帧。这里用 sin-hash 生成稳定坐标，
 * 同一份数据每次进来长一个样，球与球轻微重叠反而更像「悬在空中的一团」。
 */
internal fun gravityBubbles(
    weights: List<Float>,
    width: Float,
    height: Float,
    minRadius: Float,
    maxRadius: Float
): List<PackedBubble> {
    if (weights.isEmpty() || width <= 0f || height <= 0f) return emptyList()
    val maxW = weights.max().coerceAtLeast(1e-6f)
    val short = minOf(width, height)
    return weights.mapIndexed { i, w ->
        val r = (short * 0.115f * sqrt(w / maxW)).coerceIn(minRadius * 0.85f, maxRadius)
        val ax = pseudo(i, 1f)
        val ay = pseudo(i, 2f)
        val cx = (r + ax * (width - 2 * r)).coerceIn(r, (width - r).coerceAtLeast(r))
        val cy = (r + ay * (height - 2 * r)).coerceIn(r, (height - r).coerceAtLeast(r))
        PackedBubble(r, cx, cy)
    }
}

/** 确定性伪随机（0..1）：sin-hash，避免用 Random 让每次进页面位置都在跳 */
private fun pseudo(i: Int, salt: Float): Float {
    val v = sin(i * 12.9898f + salt * 78.233f) * 43758.5453f
    return v - kotlin.math.floor(v)
}

/** 斥力松弛：把重叠的两两推开，再夹回画布内 */
private fun relax(
    xs: FloatArray,
    ys: FloatArray,
    radii: List<Float>,
    width: Float,
    height: Float
) {
    val n = xs.size
    repeat(28) {
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                var dx = xs[j] - xs[i]
                var dy = ys[j] - ys[i]
                var d = sqrt(dx * dx + dy * dy)
                if (d < 0.01f) {
                    // 完全重合：给一个固定方向推开，避免除零
                    dx = 1f
                    dy = 0f
                    d = 1f
                }
                val need = radii[i] + radii[j] + 2f
                if (d < need) {
                    val push = (need - d) / 2f
                    val ux = dx / d
                    val uy = dy / d
                    xs[i] -= ux * push
                    ys[i] -= uy * push
                    xs[j] += ux * push
                    ys[j] += uy * push
                }
            }
        }
        for (i in 0 until n) {
            xs[i] = xs[i].coerceIn(radii[i], (width - radii[i]).coerceAtLeast(radii[i]))
            ys[i] = ys[i].coerceIn(radii[i], (height - radii[i]).coerceAtLeast(radii[i]))
        }
    }
}

private fun spacedOk(xs: FloatArray, ys: FloatArray, radii: List<Float>): Boolean {
    for (i in xs.indices) {
        for (j in i + 1 until xs.size) {
            val dx = xs[i] - xs[j]
            val dy = ys[i] - ys[j]
            val d = sqrt(dx * dx + dy * dy)
            if (d < radii[i] + radii[j] - 0.6f) return false
        }
    }
    return true
}

/**
 * 半径：面积正比于占比（即半径 ∝ √占比），再整体缩放到「总面积占画布 [AREA_RATIO]」。
 * 不按面积算的话，33% 的球看起来会比 2% 的大十倍以上。
 */
private const val AREA_RATIO = 0.42f

private fun radiiOf(
    weights: List<Float>,
    width: Float,
    height: Float,
    minRadius: Float,
    maxRadius: Float,
    scale: Float
): List<Float> {
    val maxW = weights.max().coerceAtLeast(1e-6f)
    val sumSq = weights.sumOf { (it / maxW).toDouble() }.toFloat()
    val targetArea = width * height * AREA_RATIO * scale
    val k = sqrt(targetArea / (PI.toFloat() * sumSq))
    return weights.map { w ->
        (k * sqrt(w / maxW)).coerceIn(minRadius, maxRadius)
    }
}

/** 逐个放圆；任何一个放不进去就整体失败（交给调用方缩小重试） */
private fun tryPack(radii: List<Float>, width: Float, height: Float): List<PackedBubble>? {
    data class Placed(val x: Float, val yFromBottom: Float, val r: Float)

    val placed = ArrayList<Placed>(radii.size)
    for (r in radii) {
        // 候选 x：贴左壁、贴右壁、居中、以及与每个已放圆左右相切的位置
        val candidates = LinkedHashSet<Float>()
        candidates += r
        candidates += width - r
        candidates += width / 2f
        placed.forEach { p ->
            candidates += p.x
            candidates += p.x - (p.r + r)
            candidates += p.x + (p.r + r)
        }

        var bestY = Float.MAX_VALUE
        var bestX = width / 2f
        for (x in candidates) {
            if (x < r - 0.01f || x > width - r + 0.01f) continue
            // 从地面往上抬：必须高过所有与它相交的已放圆
            var y = r
            for (p in placed) {
                val dx = abs(x - p.x)
                val rr = p.r + r
                if (dx < rr) {
                    y = maxOf(y, p.yFromBottom + sqrt(rr * rr - dx * dx))
                }
            }
            if (y + r > height + 0.5f) continue // 这一列放不下，换下一个候选
            // 先比谁低；高度相同则比谁更靠中线（视觉更稳，也不会全挤在一边）
            val better = y < bestY - 0.01f ||
                (abs(y - bestY) <= 0.01f && abs(x - width / 2f) < abs(bestX - width / 2f))
            if (better) {
                bestY = y
                bestX = x
            }
        }
        if (bestY == Float.MAX_VALUE) return null
        placed += Placed(bestX, bestY, r)
    }
    return placed.map { PackedBubble(r = it.r, cx = it.x, cy = height - it.yFromBottom) }
}

/**
 * 在 [textWidth] 里放下分类名：字号按「宽度 ÷ 字数」自适应，封顶 [maxSp]；
 * 连最小字号都放不下就减字，一个字也放不下返回 null。
 * 中文字宽 ≈ 字号，所以直接用 dp 宽度除以字数（留 6% 余量防顶边）。
 *
 * ### 候选顺序（v2.27.0 改）
 *
 * **完整名 → 前两字 → 首字**，刻意**跳过「前三字」**。
 *
 * 原来是从 `take(3)` 开始逐字递减，于是 4 字分类名必然被切成 3 字：
 * 「餐饮美食 → 餐饮美」「交通出行 → 交通出」「人情往来 → 人情往」。
 * 这个长度正好断在词中间，读起来像错字，比缩字号或退成 2 字难看得多。
 *
 * 中文分类名以 2 字和 4 字为主，前两字几乎总是完整的词（餐饮 / 交通 / 购物 / 人情），
 * 所以退字时直接跳到 2 字。3 字名（其他 / 通讯费）本身就在「完整名」这一步处理掉了。
 */
/**
 * v2.80.0：标签只允许两档字号（正文 / 辅助），放不下就**截字**而不是算出一个中间值。
 *
 * 以前按 `宽度 / 字数` 算 sp，会得到 8.5 / 9.7 / 12.3 这类任意字号 —— 一屏气泡里就有四五种字号。
 * 现在先试正文档，放不下退辅助档，还放不下继续截字；都不行就不画（返回 null）。
 */
private fun fitLabel(label: String, textWidth: Dp): Pair<String, TextUnit>? {
    // 自定义分类名可能很长，先封到 4 字：再长缩下去字号会小到看不清
    val full = if (label.length > 4) label.take(4) else label
    val candidates = buildList {
        add(full)
        if (full.length > 2) add(full.take(2))
        if (full.length > 1) add(full.take(1))
    }
    for (c in candidates) {
        val fit = textWidth.value * 0.94f / c.length
        if (fit >= TypeScale.body.value) return c to TypeScale.body
        if (fit >= TypeScale.caption.value) return c to TypeScale.caption
    }
    return null
}
