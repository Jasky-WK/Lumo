package com.qingjizhang.app

import com.qingjizhang.app.ui.theme.MotionTrack
import com.qingjizhang.app.ui.theme.MotionTracks
import com.qingjizhang.app.ui.theme.asEasing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手工关键帧轨道（v3.0.1-beta3 · 厘米 02 §6.3）。
 *
 * 这是全站浮层动效的新底座，形状错了不会崩，只会「看着怪」—— 所以把档案里的
 * 三个特征点（起步回抽 / 中段过冲 3% / 尾部停住）直接钉成断言。
 */
class MotionTrackTest {

    private val open = MotionTracks.MenuOpen

    @Test
    fun `首尾必须落在 0 和 1`() {
        assertEquals(0f, open.sampleAt(0f), 0.0001f)
        assertEquals(1f, open.sampleAt(450f), 0.0001f)
        assertEquals(450f, open.durationMs, 0.001f)
    }

    @Test
    fun `起步先微微回抽（anticipation）`() {
        // 档案实测 16.67ms 是 -0.0049：不是直接冲，是先回一下
        val v = open.sampleAt(16.66667f)
        assertEquals(-0.0049f, v, 0.0005f)
        assertTrue("必须是负的，否则就不是回抽", v < 0f)
    }

    @Test
    fun `中后段过冲约 3 个百分点`() {
        val peak = open.sampleAt(250f)
        assertEquals(1.02941f, peak, 0.0005f)
        // 过冲必须真的超过 1，但别超过 5%（再多就像果冻）
        assertTrue("过冲应在 1~1.05，实际 $peak", peak in 1f..1.05f)
        // 200ms 已经到 1.0147，说明冲过头发生在中段而不是最后一刻
        assertTrue("200ms 应该已经过 1", open.sampleAt(200f) > 1f)
    }

    @Test
    fun `尾部收敛且速度为 0`() {
        // 端点切线为 0：最后 1ms 几乎不动
        val near = open.sampleAt(449f)
        assertTrue("尾部应收在 1 附近，实际 $near", kotlin.math.abs(near - 1f) < 0.002f)
        // 起步同理
        assertTrue("起步速度应为 0", kotlin.math.abs(open.sampleAt(1f)) < 0.001f)
    }

    @Test
    fun `33ms 到 200ms 是单调上升的`() {
        var last = open.sampleAt(33.33333f)
        var ms = 40f
        while (ms <= 200f) {
            val v = open.sampleAt(ms)
            assertTrue("$ms ms 掉头了：$v < $last", v >= last - 0.0005f)
            last = v
            ms += 10f
        }
    }

    @Test
    fun `超出范围按首尾取值`() {
        assertEquals(0f, open.sampleAt(-100f), 0.0001f)
        assertEquals(1f, open.sampleAt(9999f), 0.0001f)
    }

    @Test
    fun `Easing 适配后 0 到 1 的映射不变`() {
        val e = open.asEasing()
        assertEquals(0f, e.transform(0f), 0.0001f)
        assertEquals(1f, e.transform(1f), 0.0001f)
        // 中点应该已经走过大半（前段快），这也是它读起来「利落」的原因
        assertTrue("50% 进度应已过 0.85，实际 ${e.transform(0.5f)}", e.transform(0.5f) > 0.85f)
    }

    @Test
    fun `退场轨道 250ms 就落到 0`() {
        val close = MotionTracks.MenuClose
        assertEquals(1f, close.sampleAt(0f), 0.0001f)
        assertEquals(0f, close.sampleAt(250f), 0.0001f)
        assertEquals(0f, close.sampleAt(400f), 0.0001f)
        assertEquals(400f, close.durationMs, 0.001f)
    }

    @Test
    fun `首帧不是 0ms 的轨道直接拒绝`() {
        val bad = runCatching {
            MotionTrack(floatArrayOf(10f, 20f), floatArrayOf(0f, 1f))
        }
        assertTrue("首帧不是 0 应该抛 IllegalArgumentException", bad.isFailure)
    }

    @Test
    fun `时刻与值不等长直接拒绝`() {
        val bad = runCatching {
            MotionTrack(floatArrayOf(0f, 10f), floatArrayOf(0f, 0.5f, 1f))
        }
        assertTrue(bad.isFailure)
    }
}
