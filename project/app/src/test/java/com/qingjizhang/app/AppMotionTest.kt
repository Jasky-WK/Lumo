package com.qingjizhang.app

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import com.qingjizhang.app.ui.theme.AppMotion
import com.qingjizhang.app.ui.theme.AppMotionLevel
import com.qingjizhang.app.ui.theme.motionLevelOf
import com.qingjizhang.app.ui.theme.resolveMotionLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 动效档位（v2.30.0）。
 *
 * 这层很容易被「顺手加个参数」改坏，而坏了之后表现得像「设置不生效」——
 * 用户切到「关闭」发现还有按压缩放，会以为是 bug。这里把每条契约钉住。
 */
class AppMotionTest {
    @Test
    fun amountTransitionKeepsThePreviousRollingStyle() {
        assertTrue(AppMotion(AppMotionLevel.Off).roll<Float>() is SnapSpec<*>)
        val lite = AppMotion(AppMotionLevel.Lite).roll<Float>() as TweenSpec<Float>
        assertEquals(320, lite.durationMillis)
        for (level in listOf(AppMotionLevel.Standard, AppMotionLevel.Full)) {
            val spec = AppMotion(level).roll<Float>() as TweenSpec<Float>
            assertEquals(1000, spec.durationMillis)
            assertTrue((0..100).any { spec.easing.transform(it / 100f) > 1f })
        }
    }

    @Test
    fun `关闭档所有动画都是瞬时`() {
        val m = AppMotion(AppMotionLevel.Off)
        assertEquals(0, m.pageIn)
        assertEquals(0, m.pageOut)
        assertTrue(m.press<Float>() is SnapSpec<*>)
        assertTrue(m.expand() is SnapSpec<*>)
        assertTrue(m.quick<Float>() is SnapSpec<*>)
        assertTrue(m.tabSettle<Float>() is SnapSpec<*>)
        assertTrue(m.dragStretch<Float>() is SnapSpec<*>)
        assertTrue(m.menuBody(spring<Float>(dampingRatio = 0.78f, stiffness = 400f), 160) is SnapSpec<*>)
    }

    @Test
    fun `自定义按压深度也按档位降级`() {
        assertEquals(1f, AppMotion(AppMotionLevel.Off).pressScaleFor(0.94f), 0.0001f)
        val lite = AppMotion(AppMotionLevel.Lite).pressScaleFor(0.94f)
        assertTrue("精简档应比标准档缩得浅", lite > 0.94f && lite < 1f)
        assertEquals(0.94f, AppMotion(AppMotionLevel.Standard).pressScaleFor(0.94f), 0.0001f)
        assertEquals(0.94f, AppMotion(AppMotionLevel.Full).pressScaleFor(0.94f), 0.0001f)
    }

    @Test
    fun `底栏与锚点菜单的新规格按档位降级`() {
        val lite = AppMotion(AppMotionLevel.Lite)
        val tab = lite.tabSettle<Float>() as TweenSpec<Float>
        assertEquals(160, tab.durationMillis)
        val drag = lite.dragStretch<Float>() as TweenSpec<Float>
        assertTrue(drag.durationMillis <= 160)
        val menuBack = lite.menuBody(spring<Float>(dampingRatio = 0.78f, stiffness = 420f), 160)
        assertTrue(menuBack is TweenSpec<*>)
        assertEquals(160, (menuBack as TweenSpec<*>).durationMillis)

        val standard = AppMotion(AppMotionLevel.Standard)
        assertTrue(standard.tabSettle<Float>() is SpringSpec<*>)
        assertTrue(standard.dragStretch<Float>() is SpringSpec<*>)
        assertTrue(standard.menuBody(spring<Float>(dampingRatio = 0.78f, stiffness = 420f), 160) is SpringSpec<*>)
        val eased = standard.quick<Float>(90, CubicBezierEasing(0.2f, 0.9f, 0.24f, 1f)) as TweenSpec<Float>
        assertEquals(90, eased.durationMillis)
    }

    @Test
    fun `关闭档不缩放也不做传感器倾斜`() {
        val m = AppMotion(AppMotionLevel.Off)
        assertFalse(m.enabled)
        assertFalse(m.sensorTilt)
        assertEquals(1f, m.pressScale, 0.0001f)
    }

    @Test
    fun `精简档仍有短时长但不是弹簧`() {
        val m = AppMotion(AppMotionLevel.Lite)
        assertTrue(m.enabled)
        assertTrue(m.press<Float>() is TweenSpec<*>)
        assertTrue(
            "精简档的按压必须压到 100ms 内，否则低端机上还是卡",
            (m.press<Float>() as TweenSpec<*>).durationMillis <= 100
        )
        assertTrue((m.quick<Float>(600) as TweenSpec<*>).durationMillis <= 160)
    }

    @Test
    fun `按压缩放从关闭到完整逐档变深`() {
        val off = AppMotion(AppMotionLevel.Off).pressScale
        val lite = AppMotion(AppMotionLevel.Lite).pressScale
        val std = AppMotion(AppMotionLevel.Standard).pressScale
        assertEquals(1f, off, 0.0001f)
        assertTrue("精简档应该比标准档缩得浅", lite > std)
        assertTrue("标准档必须真的缩一点", std < 1f)
    }

    @Test
    fun `页面转场时长随档位递增`() {
        val levels = listOf(
            AppMotionLevel.Off,
            AppMotionLevel.Lite,
            AppMotionLevel.Standard,
            AppMotionLevel.Full
        ).map { AppMotion(it) }
        levels.zipWithNext().forEach { (a, b) ->
            assertTrue("${b.level} 的进入时长应该 >= ${a.level}", b.pageIn >= a.pageIn)
            assertTrue("${b.level} 的退出时长应该 >= ${a.level}", b.pageOut >= a.pageOut)
        }
        // 退出永远不慢于进入：旧页面要尽快让位
        levels.forEach { assertTrue("${it.level} 退出不应比进入慢", it.pageOut <= it.pageIn) }
    }

    @Test
    fun `四档文案互不重复`() {
        val labels = AppMotionLevel.entries.map { it.label }
        assertEquals(labels.size, labels.toSet().size)
        AppMotionLevel.entries.forEach { assertTrue("${it.name} 的说明不能为空", it.desc.isNotBlank()) }
    }

    @Test
    fun `ordinal 落盘往返一致`() {
        AppMotionLevel.entries.forEach { level ->
            assertEquals(level, motionLevelOf(level.ordinal))
        }
    }

    @Test
    fun `越界 ordinal 回落标准档而不是崩`() {
        assertEquals(AppMotionLevel.Standard, motionLevelOf(-1))
        assertEquals(AppMotionLevel.Standard, motionLevelOf(99))
    }

    @Test
    fun `老用户开过减少动效会迁移成关闭档`() {
        assertEquals(AppMotionLevel.Off, resolveMotionLevel(ordinal = null, legacyReduce = true))
    }

    @Test
    fun `老用户没开减少动效迁移成标准档`() {
        assertEquals(AppMotionLevel.Standard, resolveMotionLevel(ordinal = null, legacyReduce = false))
    }

    @Test
    fun `已写过档位时以档位为准不再看旧开关`() {
        assertEquals(
            "旧开关残留不能让用户升级后动效被强制关掉",
            AppMotionLevel.Full,
            resolveMotionLevel(ordinal = AppMotionLevel.Full.ordinal, legacyReduce = true)
        )
    }

    @Test
    fun `相同档位相等且可作 key`() {
        val a = AppMotion(AppMotionLevel.Standard)
        val b = AppMotion(AppMotionLevel.Standard)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, AppMotion(AppMotionLevel.Full))
    }
}
