package com.qingjizhang.app.ui.components

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.round

/**
 * 卡面翻转与惯性甩动（v3.0.1-beta6 · 厘米 04 §6.8）。
 *
 * 厘米的做法：点一下 +180° 并对齐到 180 的整数倍（保证永远停在正面或背面）；
 * 快速甩动时按甩速**多转一点**，但最多多转一圈、至少翻半圈（防止"卡住不动"）。
 *
 * ⚠️ 与档案的差异：档案里的 `accountCardSpinDestination(current, velocity, startAngle)`
 * 用「手势起点角度」算已转过的量（`delta = current - startAngle`），它那套是**手势直接带着卡转**。
 * 我们是「按压只倾斜、松手才决定翻不翻」，没有连续的角度累积，所以这里省掉 `startAngle`，
 * 直接以「当前角度 + 甩速」求落点。行为目标一致，公式是简化的。
 */

/** 甩速死区（px/s）：低于它一律按普通点击处理 */
internal const val SPIN_DEADZONE = 2_400f

/** 甩速 → 角度系数（度 / (px/s)），照档案 0.07 */
internal const val SPIN_GAIN = 0.07f

/** 归一到 [0, 360) */
internal fun normalizeCardAngle(deg: Float): Float = ((deg % 360f) + 360f) % 360f

/**
 * 当前是不是背面。
 *
 * 用 90~270 判，而不是 `angle > 90`：多转几圈之后角度可能是 540 / 720，
 * 直接比大小会把背面认成正面（翻过去看到的是镜像文字）。
 */
internal fun isCardBack(deg: Float): Boolean = normalizeCardAngle(deg) in 90f..270f

/** 点一下的落点：下一个 180° 的整数倍（对齐保证停在正面或背面） */
internal fun nextFlipTarget(current: Float): Float = (floor(current / 180f) + 1f) * 180f

/**
 * 甩动的落点。
 *
 * @param velocity 横向甩速（px/s），正负决定方向
 *
 * 规则：先按 [nextFlipTarget] 翻半圈，再按超出死区的速度加角度（最多 360°），
 * 最后对齐到 180 的整数倍。速度在死区内时与点击完全一致。
 */
internal fun flingFlipTarget(current: Float, velocity: Float): Float {
    val base = nextFlipTarget(current)
    val speed = abs(velocity)
    if (speed <= SPIN_DEADZONE) return base
    val extra = min((speed - SPIN_DEADZONE) * SPIN_GAIN, 360f)
    val dir = if (velocity < 0f) -1f else 1f
    // 对齐到 180 的整数倍：卡只能停在正面或背面
    return round((base + dir * extra) / 180f) * 180f
}
