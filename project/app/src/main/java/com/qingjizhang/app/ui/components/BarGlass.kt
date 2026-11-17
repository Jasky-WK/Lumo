package com.qingjizhang.app.ui.components

import android.os.Build
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.qingjizhang.app.ui.theme.GlassArea
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.GlassPerf
import com.qingjizhang.app.ui.theme.InteractiveGlassState
import com.qingjizhang.app.ui.theme.LocalAppColors
import com.qingjizhang.app.ui.theme.LocalGlassBar
import com.qingjizhang.app.ui.theme.LocalGlassEnabled
import com.qingjizhang.app.ui.theme.LocalGlassPerf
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

/**
 * v2.58.0 · **顶栏的真模糊**（不是胶囊，是整条背景带）。
 *
 * 为什么需要它：顶栏以前只有一层同色渐变雾（`drawBehind` 白雾），内容是**被刷白**而不是被模糊 ——
 * 字形轮廓还在，滚到标题旁边就和标题糊在一起。用户看到的「首页 / 账户 / 总览 和底下内容混在一起」
 * 就是这个。
 *
 * 和底栏的玻璃共用同一个采样源（[LocalBarGlassBackdrop]），但**不画折射、不铺色膜、不描边**：
 * 顶栏要的只是「把背后的东西弄糊」，多余的材质会把它读成一块大玻璃板。
 *
 * 三条退化路径（都返回原 Modifier，调用点的雾照样生效）：
 * 1. 没有采样源（其它页面）—— 那些页面首屏内容不会从顶栏下穿过，没有模糊的必要；
 * 2. API < 31 —— 没有 RenderEffect，Backdrop 会把「清晰复制」的背景画上去，比不糊更丑；
 * 3. 关掉液态玻璃 / 底栏玻璃被关 / 性能降档到 Fake。
 *
 * @param radius 模糊半径。13dp 是「看得出被糊掉、但还认得出色块」的档位：
 *   再小等于没糊，再大（底栏的 22dp）会糊成一片纯色，反而看不出后面有东西经过。
 */
@Composable
fun Modifier.topBarBlur(radius: Dp = 13.dp): Modifier {
    val src = LocalBarGlassBackdrop.current ?: return this
    if (Build.VERSION.SDK_INT < 31) return this
    val perf = LocalGlassPerf.current
    if (!LocalGlassEnabled.current || !LocalGlassBar.current || perf == GlassPerf.Fake) return this
    val dark = LocalAppColors.current.isDark
    return this.drawBackdrop(
        backdrop = src,
        shape = { RectangleShape },
        effects = {
            // 饱和度只抬 1.18：这是「背景」不是玻璃。抬到 1.45（玻璃档位）会把页面上的
            // 彩色分类图标糊成一片荧光色，比不糊还乱
            colorControls(
                brightness = if (dark) -0.04f else 0.02f,
                saturation = 1.18f
            )
            blur(radius.toPx())
        }
    )
}
