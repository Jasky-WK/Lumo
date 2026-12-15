package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.LocalAppColors
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.liquidGlass
import com.qingjizhang.app.ui.theme.rememberInteractiveGlass
import kotlin.math.roundToInt
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 液态玻璃滑块（v2.26.0）。
 *
 * 项目原先**一个 Slider 都没有**（预算预警线这类数值项全靠弹窗里几个 chip 硬选），
 * 所以这不是照抄 Material 的皮，而是按「浮在轨道上的一颗玻璃珠」来做：
 *
 * - **轨道**：6dp 胶囊，两端各内缩半个拇指。未填充走 `field`，已填充走品牌色横向渐变。
 *   左侧不内缩的话，拇指滑到最左时轨道会从球里穿出去一截。
 * - **拇指**：26dp 玻璃球。有 [backdrop] 时走真折射（`clear = true`，只留折射 + 边缘光）；
 *   没有时走仿制路径并被染成卡片白，靠顶部高光 + 自绘落影表达体积。
 *   **设置页这种「卡片内部」不传 backdrop**：背后就是白卡片，采回来还是白的，
 *   硬做折射是负收益（见 MEMORY「玻璃只该用在浮层」）。
 * - **提交时机**：拖动过程只改本地状态，**抬手才回调 [onValueChange]**。
 *   预算预警线的回调会弹提示条，每帧回调就是一路刷屏。
 * - **命中区**：整个控件高度（气泡区 + 球高），不是那条 6dp 的轨道 —— 手指点不中细线。
 * - **落影自绘**：圆形控件不能用 `Modifier.shadow`（部分机型会把圆形离散成多边形，
 *   底栏加号踩过一次），所以用 Canvas 画一个偏移 2.5dp 的淡黑圆。
 */
@Composable
fun GlassSlider(
    /** 当前值，0..1 */
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    /** 分段数：0 = 连续；N = 把 0..1 切成 N 段（共 N+1 个可选点） */
    steps: Int = 0,
    enabled: Boolean = true,
    /** 真折射采样源。页面内的滑块不要传（背后是白卡片，折射无意义） */
    backdrop: Backdrop? = null,
    /** 拖动时冒在拇指上方的文字；返回 null 则气泡不出现 */
    valueLabel: ((Float) -> String?)? = null,
    /** 读屏念的状态描述 */
    stateDescription: String? = null
) {
    val c = LocalAppColors.current
    val density = LocalDensity.current

    val thumbSize = 26.dp
    val trackHeight = 6.dp
    val bubbleArea = 22.dp

    val thumbPx = with(density) { thumbSize.toPx() }
    val trackPx = with(density) { trackHeight.toPx() }
    val bubblePx = with(density) { bubbleArea.toPx() }

    val touch = rememberInteractiveGlass()

    // 拖动中的实时值。null = 没在拖（显示外部 value）
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val shown = (dragValue ?: value).coerceIn(0f, 1f)
    val motion = LocalAppMotion.current

    val pressScale by animateFloatAsState(
        targetValue = if (dragValue != null) motion.pressScaleFor(1.14f) else 1f,
        // v2.56.0：统一按压曲线
        animationSpec = motion.press(),
        label = "sliderThumbScale"
    )
    val labelText = valueLabel?.invoke(shown)
    val bubbleAlpha by animateFloatAsState(
        targetValue = if (dragValue != null && labelText != null) 1f else 0f,
        animationSpec = motion.quick(140),
        label = "sliderBubble"
    )

    /** 把 x 像素换算成 0..1（按分段吸附） */
    fun valueAt(x: Float, widthPx: Float): Float {
        // 球心的可移动范围 = 控件宽 - 球直径，两端各内缩半个球
        val usable = (widthPx - thumbPx).coerceAtLeast(1f)
        val raw = ((x - thumbPx / 2f) / usable).coerceIn(0f, 1f)
        if (steps <= 0) return raw
        val seg = (steps + 1).toFloat()
        return ((raw * seg).roundToInt() / seg).coerceIn(0f, 1f)
    }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(bubbleArea + thumbSize)
            .padding(top = bubbleArea)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f, if (steps > 0) steps else 0)
                if (stateDescription != null) this.stateDescription = stateDescription
                if (enabled) setProgress { target ->
                    onValueChange(target.coerceIn(0f, 1f))
                    true
                }
            }
            .pointerInput(enabled, steps) {
                if (!enabled) return@pointerInput
                val widthPx = size.width.toFloat()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var last = valueAt(down.position.x, widthPx)
                    dragValue = last
                    touch.down(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        last = valueAt(ch.position.x, widthPx)
                        dragValue = last
                        touch.move(ch.position)
                        ch.consume()
                    }
                    touch.release()
                    dragValue = null
                    // 抬手才提交：中途回调会一路刷提示条
                    onValueChange(last)
                }
            }
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val usable = (widthPx - thumbPx).coerceAtLeast(1f)
        val thumbX = usable * shown

        // ---- 轨道 ----
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(thumbSize)
                .align(Alignment.BottomStart)
        ) {
            val cy = size.height / 2f
            val cr = CornerRadius(trackPx / 2f)
            val startX = thumbPx / 2f
            val endX = size.width - thumbPx / 2f
            val trackW = (endX - startX).coerceAtLeast(0f)
            if (trackW > 0f) {
                drawRoundRect(
                    color = c.field,
                    topLeft = Offset(startX, cy - trackPx / 2f),
                    size = Size(trackW, trackPx),
                    cornerRadius = cr
                )
                val fillW = trackW * shown
                if (fillW > 0.5f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(c.primaryLight, c.primary),
                            startX = startX,
                            endX = startX + trackW
                        ),
                        topLeft = Offset(startX, cy - trackPx / 2f),
                        size = Size(fillW, trackPx),
                        cornerRadius = cr
                    )
                }
            }
        }

        // ---- 拇指 ----
        Box(
            Modifier
                .offset { IntOffset(thumbX.roundToInt(), 0) }
                .size(thumbSize)
                .align(Alignment.BottomStart)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    alpha = if (enabled) 1f else 0.45f
                }
        ) {
            // 自绘落影（圆形不能用 Modifier.shadow）
            Canvas(Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.Black.copy(alpha = if (c.isDark) 0.34f else 0.13f),
                    radius = size.minDimension / 2f * 0.92f,
                    center = center + Offset(0f, 2.5.dp.toPx())
                )
            }
            // 玻璃层
            Box(
                Modifier
                    .matchParentSize()
                    .then(
                        if (backdrop != null) {
                            Modifier.liquidGlass(
                                level = GlassLevel.Thick,
                                shape = CircleShape,
                                round = true,
                                backdrop = backdrop,
                                pointer = touch,
                                pointerLight = 0.34f,
                                dispersion = true,
                                clear = true
                            )
                        } else {
                            Modifier.liquidGlass(
                                level = GlassLevel.Thick,
                                shape = CircleShape,
                                accent = c.card,
                                round = true,
                                pointer = touch,
                                pointerLight = 0.34f,
                                dispersion = true
                            )
                        }
                    )
            )
            // 中心一小撮品牌色：纯白球在浅色卡片上边界很虚，这点颜色帮它「落地」
            Canvas(Modifier.matchParentSize()) {
                drawCircle(
                    color = c.primary.copy(alpha = 0.15f),
                    radius = size.minDimension * 0.17f
                )
            }
        }

        // ---- 拖动时的数值气泡 ----
        if (labelText != null) {
            val bubbleW = 56.dp
            val bubbleWPx = with(density) { bubbleW.toPx() }
            Box(
                Modifier
                    .offset {
                        val raw = thumbX + thumbPx / 2f - bubbleWPx / 2f
                        IntOffset(
                            raw.coerceIn(0f, (widthPx - bubbleWPx).coerceAtLeast(0f)).roundToInt(),
                            0
                        )
                    }
                    .align(Alignment.TopStart)
                    .graphicsLayer { alpha = bubbleAlpha }
                    .width(bubbleW)
                    .height(bubbleArea)
                    .clip(ContShapes.of(7.dp))
                    .background(c.primaryBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelText,
                    fontSize = TypeScale.caption,
                    fontWeight = FontWeight.Bold,
                    color = c.primaryText,
                    maxLines = 1
                )
            }
        }
    }
}
