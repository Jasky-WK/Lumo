package com.qingjizhang.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 主题色**整页圆形扩散**（v2.99.0 · 09 台账 #9）。
 *
 * v2.95.0 那版只做了「色点自身的扩散脉冲」—— 注释里写得很清楚：存根是
 * 「整页换肤从点击点扩散」，那要接管 Window 层做全屏遮罩，所以当时退了一步。
 * 这一版把它真正做出来。
 *
 * ## 做法（Material 那套「circular reveal 换肤」）
 *
 * 1. 点色点 → 只发**请求**，**先不换肤**（[ThemeRevealController.request]）。
 * 2. [ThemeRevealHost] 拿到请求 → 用 `PixelCopy` 抓一张**整窗旧主题快照**。
 *    抓的是屏幕上已经合成好的那一帧，所以玻璃折射、模糊、状态栏、底栏全都在里面，
 *    比 `View.draw(Canvas)` 靠谱得多（后者在硬件加速下会漏掉 RenderNode 内容）。
 * 3. 快照到手 → 才真的换肤（`request.apply()`），同时把快照盖在最上面，
 *    用一个**从点击点不断长大的圆洞**把新主题露出来。
 * 4. 洞长到覆盖全屏 → 撤掉遮罩。
 *
 * 「先抓帧、后换肤」这个顺序是整件事的关键：换肤和抓帧必须分在两帧里，
 * 否则抓到的一定是**新**主题，动画就没了。
 *
 * ## 降级
 *
 * - 动效档 = 关闭 → 不抓帧、不放动画，直接换肤；
 * - 拿不到 Activity / 窗口还没尺寸 / `PixelCopy` 失败 → 同上，直接换肤（不留半截遮罩）；
 * - 扩散期间**吞掉所有触摸**：否则用户会在「旧快照盖着新页面」的时候切页，画面会很怪。
 *
 * ⚠️ 快照是一整屏的 ARGB_8888（1080×2400 ≈ 10MB），但同一时刻最多只有一张
 * （扩散期间新请求会被 [ThemeRevealController.request] 丢掉），GC 足够，不手动 recycle
 * —— 手动 recycle 有「画到一半被回收」的风险，收益不值。
 */
@Stable
class ThemeRevealController {

    /** 正在处理的那次请求；null = 空闲。只给 [ThemeRevealHost] 看 */
    internal var active by mutableStateOf<ThemeRevealRequest?>(null)
        private set

    /** 抓到的旧主题整窗快照；null = 还没抓到 */
    internal var frame by mutableStateOf<ImageBitmap?>(null)
        private set

    /** 每次请求 +1，用来当 `remember` / `LaunchedEffect` 的 key（请求里带 lambda，不能靠 equals） */
    internal var token by mutableStateOf(0)
        private set

    /**
     * 请求一次「从 [originInRoot] 扩散开」的换肤。
     *
     * @param originInRoot 圆心，用 `positionInRoot()` 坐标系（和遮罩自己算的偏移同一套）
     * @param apply 真正换肤的动作，**在快照抓到之后**才会被调用
     */
    fun request(originInRoot: Offset, apply: () -> Unit) {
        // 扩散期间不接新请求：一屏盖两张快照会糊，而且第二张抓到的是「半新半旧」的画面
        if (active != null) return
        token++
        frame = null
        active = ThemeRevealRequest(originInRoot, apply)
    }

    internal fun onCaptured(image: ImageBitmap) {
        frame = image
    }

    internal fun finish() {
        active = null
        frame = null
    }
}

/** 一次扩散请求：圆心 + 换肤动作 */
internal class ThemeRevealRequest(
    val originInRoot: Offset,
    val apply: () -> Unit
)

/**
 * 设置页通过它发请求。**null 表示当前环境没有扩散宿主**（预览 / 单测），
 * 调用点要退回「直接换肤」。
 */
val LocalThemeReveal = staticCompositionLocalOf<ThemeRevealController?> { null }

/**
 * 扩散的绘制端。必须放在 **AppRoot 根 Box 的最后**（内容 + 底栏 + 玻璃浮层 + 通知全之后），
 * 否则遮罩会被后画的东西压住。
 */
@Composable
fun ThemeRevealHost(controller: ThemeRevealController) {
    val request = controller.active ?: return
    val view = LocalView.current
    val motion = LocalAppMotion.current

    // ---- 1) 抓旧主题整窗快照（抓到了才换肤）----
    LaunchedEffect(controller.token) {
        val window = view.context.findActivity()?.window
        val w = view.rootView.width
        val h = view.rootView.height
        if (!motion.enabled || window == null || w <= 0 || h <= 0) {
            request.apply()
            controller.finish()
            return@LaunchedEffect
        }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val copied = try {
            suspendCancellableCoroutine { cont ->
                PixelCopy.request(
                    window,
                    bitmap,
                    { result -> if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS) },
                    Handler(Looper.getMainLooper())
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            false
        }
        if (!copied) {
            bitmap.recycle()
            request.apply()
            controller.finish()
            return@LaunchedEffect
        }
        controller.onCaptured(bitmap.asImageBitmap())
        // 换肤放最后：此刻屏幕上还是旧主题，快照已经存好了
        request.apply()
    }

    // ---- 2) 盖住全屏，挖一个越来越大的圆洞 ----
    // 抓帧那几帧也要吞触摸，否则用户会在「旧快照盖着新页面」的时候点走
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(controller.token) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            }
    ) {
        val frame = controller.frame
        if (frame != null) {
            val progress = remember(controller.token) { Animatable(0f) }
            LaunchedEffect(controller.token, frame) {
                progress.snapTo(0f)
                progress.animateTo(1f, motion.themeReveal())
                controller.finish()
            }
            var hostOrigin by remember { mutableStateOf(Offset.Zero) }
            Canvas(
                Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { hostOrigin = it.positionInRoot() }
            ) {
                val o = request.originInRoot - hostOrigin
                // 圆要长到盖住最远的那个角才算完
                val maxR = maxOf(
                    hypot(o.x, o.y),
                    hypot(size.width - o.x, o.y),
                    hypot(o.x, size.height - o.y),
                    hypot(size.width - o.x, size.height - o.y)
                )
                val r = maxR * progress.value
                if (r >= maxR) return@Canvas
                val hole = Path().apply { addOval(Rect(center = o, radius = r)) }
                // Difference = 洞里不画快照 → 洞里露出的就是底下已经换好的新主题
                clipPath(hole, ClipOp.Difference) {
                    drawImage(
                        image = frame,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(frame.width, frame.height),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    )
                }
            }
        }
    }
}

/** 从 Compose 的 `view.context` 一路往外找 Activity（实际拿到的常是 ContextWrapper 包装过的） */
private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
