package com.qingjizhang.app.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import kotlin.math.sqrt

/**
 * v3.0.1 · 全站回弹的**唯一参数源**（09 台账 §2「自研弹簧 Spring1D」）。
 *
 * ## 为什么要有这个
 * 存根全站只有一条手写弹簧（`ui/widgets/spring.dart`，`_kDefaultSpring`），
 * 所有回弹共用一组 mass / stiffness / damping；我们之前是**每个调用点各自挑参数** ——
 * 卡堆一个、日牌堆一个、左滑一个、按压缩放又一个，改手感要翻六个文件，
 * 而且没人说得清「这两个为什么不一样」。
 *
 * 这里把「弹簧」收成一组具名档位 + 一个反解函数，[AppMotion] 只负责按动效档位挑一个。
 * 数值与原实现**完全一致**（这不是调手感的一版），只是把散落的字面量收进一处。
 *
 * ## 读法
 * - `stiffness` 决定快慢（越大越快，ω = √k）；
 * - `damping` 决定回弹（1 = 临界阻尼不回弹，< 1 会过冲，> 1 发肉）。
 *
 * 存根那条反推出来是「0.25s 收完、几乎无过冲」= 临界阻尼 + 刚度约 360，
 * 见 [stiffnessFor]；卡堆收起态用的是略软一档的 [DECK]。
 */
internal object Spring1D {

    /**
     * 卡堆 / 日牌堆的「回弹档」：ζ 0.85、K 420 —— 允许轻微过冲。
     * 牌是「被拨正」而不是「被钉住」，回弹一点点才像有重量的纸。
     */
    const val DECK_STIFFNESS = 420f
    const val DECK_DAMPING = 0.85f

    /** 完整动效档的卡堆：更软一点，过冲更明显 */
    const val DECK_SOFT_STIFFNESS = 380f
    const val DECK_SOFT_DAMPING = 0.72f

    /** 按压缩放：按下去要快、弹回来慢一点 */
    const val PRESS_STIFFNESS = 250f
    const val PRESS_DAMPING = 0.6f

    /** 左滑落位：快而稳，接近临界阻尼，松手约 200ms 定住、不回弹 */
    const val SETTLE_STIFFNESS = 900f
    const val SETTLE_DAMPING = 0.92f

    /** 生成一条弹簧。**所有调用点都走这里**，别再直接写 `spring(...)` 字面量 */
    fun <T> spec(stiffness: Float, damping: Float): SpringSpec<T> =
        spring(dampingRatio = damping, stiffness = stiffness)

    /**
     * 从静止到「振幅衰减到 2%」需要多少毫秒。
     *
     * 阻尼振动的包络是 `exp(-ζωt)`，取 2%（肉眼看不出在动了）：
     * `t = -ln(0.02) / (ζω) = 3.912 / (ζ·√k)`。
     *
     * 临界阻尼下这和 [stiffnessFor] 是同一个式子的两端（它用 99% 沉降、常数 4.744）。
     * 拿它写测试，就能把「我要它 250ms 收完」这句话钉住，而不是靠肉眼看。
     */
    fun settleMillis(stiffness: Float, damping: Float): Int {
        val k = stiffness.coerceAtLeast(1f)
        val z = damping.coerceAtLeast(0.05f)
        val seconds = 3.912f / (z * sqrt(k))
        return (seconds * 1000f).toInt()
    }

    /** 过冲峰值（相对目标值的超出比例）。ζ ≥ 1 时为 0 */
    fun overshoot(damping: Float): Float {
        if (damping >= 1f) return 0f
        val z = damping.coerceAtLeast(0.05f)
        return kotlin.math.exp(-Math.PI.toFloat() * z / sqrt(1f - z * z))
    }
}

/** 给测试与日志用的可读描述 */
internal fun SpringSpec<*>.describe(): String = "ζ=${dampingRatio} K=$stiffness"
