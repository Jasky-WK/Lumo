package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Radius
import androidx.compose.foundation.shape.RoundedCornerShape
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 统一按压反馈（v2.30.0）。
 *
 * 以前全站只有玻璃控件有按压感，普通按键 / 列表行 / 设置行只有 Material 水波纹 ——
 * 水波纹是「点中了」的确认，不是「按下去」的手感。这里把三件事绑到一个接触状态上：
 *
 * 1. **缩放**（`scale = true` 时）：按下缩到 [AppMotion.pressScale]，抬手弹回
 * 2. **底色压暗**：叠一层 `tint` 6~8% 的黑（暗色主题下自动用白）
 * 3. **可选水波纹**：默认保留，缩放类控件建议关掉（`ripple = false`），两种反馈叠着脏
 *
 * 关键实现点：
 *
 * - 缩放走 `graphicsLayer {}` lambda 读动画值，**只触发重绘不触发重组**；
 * - 底色必须由本函数自己画（[background] 参数），不能在 `Surface(color = ...)` 外面叠 ——
 *   Surface 的背景在这一层之后绘制，会把叠加色整个盖住；
 * - 动画 spec 取自 [LocalAppMotion]，所以「关闭 / 精简」档位下这里自动退化成瞬时。
 *
 * 典型用法：
 *
 * ```
 * // 键盘按键（要缩放，不要波纹）
 * Box(Modifier.pressable(onClick = ::type, shape = key, background = bg, scale = true, ripple = false))
 *
 * // 列表行 / 设置行（要底色，不要缩放，缩了整行会「往里抽」）
 * Row(Modifier.pressable(onClick = ::open, shape = RectangleShape))
 * ```
 */
@Composable
fun Modifier.pressable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    shape: Shape = ContShapes.of(Radius.md),
    /** 不透明底色。传 [Color.Unspecified] 表示「背景是别人画的」，只叠按压色 */
    background: Color = Color.Unspecified,
    /** 按压时叠加的颜色，默认取当前主题的墨色（浅色主题=黑，深色主题=白） */
    tint: Color = Ink,
    /** 按压色的不透明度：6%~8% 足够看见，再深就发灰 */
    tintAmount: Float = 0.07f,
    /** 要不要缩放。列表行 / 设置行必须关掉 */
    scale: Boolean = true,
    scaleDown: Float = -1f,
    /** 水波纹。缩放类控件建议关掉 */
    ripple: Boolean = true,
    role: Role? = null,
    onLongClick: (() -> Unit)? = null
): Modifier {
    val motion = LocalAppMotion.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()

    val progress by animateFloatAsState(
        targetValue = if (pressed && enabled) 1f else 0f,
        animationSpec = motion.press(),
        label = "press"
    )

    val targetScale = when {
        !scale || !motion.enabled -> 1f
        scaleDown > 0f -> scaleDown
        else -> motion.pressScale
    }

    var m = this
    if (targetScale != 1f) {
        m = m.graphicsLayer {
            val s = 1f - (1f - targetScale) * progress
            scaleX = s
            scaleY = s
        }
    }
    if (background != Color.Unspecified) {
        m = m.clip(shape).background(background)
    }
    if (progress > 0.004f) {
        m = m.background(tint.copy(alpha = tintAmount * progress), shape)
    }

    val indication: Indication? = if (ripple) LocalIndication.current else null
    val gesture = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = source,
            indication = indication,
            enabled = enabled,
            role = role,
            onLongClick = onLongClick,
            onClick = onClick
        )
    } else {
        Modifier.clickable(
            interactionSource = source,
            indication = indication,
            enabled = enabled,
            role = role,
            onClick = onClick
        )
    }
    return m.then(gesture)
}

/**
 * 只有缩放、不接管点击的版本 —— 给「外层已经有一个 clickable」的控件用，
 * 比如玻璃按钮（它自己管手势和跟手高光），只想借这个缩放曲线。
 *
 * 拿不到按压状态时什么都不做，所以可以无条件挂上。
 */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    scaleDown: Float = -1f
): Modifier {
    val motion = LocalAppMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val progress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = motion.press(),
        label = "pressScale"
    )
    val target = when {
        !motion.enabled -> 1f
        scaleDown > 0f -> scaleDown
        else -> motion.pressScale
    }
    if (target == 1f) return this
    return this.graphicsLayer {
        val s = 1f - (1f - target) * progress
        scaleX = s
        scaleY = s
    }
}
