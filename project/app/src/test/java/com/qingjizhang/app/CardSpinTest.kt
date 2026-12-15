package com.qingjizhang.app

import com.qingjizhang.app.ui.components.SPIN_DEADZONE
import com.qingjizhang.app.ui.components.flingFlipTarget
import com.qingjizhang.app.ui.components.isCardBack
import com.qingjizhang.app.ui.components.nextFlipTarget
import com.qingjizhang.app.ui.components.normalizeCardAngle
import com.qingjizhang.app.ui.theme.GlassPerf
import com.qingjizhang.app.ui.theme.PerfPolicy
import com.qingjizhang.app.ui.theme.PerfScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡面翻转 / 甩动 + 按场景分档（v3.0.1-beta6）。
 *
 * 翻面这类几何最容易出的错是「转了几圈之后正反面认反」——
 * 表现是翻过去看到镜像文字，只有装机才看得见，所以把归一化钉在这里。
 */
class CardSpinTest {

    @Test
    fun `点一下总是翻半圈`() {
        assertEquals(180f, nextFlipTarget(0f), 0.01f)
        assertEquals(360f, nextFlipTarget(180f), 0.01f)
        assertEquals(540f, nextFlipTarget(360f), 0.01f)
    }

    @Test
    fun `正面背面判断在多圈之后仍然正确`() {
        assertFalse(isCardBack(0f))
        assertTrue(isCardBack(180f))
        assertFalse(isCardBack(360f))
        assertTrue(isCardBack(540f))     // 转了一圈半 = 背面
        assertFalse(isCardBack(720f))    // 两圈 = 正面
        assertTrue(isCardBack(-180f))    // 反向翻也是背面
    }

    @Test
    fun `归一化把负数和大角度收回 0 到 360`() {
        assertEquals(0f, normalizeCardAngle(360f), 0.01f)
        assertEquals(180f, normalizeCardAngle(-180f), 0.01f)
        assertEquals(90f, normalizeCardAngle(450f), 0.01f)
    }

    @Test
    fun `甩速在死区内与点击完全一致`() {
        assertEquals(nextFlipTarget(0f), flingFlipTarget(0f, 0f), 0.01f)
        assertEquals(nextFlipTarget(0f), flingFlipTarget(0f, SPIN_DEADZONE), 0.01f)
        assertEquals(nextFlipTarget(180f), flingFlipTarget(180f, -SPIN_DEADZONE), 0.01f)
    }

    @Test
    fun `甩得快会多转`() {
        // 超出死区 2600 px/s → 182° 额外 → 落在 360（多转了半圈）
        val fast = flingFlipTarget(0f, SPIN_DEADZONE + 2_600f)
        assertTrue("应该比普通翻面转得多：$fast", fast > nextFlipTarget(0f))
        assertEquals(0f, fast % 180f, 0.01f)   // 仍然停在正/背面
    }

    @Test
    fun `最多多转一圈`() {
        val crazy = flingFlipTarget(0f, 100_000f)
        assertEquals("再多也只多转一圈（180 + 360）", 540f, crazy, 0.01f)
        assertEquals(0f, crazy % 180f, 0.01f)
    }

    @Test
    fun `反向甩是往回翻`() {
        val back = flingFlipTarget(180f, -(SPIN_DEADZONE + 2_600f))
        assertTrue("反向甩应该比 360 小：$back", back < nextFlipTarget(180f))
    }
}

/** 按场景分档：只影响玻璃档位，不碰任何数据 */
class PerfPolicyTest {

    @Test
    fun `长列表先把折射砍掉`() {
        assertEquals(GlassPerf.LensOff, PerfPolicy.levelFor(PerfScene.LongList, GlassPerf.Full))
        // 已经是低档就不要再降
        assertEquals(GlassPerf.LensOff, PerfPolicy.levelFor(PerfScene.LongList, GlassPerf.LensOff))
        assertEquals(GlassPerf.Fake, PerfPolicy.levelFor(PerfScene.LongList, GlassPerf.Fake))
    }

    @Test
    fun `浮层反而给满折射`() {
        assertEquals(GlassPerf.Full, PerfPolicy.levelFor(PerfScene.Overlay, GlassPerf.LensOff))
        assertEquals(GlassPerf.Full, PerfPolicy.levelFor(PerfScene.Overlay, GlassPerf.Full))
    }

    @Test
    fun `用户关掉玻璃时浮层也必须是纯色`() {
        // 否则就是「设置不生效」—— 用户关的是玻璃，不是「某个页面」
        assertEquals(GlassPerf.Fake, PerfPolicy.levelFor(PerfScene.Overlay, GlassPerf.Fake))
    }

    @Test
    fun `首页和详情保持全局结论`() {
        GlassPerf.entries.forEach { base ->
            assertEquals(base, PerfPolicy.levelFor(PerfScene.Home, base))
            assertEquals(base, PerfPolicy.levelFor(PerfScene.Detail, base))
        }
    }

    @Test
    fun `手动锁定的三档不会被场景策略改写`() {
        GlassPerf.entries.forEach { locked ->
            PerfScene.entries.forEach { scene ->
                assertEquals(
                    "手动 $locked 在 $scene 场景下必须保持原档",
                    locked,
                    PerfPolicy.levelFor(scene, locked, lockedByUser = true)
                )
            }
        }
    }
}
