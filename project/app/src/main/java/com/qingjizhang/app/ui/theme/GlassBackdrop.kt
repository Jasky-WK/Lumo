package com.qingjizhang.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * 全局真折射采样源（v2.22.0）。
 *
 * 以前每个玻璃控件都得由调用方显式传 `backdrop = ...`，所以只有底栏和 FAB 三处能用真折射，
 * 页面内部的开关、分段、卡片一律走仿制路径。v2.22.0 把 [AppRoot] 里那个挂在 NavHost 上的
 * backdrop 通过 CompositionLocal 下发，页面内任意控件直接 `Modifier.liquidGlass()` 就能采到
 * 真实背景，不用改任何调用点。
 *
 * **弹窗仍然是独立 Window**（`androidx.compose.ui.window.Dialog`），它不在这个 Composition 树
 * 的采样范围内，所以弹窗内部的玻璃只能拿到 null —— 那条路靠 [GlassBackdrop] 之外的
 * `Window.setBackgroundBlurRadius` 补背景模糊。
 */
val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * v2.60.0 · **页面级折射层：玻璃关掉时返回 null**。
 *
 * 首页 / 账户 / 总览都要把滚动内容录成一层（`layerBackdrop`），顶栏那几块玻璃才有东西可采。
 * 代价是一张**全屏离屏图层**：内容先画进图层，再把图层贴回屏幕。
 *
 * 这段代价以前是**无条件**付的 —— 用户把「液态玻璃」关了、或者性能自动降级到
 * [GlassPerf.Fake] 之后，玻璃已经退化成实心色块、一次采样都不做，那层图层却还在一帧一帧地
 * 录、一帧一帧地贴。弱机型上正好是最不该多花这笔钱的时候。
 *
 * 判断收在一处：玻璃总开关 + 底栏玻璃开关 + 性能降档，任一不满足就返回 null，
 * 调用方用 [pageBackdropLayer] 挂图层（null 时原样返回）。
 *
 * ⚠️ `rememberLayerBackdrop` 必须**无条件调用**（Composable 规则）；
 * 这里只决定要不要贴到内容层上 —— 不贴就不会录，那笔开销就省下了。
 */
@Composable
fun rememberPageGlassBackdrop(bg: Color): LayerBackdrop? {
    val backdrop = rememberLayerBackdrop {
        // 先铺一层不透明底色：图层边缘如果没有像素，模糊采样会把「透明」混进去，
        // 玻璃边上会出现一圈发灰的脏边
        drawRect(bg)
        drawContent()
    }
    val on = LocalGlassEnabled.current &&
        LocalGlassBar.current &&
        LocalGlassPerf.current != GlassPerf.Fake
    return if (on) backdrop else null
}

/** 挂页面折射层；[backdrop] 为 null（玻璃已关）时什么都不做 —— 也就不会录制。 */
fun Modifier.pageBackdropLayer(backdrop: LayerBackdrop?): Modifier =
    if (backdrop != null) this.layerBackdrop(backdrop) else this

