package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
import com.qingjizhang.app.util.Money
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 分类气泡图（v2.24 重写布局）。
 *
 * **换掉了原来那套物理模拟**。之前是「球从上面掉下来 + 重力 + 冲量碰撞」，
 * 结果是：落点由物理过程决定，同一份数据每次进页面位置都不一样；
 * 小分类常被挤到角落；而且静止前要跑满几十帧。
 *
 * 现在照厘米记账 `ReportCategoryBubblesKt` 的做法：**确定性底部对齐圆打包**
 * （见 `文档/规划/厘米记账逆向/05` §5.2）——
 * - 按金额从大到小依次落位，候选 x = 贴左 / 贴右 / 居中 / 与已放圆的左右切点；
 * - 每个候选 x 取「不压在上方任何一个圆之下」的最低高度，同高度优先靠近中线；
 * - 纯几何、无随机、O(n²)（n ≤ 8），同一份数据永远长一个样，且**一定不重叠**；
 * - 入场保留「从上方落下」的观感，改成错开的弹簧（stagger + spring），不再跑物理循环；
 * - 静止后只有一层极小的呼吸抖动（振幅 = 画布宽 × 8e-4，频率按索引错开）。
 *
 * 动画全部走 `graphicsLayer` 的 lambda，读状态只触发**绘制**阶段，不重组。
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

    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    // 布局结果：与 items 一一对应的半径 + 圆心（画面坐标，px）
    val placed = remember(items, boxSize) {
        if (boxSize.width <= 0 || boxSize.height <= 0) emptyList()
        else packBubbles(
            weights = items.map { it.valueCents.toFloat() / total },
            width = boxSize.width.toFloat(),
            height = boxSize.height.toFloat(),
            minRadius = 16f * density,
            maxRadius = minOf(boxSize.width, boxSize.height) * 0.34f
        )
    }

    // 每个球一个入场进度（可打断、互不阻塞）
    val enters = remember(placed) { List(placed.size) { Animatable(0f) } }
    LaunchedEffect(placed) {
        enters.forEach { it.snapTo(0f) }
        enters.forEachIndexed { i, a ->
            launch {
                delay(i * 55L) // 错开一点点，落下来才有先后
                a.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
            }
        }
    }

    // 静止后的呼吸：一个小数在转，读它只影响绘制
    val breath = rememberInfiniteTransition(label = "bubbleBreath")
    val phase by breath.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing)),
        label = "bubblePhase"
    )
    val amp = boxSize.width * 8e-4f * (1f + density)

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .onSizeChanged { boxSize = it }
    ) {
        if (placed.isEmpty()) return@Box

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
                                lerp(Color.White, slice.color, 0.03f),
                                lerp(Color.White, slice.color, 0.09f),
                                lerp(Color.White, slice.color, 0.18f),
                                lerp(Color.White, slice.color, 0.30f)
                            ),
                            center = Offset(full * 0.34f, full * 0.27f),
                            radius = full * 0.80f
                        )
                    )
                    .then(
                        if (onSliceClick != null && slice.id != 0L)
                            Modifier.clickable { onSliceClick(slice.id) }
                        else Modifier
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
                            fitLabel(slice.label, textWidth, if (level == LabelLevel.FULL) 13f else 11f, 8.5f)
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
                            fitLabel(slice.label.take(2), textWidth, 9f, 7.5f)?.let { (txt, size) ->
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
                                "${percent.roundToInt()}%",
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
                            "¥" + Money.text(slice.valueCents),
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
                            "${percent.roundToInt()}%",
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
private fun fitLabel(label: String, textWidth: Dp, maxSp: Float, minSp: Float): Pair<String, TextUnit>? {
    // 自定义分类名可能很长，先封到 4 字：再长缩下去字号会小到看不清
    val full = if (label.length > 4) label.take(4) else label
    val candidates = buildList {
        add(full)
        if (full.length > 2) add(full.take(2))
        if (full.length > 1) add(full.take(1))
    }
    for (c in candidates) {
        val size = (textWidth.value * 0.94f / c.length).coerceAtMost(maxSp)
        if (size >= minSp) return c to TextUnit(size, TextUnitType.Sp)
    }
    return null
}
