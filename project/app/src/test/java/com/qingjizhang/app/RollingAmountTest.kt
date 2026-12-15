package com.qingjizhang.app

import androidx.compose.animation.core.TweenSpec
import com.qingjizhang.app.ui.components.amountSpeechText
import com.qingjizhang.app.ui.components.interpolateCents
import com.qingjizhang.app.ui.components.shouldRollCents
import com.qingjizhang.app.ui.theme.AppMotion
import com.qingjizhang.app.ui.theme.AppMotionLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RollingAmountTest {
    @Test
    fun finalFrameKeepsExactCents() {
        assertEquals(16_777_217L, interpolateCents(0L, 16_777_217L, 1f))
        assertEquals(-12_345L, interpolateCents(99_999L, -12_345L, 1f))
    }

    @Test
    fun midpointHandlesSignedBalance() {
        assertEquals(0L, interpolateCents(-10_000L, 10_000L, 0.5f))
        assertEquals(5_000L, interpolateCents(0L, 10_000L, 0.5f))
    }

    @Test
    fun allThreeAmountsRollFromZeroAndSettle() {
        val spec = AppMotion(AppMotionLevel.Standard).roll<Float>() as TweenSpec<Float>
        for (amount in listOf(16_777_217L, 120_030L, -16_657_187L)) {
            val frames = (0..100).map { interpolateCents(0L, amount, spec.easing.transform(it / 100f)) }
            assertEquals(0L, frames.first())
            assertTrue(frames.distinct().size > 50)
            assertTrue(frames.any { kotlin.math.abs(it) > kotlin.math.abs(amount) })
            assertEquals(amount, frames.last())
        }
    }

    @Test
    fun reboundDoesNotInventOppositeSigns() {
        assertEquals(0L, interpolateCents(10_000L, 0L, 1.08f))
        assertEquals(0L, interpolateCents(-10_000L, 0L, 1.08f))
        assertEquals(1L, interpolateCents(10_000L, 1L, 1f))
    }

    @Test
    fun onlyAnimateWhenTargetActuallyChanges() {
        val standard = AppMotion(AppMotionLevel.Standard)
        assertFalse("目标未变化时（重组/换主题）不重播", shouldRollCents(12_345L, 12_345L, standard))
        assertFalse("关闭档不播放滚动", shouldRollCents(0L, 12_345L, AppMotion(AppMotionLevel.Off)))
        assertTrue(shouldRollCents(12_345L, 13_000L, standard))
        assertTrue(shouldRollCents(12_345L, 12_000L, AppMotion(AppMotionLevel.Lite)))
        // 目标连续变化时从当前显示值继续，不回到 0
        assertEquals(11_250L, interpolateCents(10_000L, 12_500L, 0.5f))
        assertEquals(6_000L, interpolateCents(10_000L, 2_000L, 0.5f))
    }

    @Test
    fun speechTextAlwaysDescribesFinalAmount() {
        assertEquals("¥0.00", amountSpeechText(0L))
        assertEquals("¥167,772.17", amountSpeechText(16_777_217L))
        assertEquals("-¥123.45", amountSpeechText(-12_345L))
        assertEquals("¥0.01", amountSpeechText(1L))
        assertEquals("+¥0.01", amountSpeechText(1L, forceSign = true))
        assertEquals("-¥0.01", amountSpeechText(-1L, forceSign = true))
    }

    @Test
    fun rollingComponentIsSharedAndDoesNotReplayOnEntry() {
        val uiRoot = listOf(
            File("src/main/java/com/qingjizhang/app/ui"),
            File("app/src/main/java/com/qingjizhang/app/ui")
        ).firstOrNull { it.isDirectory }
            ?: error("找不到 ui 目录，CWD = ${File("").absolutePath}")
        fun code(rel: String): String = File(uiRoot, rel).readText()
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
            .replace(Regex("//[^\\n]*"), " ")

        val rolling = code("components/RollingAmount.kt")
        assertTrue("首次挂载应以当前目标值为起点，不重复入场滚动", rolling.contains("mutableLongStateOf(target)"))
        assertTrue("语义应只暴露最终金额", rolling.contains("amountSpeechText(cents, forceSign)"))

        val accounts = code("AccountsScreen.kt")
        assertTrue("净资产条试点共用滚动组件", accounts.contains("RollingAmountText("))
        val overview = code("OverviewPanes.kt")
        assertTrue("总览继续共用同一套滚动实现", overview.contains("rememberRollingCents(stats."))
        assertFalse("插值实现只保留组件里一份", overview.contains("fun interpolateCents"))
        assertTrue("总览不再保留私有滚动实现", !overview.contains("private fun rememberRollingCents"))
    }
}
