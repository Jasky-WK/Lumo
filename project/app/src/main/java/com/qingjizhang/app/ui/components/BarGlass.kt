package com.qingjizhang.app.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import com.qingjizhang.app.ui.theme.GlassArea
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.InteractiveGlassState
import com.qingjizhang.app.ui.theme.LocalAppColors
import com.qingjizhang.app.ui.theme.liquidGlass

/**
 * v2.54.0 · **顶栏那一族的玻璃**：页签条、区间胶囊、右上角图标胶囊共用。
 *
 * 和底栏是同一套材质（[GlassLevel.Regular] + [GlassArea.Bar]），差别只有一处：
 *
 * 底栏能拿到真折射源（它画在 NavHost 内容层**外面**），顶栏控件画在页面里 ——
 * 采样自己所在的那块图层会让 RenderThread 递归崩掉（v2.22.0 的教训），所以只能走仿制路径。
 * 仿制路径的兜底色是 90% 白，那是给「背后有清晰内容」的场景准备的；顶栏背后只有页面渐变，
 * 90% 白会把胶囊读成一块**实心白片**，和底栏放一起像两种材料。
 *
 * 所以这里显式把兜底色压到 ~55%（深色下是一层淡黑），
 * 让它和底栏那块真玻璃在观感上接得住 —— 这也是「高度不同但属于同一族」的前提。
 *
 * @param alpha 浅色模式下的底色浓度。越大的控件可以越淡（面积大，透一点更像玻璃）。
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
    return liquidGlass(
        level = GlassLevel.Regular,
        shape = shape,
        // 胶囊 outline 离散化会砸出一圈灰边（底栏同款教训），阴影一律不画
        showShadow = false,
        pointer = pointer,
        pointerLight = pointerLight,
        area = GlassArea.Bar,
        refractionHeightOverride = refractionHeight,
        fallbackTint = if (c.isDark) {
            Color(0xFF161C24).copy(alpha = 0.62f)
        } else {
            Color.White.copy(alpha = alpha)
        }
    )
}
