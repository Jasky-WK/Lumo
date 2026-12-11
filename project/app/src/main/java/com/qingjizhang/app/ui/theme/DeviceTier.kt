package com.qingjizhang.app.ui.theme

import android.app.ActivityManager
import android.content.Context

/**
 * 设备性能分级（v3.0.1-beta4 · 厘米 07 §7 的 `DevicePerformanceDetector`）。
 *
 * ## 为什么需要「事前」判一次
 * 我们原来的降档全是**事后**的：冷启动一律从「完整」档跑，卡了再连降两级。
 * 结果就是低端机用户的第一印象是「这 App 一开就卡两秒，然后才顺」。
 *
 * 厘米是开机就知道该给几档（设备分级 + 首帧标定），根本不给它卡的机会。
 *
 * ## 判据只挑「稳」的
 * - `isLowRamDevice`：系统自己判的，最可信，命中直接最低档；
 * - 总内存：**实际报出来的数比标称小** —— 4GB 机报 3.6~3.8GB、6GB 机报 5.5~5.9GB、
 *   8GB 机报 7.5GB 以上。所以阈值取 3200 / 6500，而不是 4000 / 6000；
 * - 核心数：≤4 核、≤6 核各降一档。
 *
 * 刻意**不读** GPU 型号 / 厂商白名单：那需要维护一张永远过期的表，
 * 而且判错的代价比判不准大得多（把旗舰机锁死在纯色上，用户会以为玻璃坏了）。
 */
enum class DeviceTier(val label: String) {
    Low("低端"),
    Mid("中端"),
    High("高端");

    /** 这台设备冷启动时的初始玻璃档 */
    fun startPerf(): GlassPerf = when (this) {
        Low -> GlassPerf.Fake
        Mid -> GlassPerf.LensOff
        High -> GlassPerf.Full
    }
}

object DeviceTierRules {

    /** 低于这个内存直接最低档 */
    const val RAM_LOW_MB = 3_200L

    /** 低于这个内存降一档（6GB 机实际报 5.5~5.9GB，8GB 机报 7.5GB+） */
    const val RAM_MID_MB = 6_500L

    const val CORES_LOW = 4
    const val CORES_MID = 6

    /** 首帧超过这个时长，再降一档（等于「设备看着行、实际跑不动」） */
    const val SLOW_FIRST_FRAME_MS = 1_200L

    /**
     * 纯函数分级，方便单测。
     *
     * @param lowRamDevice `ActivityManager.isLowRamDevice`
     * @param totalRamMb 总内存（MB）；传 0 表示读不到，按「未知」处理、不参与判定
     * @param cores CPU 核心数；传 0 表示读不到
     */
    fun of(lowRamDevice: Boolean, totalRamMb: Long, cores: Int): DeviceTier = when {
        lowRamDevice -> DeviceTier.Low
        totalRamMb in 1 until RAM_LOW_MB -> DeviceTier.Low
        cores in 1..CORES_LOW -> DeviceTier.Low
        totalRamMb in 1 until RAM_MID_MB -> DeviceTier.Mid
        cores in 1..CORES_MID -> DeviceTier.Mid
        else -> DeviceTier.High
    }

    /**
     * 首帧标定：**只降不升**。
     *
     * 首帧快也不再往上提 —— 设备分级已经给了这台机器的上限，再提就是拿用户体验赌运气。
     * 首帧慢说明「分级看着够，实际跑不动」，那就再降一档。
     */
    fun calibrate(tier: DeviceTier, firstFrameMs: Long): GlassPerf {
        val base = tier.startPerf()
        if (firstFrameMs < SLOW_FIRST_FRAME_MS) return base
        return when (base) {
            GlassPerf.Full -> GlassPerf.LensOff
            GlassPerf.LensOff -> GlassPerf.Fake
            GlassPerf.Fake -> GlassPerf.Fake
        }
    }

    /** 读真实设备信息。任何一步失败都按「高端」处理 —— 宁可多跑一点，也不要误锁低画质 */
    fun detect(context: Context): DeviceTier = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        of(
            lowRamDevice = am.isLowRamDevice,
            totalRamMb = mi.totalMem / (1024L * 1024L),
            cores = Runtime.getRuntime().availableProcessors()
        )
    }.getOrDefault(DeviceTier.High)
}
