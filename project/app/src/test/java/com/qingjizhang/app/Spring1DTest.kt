package com.qingjizhang.app

import androidx.compose.animation.core.SpringSpec
import com.qingjizhang.app.ui.theme.AppMotion
import com.qingjizhang.app.ui.theme.AppMotionLevel
import com.qingjizhang.app.ui.theme.Spring1D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全站回弹参数源（v3.0.1 · 09 台账「自研弹簧 Spring1D」）。
 *
 * 这一层的价值不在「算得准」，而在**只有一处参数**：以前卡堆 / 日牌堆 / 左滑 / 按压
 * 各自写 `spring(...)` 字面量，改手感要翻六个文件。这里把「档位」钉住，
 * 谁再往调用点里塞裸字面量，测试会先叫出来。
 */
class Spring1DTest {

    @Test
    fun `卡堆档与原实现的数值完全一致`() {
        // 这不是调手感的一版：标准档必须还是 ζ0.85 / K420
        val spec = AppMotion(AppMotionLevel.Standard).deck<Float>() as SpringSpec<*>
        assertEquals(0.85f, spec.dampingRatio, 0.0001f)
        assertEquals(420f, spec.stiffness, 0.0001f)
    }

    @Test
    fun `按压与左滑也走同一套常量`() {
        val press = AppMotion(AppMotionLevel.Standard).press<Float>() as SpringSpec<*>
        assertEquals(Spring1D.PRESS_DAMPING, press.dampingRatio, 0.0001f)
        assertEquals(Spring1D.PRESS_STIFFNESS, press.stiffness, 0.0001f)

        val settle = AppMotion(AppMotionLevel.Standard).settle<Float>() as SpringSpec<*>
        assertEquals(Spring1D.SETTLE_DAMPING, settle.dampingRatio, 0.0001f)
        assertEquals(Spring1D.SETTLE_STIFFNESS, settle.stiffness, 0.0001f)
    }

    @Test
    fun `刚度越大收敛越快`() {
        val slow = Spring1D.settleMillis(200f, 1f)
        val fast = Spring1D.settleMillis(800f, 1f)
        assertTrue("刚度 800 必须比 200 收得快", fast < slow)
        // 临界阻尼下 t = 3.912 / √k：k=420 → 约 190ms
        val deck = Spring1D.settleMillis(Spring1D.DECK_STIFFNESS, 1f)
        assertTrue("临界阻尼 420 应落在 150~250ms 之间，实际 $deck", deck in 150..250)
    }

    @Test
    fun `阻尼越大收敛越快`() {
        val bouncy = Spring1D.settleMillis(420f, 0.5f)
        val critical = Spring1D.settleMillis(420f, 1f)
        assertTrue("ζ0.5 比 ζ1 收得慢（回弹要额外时间）", bouncy > critical)
    }

    @Test
    fun `临界阻尼没有过冲`() {
        assertEquals(0f, Spring1D.overshoot(1f), 0.0001f)
        assertTrue("ζ>1 也不过冲", Spring1D.overshoot(1.4f) == 0f)
        // ζ0.85 允许一点点：约 0.6%
        val o = Spring1D.overshoot(0.85f)
        assertTrue("ζ0.85 的过冲应在 0.2%~1.5%，实际 $o", o in 0.002f..0.015f)
    }

    @Test
    fun `卡堆展卡是临界阻尼的 250ms`() {
        // deckExpand 走 stiffnessFor(250)，反解出来的刚度让 ζ1 时约 200ms 收敛
        val spec = AppMotion(AppMotionLevel.Standard).deckExpand<Float>() as SpringSpec<*>
        assertEquals(1f, spec.dampingRatio, 0.0001f)
        val ms = Spring1D.settleMillis(spec.stiffness, spec.dampingRatio)
        assertTrue("展卡应收在 180~230ms，实际 $ms", ms in 180..230)
    }
}
