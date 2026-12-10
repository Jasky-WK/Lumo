package com.qingjizhang.app

import com.qingjizhang.app.ui.components.cardProjectionFit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡面投影自适应（v3.0.1-beta2 · 厘米 04 §6.4）。
 *
 * 这个函数的作用只有一个：倾斜时把卡整体缩回来，让四角不转出容器。
 * 它算错的表现是「卡面缺角」或「卡越倾越小」，只有装机才看得见 —— 所以钉在这里。
 *
 * 公式来自档案 `accountCardProjectionFit`：把四角投影一遍，取最大外扩倍数，返回 1/maxRatio。
 */
class CardProjectionFitTest {

    @Test
    fun `平放时完全不缩放`() {
        assertEquals(1f, cardProjectionFit(0f, 0f), 0.0001f)
    }

    @Test
    fun `倾斜 14 度会缩一点但不会缩太多`() {
        val pitch = cardProjectionFit(14f, 0f)
        val yaw = cardProjectionFit(0f, 14f)
        assertTrue("pitch 14° 应落在 0.90~1.0，实际 $pitch", pitch in 0.90f..1.0f)
        assertTrue("yaw 14° 应落在 0.85~1.0，实际 $yaw", yaw in 0.85f..1.0f)
        // 必须真的缩：不缩就等于没修
        assertTrue("pitch 14° 必须小于 1", pitch < 1f)
        assertTrue("yaw 14° 必须小于 1", yaw < 1f)
    }

    @Test
    fun `两个方向同时倾斜时缩得更多`() {
        val one = cardProjectionFit(14f, 0f)
        val both = cardProjectionFit(14f, 14f)
        assertTrue("双向倾斜要比单向缩得多：$both vs $one", both <= one)
    }

    @Test
    fun `正负角度对称`() {
        assertEquals(cardProjectionFit(14f, 10f), cardProjectionFit(-14f, 10f), 0.0001f)
        assertEquals(cardProjectionFit(10f, 14f), cardProjectionFit(10f, -14f), 0.0001f)
    }

    @Test
    fun `角度越大缩得越狠（单调不增）`() {
        var last = cardProjectionFit(0f, 0f)
        for (deg in 1..14) {
            val fit = cardProjectionFit(deg.toFloat(), deg.toFloat())
            assertTrue("$deg° 的 fit 不该比上一档大：$fit > $last", fit <= last + 0.0001f)
            last = fit
        }
    }

    @Test
    fun `任何角度都不会算出非法值`() {
        // 翻面会走到 180°，拖动可能到 ±360°；这里只要求「有限且为正」，
        // 上限由调用方 coerceIn(0.6, 1) 兜（90° 侧对时算出来会 >1，放大没有意义）
        for (yaw in -360..360 step 15) {
            for (pitch in -20..20 step 5) {
                val fit = cardProjectionFit(pitch.toFloat(), yaw.toFloat())
                assertTrue("fit 必须有限：pitch=$pitch yaw=$yaw → $fit", fit.isFinite())
                assertTrue("fit 必须为正：pitch=$pitch yaw=$yaw → $fit", fit > 0f)
                assertTrue("fit 不该离谱：pitch=$pitch yaw=$yaw → $fit", fit in 0.2f..3f)
            }
        }
    }
}
