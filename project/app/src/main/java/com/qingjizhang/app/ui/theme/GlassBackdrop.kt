package com.qingjizhang.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.kyant.backdrop.Backdrop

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
