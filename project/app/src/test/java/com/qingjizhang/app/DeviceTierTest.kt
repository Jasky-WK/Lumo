package com.qingjizhang.app

import com.qingjizhang.app.ui.theme.DeviceTier
import com.qingjizhang.app.ui.theme.DeviceTierRules
import com.qingjizhang.app.ui.theme.GlassPerf
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 设备分级 + 首帧标定（v3.0.1-beta4 · 厘米 07 §6/§7）。
 *
 * 判错的代价不对称：
 * - 判成高端（实际低端）→ 还是老样子，先卡后降，能忍；
 * - 判成低端（实际旗舰）→ 玻璃永远纯色，用户会以为功能坏了。
 * 所以阈值宁可偏宽松，且**读不到信息一律按高端**。
 */
class DeviceTierTest {

    @Test
    fun `系统判定低内存设备直接最低档`() {
        assertEquals(
            DeviceTier.Low,
            DeviceTierRules.of(lowRamDevice = true, totalRamMb = 12_000, cores = 8)
        )
        assertEquals(GlassPerf.Fake, DeviceTier.Low.startPerf())
    }

    @Test
    fun `内存 3GB 出头算低端`() {
        assertEquals(DeviceTier.Low, DeviceTierRules.of(false, 3_100, 8))
        assertEquals(GlassPerf.Fake, DeviceTierRules.of(false, 3_100, 8).startPerf())
    }

    @Test
    fun `四核机器算低端（哪怕内存够）`() {
        assertEquals(DeviceTier.Low, DeviceTierRules.of(false, 8_000, 4))
    }

    @Test
    fun `6GB 或六核算中端`() {
        assertEquals(DeviceTier.Mid, DeviceTierRules.of(false, 5_800, 8))
        assertEquals(DeviceTier.Mid, DeviceTierRules.of(false, 8_000, 6))
        assertEquals(GlassPerf.LensOff, DeviceTier.Mid.startPerf())
    }

    @Test
    fun `大内存八核算高端`() {
        assertEquals(DeviceTier.High, DeviceTierRules.of(false, 7_800, 8))
        assertEquals(GlassPerf.Full, DeviceTier.High.startPerf())
    }

    @Test
    fun `读不到信息时按高端处理`() {
        // totalRamMb=0 / cores=0 表示读取失败，不能因此把用户锁在纯色
        assertEquals(DeviceTier.High, DeviceTierRules.of(false, 0, 0))
        assertEquals(DeviceTier.High, DeviceTierRules.of(false, 0, 8))
        assertEquals(DeviceTier.High, DeviceTierRules.of(false, 8_000, 0))
    }

    @Test
    fun `首帧快就按设备分级的结论走`() {
        assertEquals(GlassPerf.Full, DeviceTierRules.calibrate(DeviceTier.High, 300))
        assertEquals(GlassPerf.LensOff, DeviceTierRules.calibrate(DeviceTier.Mid, 300))
        assertEquals(GlassPerf.Fake, DeviceTierRules.calibrate(DeviceTier.Low, 300))
    }

    @Test
    fun `首帧慢再降一档`() {
        assertEquals(GlassPerf.LensOff, DeviceTierRules.calibrate(DeviceTier.High, 2_000))
        assertEquals(GlassPerf.Fake, DeviceTierRules.calibrate(DeviceTier.Mid, 2_000))
        // 已经最低了，不能再降
        assertEquals(GlassPerf.Fake, DeviceTierRules.calibrate(DeviceTier.Low, 2_000))
    }

    @Test
    fun `阈值边界`() {
        // 1199ms 还不降，1200ms 开始降
        assertEquals(GlassPerf.Full, DeviceTierRules.calibrate(DeviceTier.High, 1_199))
        assertEquals(GlassPerf.LensOff, DeviceTierRules.calibrate(DeviceTier.High, 1_200))
    }

    @Test
    fun `标定只降不升`() {
        // 首帧再快，也不会越过设备分级给的上限
        for (ms in longArrayOf(0, 100, 399, 1_199)) {
            assertEquals(
                DeviceTier.Low.startPerf(),
                DeviceTierRules.calibrate(DeviceTier.Low, ms)
            )
            assertEquals(
                DeviceTier.Mid.startPerf(),
                DeviceTierRules.calibrate(DeviceTier.Mid, ms)
            )
        }
    }
}
