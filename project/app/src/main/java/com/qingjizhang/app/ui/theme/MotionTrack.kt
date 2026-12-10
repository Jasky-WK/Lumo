package com.qingjizhang.app.ui.theme

import androidx.compose.animation.core.Easing

/**
 * v3.0.1-beta3 · 手工关键帧轨道（厘米 `InterruptibleMenuMotion` 的采样部分）。
 *
 * ## 为什么需要它
 * 到这一版为止，我们全站的动效只有两种形状：`spring` 和 `tween`。
 * 弹簧能做的只有「按阻尼比过冲一点点」，做不出「先回抽一下、再冲过 3%、然后稳住」这种
 * 有剧本的曲线 —— 而厘米的菜单/浮层就是照 27 个关键帧演的。
 *
 * 这一层只做**采样**：给定一组 `(时刻, 值)`，按三次 Hermite 插值出任意时刻的值。
 * 曲线数据是手写的（所以叫手工轨道），不是物理模拟出来的。
 *
 * ## 插值口径（照 02 §6.3）
 * Catmull-Rom 式三次 Hermite，切线用**中心差分**：`(v[i+1]-v[i-1]) / (t[i+1]-t[i-1])`；
 * **首尾切线固定为 0** —— 起步不冲、收尾不急，这也是它比弹簧"稳"的原因。
 *
 * ## 打断
 * 这一层不管打断。Compose 的 `Animatable.animateTo` 本身就是从**当前值**重定向的，
 * 所以连点不会跳；缺的只是速度继承（只有 `spring` 会带速度）。
 * 想要"带速度的打断"，得自己写 `VectorizedAnimationSpec`，这一版没做 ——
 * 见 08 台账 §2 的备注。
 *
 * @param timesMs 关键帧时刻（毫秒，严格递增，首帧必须是 0）
 * @param values 对应的值。允许过冲（>1）和回抽（<0）
 */
class MotionTrack(
    private val timesMs: FloatArray,
    private val values: FloatArray
) {

    init {
        require(timesMs.size == values.size) { "时刻与值必须等长" }
        require(timesMs.size >= 2) { "至少要两个关键帧" }
        require(timesMs.first() == 0f) { "首帧必须是 0ms" }
    }

    /** 轨道总时长（ms） */
    val durationMs: Float get() = timesMs.last()

    /** 任意时刻的值；超出范围按首尾取值 */
    fun sampleAt(ms: Float): Float {
        if (ms <= timesMs.first()) return values.first()
        if (ms >= timesMs.last()) return values.last()

        // 找到 ms 落在哪一段（关键帧最多几十个，线性找足够）
        var i = 0
        while (i < timesMs.size - 2 && ms >= timesMs[i + 1]) i++

        val t0 = timesMs[i]
        val dt = timesMs[i + 1] - t0
        if (dt <= 0f) return values[i]
        val t = (ms - t0) / dt
        val t2 = t * t
        val t3 = t2 * t

        val v0 = values[i]
        val v1 = values[i + 1]
        val m0 = slopeAt(i)
        val m1 = slopeAt(i + 1)

        // h00 / h10 / h01 / h11
        return (2f * t3 - 3f * t2 + 1f) * v0 +
            (t3 - 2f * t2 + t) * dt * m0 +
            (-2f * t3 + 3f * t2) * v1 +
            (t3 - t2) * dt * m1
    }

    /** 第 [i] 个关键帧的切线；首尾为 0（端点速度 0） */
    private fun slopeAt(i: Int): Float {
        if (i <= 0 || i >= timesMs.size - 1) return 0f
        val dt = timesMs[i + 1] - timesMs[i - 1]
        if (dt <= 0f) return 0f
        return (values[i + 1] - values[i - 1]) / dt
    }

    /** 归一化采样：`f` 是 0~1 的进度 */
    fun sampleFraction(f: Float): Float =
        sampleAt(f.coerceIn(0f, 1f) * durationMs)
}

/**
 * 把轨道包成 Compose 的 [Easing]，这样 `tween(durationMillis, easing)` 就能用它 ——
 * 不用自己写 `VectorizedAnimationSpec`，也就不会跟 Compose 的打断/生命周期打架。
 */
fun MotionTrack.asEasing(): Easing = Easing { f -> sampleFraction(f) }

/**
 * 两条轨道的数据。
 *
 * ⚠️ **不是完整的 27 点**：档案 02 §6.3 只导出了锚点（首帧、16.67ms、33.33ms、
 * 200ms 过冲峰、250ms 峰后、末帧），完整 27 点没有导出（反编译里是 `...`）。
 * 这里按已知锚点重建，插值由 [MotionTrack] 负责 —— 形状对得上，
 * 但**不是逐帧一致**。以后拿到完整数据直接换数组即可，调用方不用动。
 */
object MotionTracks {

    /**
     * 浮层入场（450ms）。
     *
     * 三个特征点全部来自档案实测：
     * - 16.67ms 是 **-0.005**：起步先微微回抽（anticipation），不是直接冲；
     * - 200ms 到 **1.0147**、250ms 到 **1.0294**：过冲峰值约 3%，落在中后段；
     * - 450ms 收在 **1.0**：尾部切线为 0，稳稳停住。
     */
    val MenuOpen = MotionTrack(
        timesMs = floatArrayOf(0f, 16.66667f, 33.33333f, 200f, 250f, 450f),
        values = floatArrayOf(0f, -0.0049f, 0.11275f, 1.01471f, 1.02941f, 1f)
    )

    /**
     * 浮层退场（400ms）：250ms 就落到 0，后面 150ms 是「停住不动的余量」，
     * 让调用方有时间撤掉遮罩。283ms 那个负值（高度回弹）在值域 0~1 里会被夹住，这里不带。
     */
    val MenuClose = MotionTrack(
        timesMs = floatArrayOf(0f, 16.66667f, 250f, 400f),
        values = floatArrayOf(1f, 0.97059f, 0f, 0f)
    )
}
