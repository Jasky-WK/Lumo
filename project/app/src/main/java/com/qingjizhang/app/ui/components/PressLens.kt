package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import com.qingjizhang.app.ui.theme.AppMotionLevel
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.LocalReduceEffects
import com.qingjizhang.app.ui.theme.Radius
import kotlinx.coroutines.launch
import kotlin.math.min
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * v2.44.0 · 点击涟漪透镜。
 *
 * ## 它是什么
 * 手指按下去的那一刻，以**触点**为圆心长出一圈「透镜」：中心提亮、边缘一圈细高光，
 * 半径从 0 涨到约元素对角线的一半，松手时反向收回。
 * 视觉上像玻璃被指尖压出一个凸起——和底栏、FAB 那种整块玻璃的折射是同一套语言。
 *
 * ## 为什么不是真折射
 * 厘米记账那个是真折射：它在 AGSL 里采样**背景纹理**，按圆心做径向放大。
 * 本项目页面内拿不到背景纹理——[com.qingjizhang.app.ui.components.LocalGlassBackdrop]
 * 恒为 null，因为给页面内的控件下发 AppRoot 那块 backdrop 会造成「图层采样自己」，
 * RenderThread 直接崩（v2.22.1 的血泪教训，见 AppRoot 里的长注释）。
 * 想让页面内也有真折射，得给每个可点元素单独套一层内部 layerBackdrop 再采样，
 * 每帧多一次图层合成——在列表里滚动就是灾难。
 *
 * 所以这里走**仿制**路径：径向渐变 + 双环高光。代价是「看不见背景被放大」，
 * 收益是零额外图层、零崩溃风险。底栏和浮层那边仍然是真折射，
 * 用户能感知到「这个 App 的玻璃有厚度」，只是这一段最贵的部分做了取舍。
 *
 * ## 降级
 * - 动效档位 `Off`：完全不画（按压只保留元素自己的 scale 反馈）；
 * - `Lite`：只保留中心提亮，不画双环；
 * - 系统「移除动画」：同 `Off`。
 *
 * ## 用法
 * 把原来 `Modifier.clickable { ... }` 的元素换成：
 * ```
 * PressLens(shape = ContShapes.of(Radius.pill), onClick = { ... }) {
 *     // 原来的内容
 * }
 * ```
 * 注意 [onClick] 为空时它只做视觉，不吃点击（用于本身已有手势的容器）。
 */
@Composable
fun PressLens(
    modifier: Modifier = Modifier,
    shape: Shape = ContShapes.of(Radius.lg),
    onClick: (() -> Unit)? = null,
    /**
     * 只要视觉、不要点击（例如本身已有长按手势的卡片）。
     *
     * 为什么不能「onClick 为 null 就自动当视觉用」：那样每一处忘记传 onClick 的地方
     * 都会默默长出按压光斑，看起来能点却没反应 —— 比不加更难查。
     */
    visualOnly: Boolean = false,
    /** 透镜最大半径相对元素短边的比例。太大（>0.8）会溢出到卡片边缘外，看起来脏 */
    radiusRatio: Float = 0.62f,
    content: @Composable BoxScope.() -> Unit
) {
    val motion = LocalAppMotion.current
    val reduce = LocalReduceEffects.current
    val animate = motion.level != AppMotionLevel.Off && !reduce

    var pressed by remember { mutableStateOf(false) }
    // 0 = 无按压，1 = 完全展开。用 Animatable 而不是 animateFloatAsState，
    // 因为关闭档要能「立刻归零」，animateFloatAsState 拿不到这个控制权。
    //
    // v2.56.0：时长改走 [AppMotion.pressProgress]（厘米 `pressProgress` = spring(ζ=1, K=1000)）。
    // 以前按下 120ms tween / 松手 220ms tween，是两条**线性**曲线：长出来没有加速度、
    // 收回去也不会「先快后慢」，所以看着像一块不透明色片在淡入淡出，而不是玻璃被压出凸起。
    val glow = remember { Animatable(0f) }
    /**
     * 光斑中心的平滑跟随（v2.56.0）。
     *
     * 以前 `center` 是直接写 state 的 —— 手指抖一下光斑就跳一下，高光像贴纸贴在指腹上。
     * 厘米把 pressed 位置过一层 `spring(ζ=0.5, K=300)` 才拿去当 uniform，
     * 光斑会微微滞后、抬手时略微过冲，才像一块有黏性的玻璃。
     *
     * 这里用 Animatable 而不是派生 state：连续手指事件会**互相取消**目标
     * （Animatable 的语义是「转向新目标」），不会像 launch + 锁那样排队 —— 那是
     * v2.52.0 左滑卡顿的病根。事件频率只有 60~120Hz，单值动画的开销可以忽略。
     */
    val spot = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    // ⚠️ 必须用外部 scope：`awaitEachGesture` 的 lambda 是 RestrictedSuspending 作用域，
    // 里面不能调 `Animatable.snapTo`（只能调该作用域自己声明的 suspend 扩展），
    // 也不能直接 `launch`（它不是 CoroutineScope）。
    // 每个事件 launch 一次是安全的：`Animatable.animateTo` 同优先级会**取消**上一次，
    // 语义就是「转向新目标」，不会排队 —— v2.52.0 左滑卡顿的根因是排队，不是 launch 本身。
    val scope = rememberCoroutineScope()

    LaunchedEffect(pressed) {
        if (!animate) {
            glow.snapTo(0f)
            return@LaunchedEffect
        }
        if (pressed) {
            glow.animateTo(1f, motion.pressProgress())
        } else {
            glow.animateTo(0f, motion.pressProgress())
        }
    }

    // 既可以点、也可以只做视觉；两者都没有时完全不接管手势（元素行为保持原样）
    val interactive = onClick != null || visualOnly

    Box(
        modifier
            .clip(shape)
            .then(
                if (interactive) Modifier.pointerInput(onClick, animate) {
                    // ⚠️ 这里**不能**用 detectTapGestures：
                    // 它在按下时就会 `down.consume()`，把事件吃掉，同一片区域上层
                    // 那些「长按看小票」之类的 pointerInput 就再也收不到 —— 外观是好的，
                    // 长按却悄悄失效了（首页结余卡踩过这个坑）。
                    // 手写一遍、全程不消费，才能和别人的手势共存。
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // 按下那一刻光斑要**立刻**落在指尖，不能从上一个位置飘过来
                        scope.launch { spot.snapTo(down.position) }
                        pressed = true
                        var moved = 0f
                        var dropped = false
                        val slop = viewConfiguration.touchSlop
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id }
                            if (ch == null) {
                                dropped = true
                                break
                            }
                            if (!ch.pressed) break
                            moved += ch.positionChange().getDistance()
                            if (moved > slop) {
                                dropped = true
                                break
                            }
                            // 指尖在动 → 光斑慢半拍追上去（厘米同款 spring(0.5, 300)）
                            if (animate) scope.launch { spot.animateTo(ch.position, motion.track()) }
                        }
                        pressed = false
                        // 滑走 / 被系统收走都不算点击；只有「按下没动就抬起」才触发
                        if (!dropped && moved <= slop) onClick?.invoke()
                    }
                } else Modifier
            )
    ) {
        content()

        val p = glow.value
        if (p > 0.01f) {
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        val c = spot.value
                        val maxR = min(size.width, size.height) * radiusRatio / 0.62f
                        val r = (maxR * p).coerceAtLeast(1f)
                        // 中心提亮：模拟「玻璃变厚 → 透光更多」
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.34f * p),
                                    Color.White.copy(alpha = 0.16f * p),
                                    Color.Transparent
                                ),
                                center = c,
                                radius = r
                            ),
                            radius = r,
                            center = c
                        )
                        // 双环高光：一圈亮、一圈更淡。单环像描边，双环才有「凸起边缘」的体积感
                        if (motion.level != AppMotionLevel.Lite) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.28f * p),
                                radius = r * 0.94f,
                                center = c,
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.12f * p),
                                radius = r,
                                center = c,
                                style = Stroke(width = 2.4.dp.toPx())
                            )
                        }
                    }
            )
        }
    }
}
