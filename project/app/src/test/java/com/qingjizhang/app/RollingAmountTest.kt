package com.qingjizhang.app

import com.qingjizhang.app.ui.interpolateCents
import com.qingjizhang.app.ui.theme.AppMotion
import com.qingjizhang.app.ui.theme.AppMotionLevel
import androidx.compose.animation.core.TweenSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
