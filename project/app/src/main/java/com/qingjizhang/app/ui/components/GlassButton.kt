package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.GlassShapes
import com.qingjizhang.app.ui.theme.LocalAppColors
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.liquidGlass
import com.qingjizhang.app.ui.theme.rememberInteractiveGlass

/**
 * 液态玻璃按钮（v2.26.0）。
 *
 * 和 Material 的 FilledButton 差别不在形状，在**按下时的物理感**：
 *
 * - 按下去整块缩到 96.5%，松手弹回（弹簧，damping 0.6 —— 有明显回弹但不能晃）；
 * - 手指按住时玻璃表面亮一团跟手的光（`InteractiveGlassState`），亮斑落在指尖下面；
 * - 玻璃本身走 `liquidGlass`：按住时模糊退 40%、折射带加宽 25%（见 LiquidGlass 里的 press 分支），
 *   手感上是「这块玻璃被我按实了」。
 *
 * **两层用法**：
 * - [primary] = true：品牌色玻璃（`Thick` 档，几乎实心），用于「保存」「确定」这类主操作；
 * - [primary] = false：白玻璃（`Regular` 档），用于「取消」「稍后」。
 *
 * [backdrop] 只有**浮层里**才传得有意义（overlay 面板、抽屉）。页面主体里的按钮不传 ——
 * 背后就是卡片和背景色，采回来还是同色，硬做折射纯属浪费 GPU。
 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    primary: Boolean = true,
    backdrop: Backdrop? = null,
    /** 覆盖档位色散。大面积按钮默认关，彩虹边会显脏 */
    dispersion: Boolean = false,
    /** 覆盖主按钮底色（删除这类危险操作用 `Expense`）。null = 品牌色 */
    accentOverride: Color? = null
) {
    val c = LocalAppColors.current
    val level = if (primary) GlassLevel.Thick else GlassLevel.Regular

    // 浮层里不传 backdrop 也能自动拿到真折射源；页面主体里这个 local 恒为 null，是安全的
    val bd = backdrop ?: LocalOverlayBackdrop.current

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motion = LocalAppMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) motion.pressScaleFor(0.965f) else 1f,
        // v2.56.0：按压曲线统一走 [AppMotion.press]（厘米 scaleX 的 ζ=0.6 / K=250）。
        // 原来写死 1100 刚度 —— 几乎一帧到位，看起来是「突然变小」而不是被按下去。
        animationSpec = motion.press(),
        label = "glassButtonScale"
    )
    val touch = rememberInteractiveGlass()

    // 主按钮的品牌色：真折射路径下不需要那么实，仿制路径下要不透
    val accent = when {
        !primary -> null
        else -> (accentOverride ?: c.primary).copy(alpha = if (bd != null) 0.62f else 0.94f)
    }
    val contentColor = if (primary) c.onPrimary else c.ink

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.42f
            }
            // 跟手高光：只观察位置，不消费事件（点击仍归 clickable）
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touch.down(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        touch.move(ch.position)
                    }
                    touch.release()
                }
            }
            .liquidGlass(
                level = level,
                shape = GlassShapes.Pill,
                accent = accent,
                backdrop = bd,
                pointer = touch,
                pointerLight = if (primary) 0.26f else 0.20f,
                dispersion = dispersion
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .defaultMinSize(minHeight = 46.dp)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            androidx.compose.foundation.layout.Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            fontSize = TypeScale.body,
            fontWeight = FontWeight.SemiBold,
            color = contentColor
        )
    }
}
