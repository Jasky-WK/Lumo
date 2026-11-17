package com.qingjizhang.app.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.qingjizhang.app.ui.theme.GlassArea
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.InteractiveGlassState
import com.qingjizhang.app.ui.theme.LocalAppColors
import com.qingjizhang.app.ui.theme.liquidGlass

/**
 * v2.55.0 · **页面内的真折射源**。
 *
 * 底栏之所以有真玻璃，是因为它画在 NavHost 那块 `layerBackdrop` **外面**，能采到整页内容。
 * 页面里的顶栏 / 页签条画在那块图层**内部**，一旦拿它采样就是「图层里的东西采样包含自己的图层」，
 * RenderThread 在 native 层递归崩（v2.22.0 的教训）。
 *
 * 所以页面自己再录一层：**只录滚动内容**（不含顶栏、页签条），画在它上面的控件就能安全采样。
 * 结构必须是并列的两个兄弟：
 * ```
 * Box {
 *     Column(Modifier.layerBackdrop(pageBackdrop).verticalScroll(...)) { 内容 }   // ① 录
 *     CompositionLocalProvider(LocalBarGlassBackdrop provides pageBackdrop) {     // ② 采
 *         Column { TopBar(...); SegTabs(...) }
 *     }
 * }
 * ```
 * ⚠️ 千万**不要**把这个 local provide 到内容层所在的子树里 —— 那就是自己采自己。
 *
 * 默认 null = 没有折射源，[barGlass] 自动落回仿制路径（其它页面不用改）。
 */
val LocalBarGlassBackdrop = compositionLocalOf<LayerBackdrop?> { null }

/**
 * v2.54.0 · **顶栏那一族的玻璃**：页签条、区间胶囊、右上角图标胶囊共用。
 *
 * 和底栏是同一套材质（[GlassLevel.Regular] + [GlassArea.Bar]）。
 *
 * **两条路径**（v2.55.0）：
 * 1. 页面上游提供了 [LocalBarGlassBackdrop]（首页 / 账户 / 总览已经改成「内容层 + chrome 层」
 *    的叠加布局）→ 走**真折射**，和底栏一模一样的 blur + lens；
 * 2. 没有折射源（其它页面 / 弹窗）→ 走仿制路径。仿制路径的兜底色是 90% 白，那是给
 *    「背后有清晰内容」准备的，顶栏背后常常只有页面渐变，90% 白会把胶囊读成一块**实心白片**，
 *    所以这里显式压到 ~55%，让它和底栏那块真玻璃在观感上接得住。
 *
 * @param alpha 仿制路径下浅色模式的底色浓度。越大的控件可以越淡（面积大，透一点更像玻璃）。
 */
@Composable
fun Modifier.barGlass(
    shape: Shape = CircleShape,
    pointer: InteractiveGlassState? = null,
    pointerLight: Float = 0.28f,
    alpha: Float = 0.55f,
    /** 折射带宽度：必须 ≤ 控件最小圆角半径，圆角小的控件要显式给小数 */
    refractionHeight: Dp? = null
): Modifier {
    val c = LocalAppColors.current
    val sourced = LocalBarGlassBackdrop.current
    return liquidGlass(
        level = GlassLevel.Regular,
        shape = shape,
        // 胶囊 outline 离散化会砸出一圈灰边（底栏同款教训），阴影一律不画
        showShadow = false,
        pointer = pointer,
        pointerLight = pointerLight,
        area = GlassArea.Bar,
        refractionHeightOverride = refractionHeight,
        // null 时 liquidGlass 自己会退回仿制路径
        backdrop = sourced,
        fallbackTint = if (c.isDark) {
            Color(0xFF161C24).copy(alpha = 0.62f)
        } else {
            Color.White.copy(alpha = alpha)
        }
    )
}
