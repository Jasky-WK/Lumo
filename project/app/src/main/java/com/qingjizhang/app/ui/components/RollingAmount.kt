package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import com.qingjizhang.app.ui.theme.AppMotion
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money
import kotlin.math.roundToLong

/**
 * 金额变化时的滚动数字（总览与净资产条共用）。
 *
 * 动画只插值 0..1 的进度，金额始终按「分」用 Long 计算，避免旧版直接把金额转成 Float
 * 后在大金额上丢掉角分。进度曲线由 [AppMotion.roll] 提供，因此精简/标准/完整档自动
 * 对应短 tween / 数字滚动 + 末段回弹；关闭档直接显示最终值。
 *
 * 首次挂载以当前目标值为起点，不播放入场滚动：页面重组、返回页面或切换主题
 * （目标值不变）不会重复滚动；只有目标值确实变化时才从当前显示值过渡到新目标。
 */
@Composable
fun rememberRollingCents(target: Long, motion: AppMotion): Long {
    var displayed by remember { mutableLongStateOf(target) }
    LaunchedEffect(target, motion.level) {
        val start = displayed
        if (shouldRollCents(start, target, motion)) {
            animate(0f, 1f, animationSpec = motion.roll()) { fraction, _ ->
                displayed = interpolateCents(start, target, fraction)
            }
        }
        displayed = target
    }
    return if (motion.enabled) displayed else target
}

internal fun shouldRollCents(from: Long, target: Long, motion: AppMotion): Boolean =
    motion.enabled && from != target

internal fun interpolateCents(from: Long, target: Long, fraction: Float): Long {
    if (fraction <= 0f || from == target) return from
    if (fraction == 1f) return target
    val value = (from.toDouble() + (target.toDouble() - from.toDouble()) * fraction).roundToLong()
    return when {
        from >= 0L && target >= 0L -> value.coerceAtLeast(0L)
        from <= 0L && target <= 0L -> value.coerceAtMost(0L)
        else -> value
    }
}

/**
 * 读屏播报的金额文本始终取最终目标值，不读滚动中的中间数字。
 *
 * 格式与 [AmountText] 的视觉顺序一致：符号在货币符号前，如 `-¥123.45` / `+¥0.01`。
 */
internal fun amountSpeechText(cents: Long, forceSign: Boolean = false): String {
    val abs = Math.abs(cents)
    val sign = when {
        forceSign && cents > 0 -> "+"
        cents < 0 -> "-"
        else -> ""
    }
    return sign + Money.withSymbol(abs)
}

/**
 * 带滚动过渡的 [AmountText]。
 *
 * 视觉数字随 [rememberRollingCents] 变化，语义树只暴露最终目标金额；因此
 * TalkBack 在滚动过程中读到的仍是真实结果。需要点击语义的调用方请把点击挂在
 * 外层容器上，避免 `clearAndSetSemantics` 清掉点击动作。
 */
@Composable
fun RollingAmountText(
    cents: Long,
    motion: AppMotion,
    modifier: Modifier = Modifier,
    color: Color = Ink,
    fontSize: TextUnit = TypeScale.body,
    fontWeight: FontWeight = FontWeight.Bold,
    forceSign: Boolean = false
) {
    val displayed = rememberRollingCents(cents, motion)
    AmountText(
        cents = displayed,
        modifier = modifier.clearAndSetSemantics {
            contentDescription = amountSpeechText(cents, forceSign)
        },
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        forceSign = forceSign
    )
}
