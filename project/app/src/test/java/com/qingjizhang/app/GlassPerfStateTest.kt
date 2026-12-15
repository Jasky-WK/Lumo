package com.qingjizhang.app

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.ui.theme.DeviceTier
import com.qingjizhang.app.ui.theme.GlassPerf
import com.qingjizhang.app.ui.theme.GlassPerfState
import com.qingjizhang.app.ui.theme.GlassQuality
import com.qingjizhang.app.ui.theme.PerfOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLog

/**
 * 玻璃性能档位的状态机（v2.25.0）。
 *
 * 这组用例守住的是**用户实际踩到的那个 bug**：v2.24 之前「任意一个窗口掉帧即永久降级、
 * 且写盘不回头」，结果旗舰机滑两下就被降到「仅模糊」，次旗舰直接「纯色」，
 * 重启也回不来。下面每一条都对应一个当时会失败的场景。
 */
@RunWith(RobolectricTestRunner::class)
class GlassPerfStateTest {

    private fun prefs(name: String): SharedPreferences =
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences(name, Context.MODE_PRIVATE)

    private fun fresh(
        name: String = "glass_perf_" + System.nanoTime(),
        tier: DeviceTier = DeviceTier.High
    ): GlassPerfState = GlassPerfState(prefs(name), tier)

    private fun GlassPerfState.feed(outcome: PerfOutcome, times: Int) {
        repeat(times) { onOutcome(outcome) }
    }

    @Test
    fun 默认是自动加完整档() {
        val s = fresh()
        assertEquals(GlassQuality.Auto, s.quality)
        assertEquals(GlassPerf.Full, s.level)
        assertTrue(s.isAuto)
        assertTrue(s.observing)
    }

    @Test
    fun 两个严重窗口不降档() {
        val s = fresh()
        s.feed(PerfOutcome.STRONG, 2)
        assertEquals(GlassPerf.Full, s.level)
    }

    @Test
    fun 三个连续严重窗口才降一档() {
        val s = fresh()
        s.feed(PerfOutcome.STRONG, 3)
        assertEquals(GlassPerf.LensOff, s.level)
    }

    @Test
    fun 中间插一个流畅窗口就打断连续计数() {
        val s = fresh()
        s.feed(PerfOutcome.STRONG, 2)
        s.feed(PerfOutcome.NORMAL, 1)
        s.feed(PerfOutcome.STRONG, 2)
        assertEquals("连击被打断，不该降档", GlassPerf.Full, s.level)
    }

    @Test
    fun 偶发长帧同样打断连续计数() {
        val s = fresh()
        s.feed(PerfOutcome.STRONG, 2)
        s.feed(PerfOutcome.NEUTRAL, 1)
        s.feed(PerfOutcome.STRONG, 2)
        assertEquals(GlassPerf.Full, s.level)
    }

    @Test
    fun 样本不足不打断也不降档() {
        val s = fresh()
        s.feed(PerfOutcome.STRONG, 2)
        s.feed(PerfOutcome.INSUFFICIENT, 5)
        assertEquals(GlassPerf.Full, s.level)
        // INSUFFICIENT 不清零，所以再来一个 STRONG 就满 3 次
        s.feed(PerfOutcome.STRONG, 1)
        assertEquals(GlassPerf.LensOff, s.level)
    }

    @Test
    fun 四个连续中度窗口也降档() {
        val s = fresh()
        s.feed(PerfOutcome.MODERATE, 3)
        assertEquals(GlassPerf.Full, s.level)
        s.feed(PerfOutcome.MODERATE, 1)
        assertEquals(GlassPerf.LensOff, s.level)
    }

    @Test
    fun 降到纯色后不再采样() {
        val s = fresh()
        s.feed(PerfOutcome.STRONG, 6)
        assertEquals(GlassPerf.Fake, s.level)
        assertFalse(s.observing)
    }

    @Test
    fun 自动降档不写盘重启回到完整() {
        val name = "glass_perf_" + System.nanoTime()
        val s1 = GlassPerfState(prefs(name))
        s1.feed(PerfOutcome.STRONG, 3)
        assertEquals(GlassPerf.LensOff, s1.level)

        // 模拟重启：同一份 prefs 新实例
        val s2 = GlassPerfState(prefs(name))
        assertEquals("自动结论只在内存，重启必须回到完整档", GlassPerf.Full, s2.level)
        assertEquals(GlassQuality.Auto, s2.quality)
    }

    @Test
    fun 手动档位会落盘且重启后仍生效() {
        val name = "glass_perf_" + System.nanoTime()
        GlassPerfState(prefs(name)).choose(GlassQuality.LensOff)
        val s2 = GlassPerfState(prefs(name))
        assertEquals(GlassQuality.LensOff, s2.quality)
        assertEquals(GlassPerf.LensOff, s2.level)
        assertFalse("手动锁档后不该再采样", s2.observing)
    }

    @Test
    fun 手动完整档不会被自动判定改掉() {
        val s = fresh()
        s.choose(GlassQuality.Full)
        s.feed(PerfOutcome.STRONG, 10)
        assertEquals(GlassPerf.Full, s.level)
    }

    @Test
    fun 手动纯色档不被自动判定抬回来() {
        val s = fresh()
        s.choose(GlassQuality.Fake)
        s.feed(PerfOutcome.NORMAL, 20)
        assertEquals(GlassPerf.Fake, s.level)
    }

    @Test
    fun 连续八个流畅窗口回升一级且同档只回升一次() {
        val s = fresh()
        s.feed(PerfOutcome.STRONG, 3)
        assertEquals(GlassPerf.LensOff, s.level)

        s.feed(PerfOutcome.NORMAL, 8)
        assertEquals(GlassPerf.Full, s.level)

        // 再掉下去又升回来，同一次运行内不允许第二次回升（防临界横跳）
        s.feed(PerfOutcome.STRONG, 3)
        assertEquals(GlassPerf.LensOff, s.level)
        s.feed(PerfOutcome.NORMAL, 8)
        assertEquals(GlassPerf.LensOff, s.level)
    }

    @Test
    fun 重新检测清掉自动结论() {
        val s = fresh()
        s.feed(PerfOutcome.STRONG, 3)
        assertEquals(GlassPerf.LensOff, s.level)
        s.redetect()
        assertEquals(GlassPerf.Full, s.level)
        assertEquals(GlassQuality.Auto, s.quality)
    }

    @Test
    fun 切回自动会把自动结论重置为完整() {
        val s = fresh()
        s.feed(PerfOutcome.STRONG, 3)
        s.choose(GlassQuality.Fake)
        assertEquals(GlassPerf.Fake, s.level)
        s.choose(GlassQuality.Auto)
        assertEquals(GlassPerf.Full, s.level)
        assertTrue(s.observing)
    }

    @Test
    fun 中端机自动起步仅模糊且首帧慢降到纯色() {
        val s = fresh(tier = DeviceTier.Mid)
        assertEquals(GlassQuality.Auto, s.quality)
        assertEquals(GlassPerf.LensOff, s.level)
        assertTrue("中端机仍可采样回升/降档", s.observing)

        s.calibrate(2_000)
        assertEquals(GlassPerf.Fake, s.level)
        assertFalse("降到纯色后停止采样", s.observing)
        // 标定一次运行只跑一次：后续首帧再快也不能把它抬回去
        s.calibrate(100)
        assertEquals(GlassPerf.Fake, s.level)
    }

    @Test
    fun 低端机开机纯色且切自动或重新检测仍为纯色() {
        val s = fresh(tier = DeviceTier.Low)
        assertEquals(GlassPerf.Fake, s.level)
        assertFalse(s.observing)

        s.feed(PerfOutcome.NORMAL, 20)
        assertEquals(GlassPerf.Fake, s.level)

        s.choose(GlassQuality.Full)
        assertEquals(GlassPerf.Full, s.level)
        s.choose(GlassQuality.Auto)
        assertEquals(GlassPerf.Fake, s.level)
        assertFalse(s.observing)

        s.choose(GlassQuality.LensOff)
        s.redetect()
        assertEquals(GlassQuality.Auto, s.quality)
        assertEquals(GlassPerf.Fake, s.level)
    }

    @Test
    fun 首帧标定只降不升且不重复执行() {
        val s = fresh(tier = DeviceTier.High)
        assertEquals(GlassPerf.Full, s.level)
        s.calibrate(300)
        assertEquals(GlassPerf.Full, s.level)
        s.calibrate(2_000)
        assertEquals("已标定过一次，不再重复降档", GlassPerf.Full, s.level)

        val slow = fresh(tier = DeviceTier.High)
        slow.calibrate(2_000)
        assertEquals(GlassPerf.LensOff, slow.level)
        slow.calibrate(100)
        assertEquals("首帧快也不能往回提档", GlassPerf.LensOff, slow.level)
    }

    @Test
    fun 手动档位在首帧标定后也不被改写() {
        val s = fresh(tier = DeviceTier.High)
        s.choose(GlassQuality.LensOff)
        s.calibrate(2_000)
        assertEquals(GlassPerf.LensOff, s.level)
        s.feed(PerfOutcome.STRONG, 10)
        assertEquals(GlassPerf.LensOff, s.level)
        s.feed(PerfOutcome.NORMAL, 20)
        assertEquals(GlassPerf.LensOff, s.level)
    }

    @Test
    fun 自动档位升降在日志里可追溯() {
        ShadowLog.clear()
        val s = fresh(tier = DeviceTier.High)
        s.feed(PerfOutcome.STRONG, 3)
        s.feed(PerfOutcome.NORMAL, 8)
        val logs = ShadowLog.getLogs()
            .filter { it.tag == "GlassPerf" }
            .map { it.msg }
        assertTrue(
            "缺少自动降档日志：$logs",
            logs.any { it.contains("auto downgrade") && it.contains("Full -> LensOff") }
        )
        assertTrue(
            "缺少自动回升日志：$logs",
            logs.any { it.contains("auto upgrade") && it.contains("LensOff -> Full") }
        )
    }
}
