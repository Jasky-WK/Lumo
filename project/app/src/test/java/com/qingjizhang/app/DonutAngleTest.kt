package com.qingjizhang.app

import com.qingjizhang.app.ui.components.DONUT_GAP_DEG
import com.qingjizhang.app.ui.components.DONUT_MIN_DEG
import com.qingjizhang.app.ui.components.donutSweepAngles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * v2.44.0：环形图角度分配。
 *
 * 这个函数是纯函数，出错的后果是「图例里有的分类在环上看不见」——
 * 用户会以为环图算错了，所以我们把几条不变量钉在测试里。
 */
class DonutAngleTest {

    /** 总和必须始终等于 360（浮点尾差 < 0.05°） */
    private fun assertConserved(angles: List<Float>) {
        val sum = angles.sum()
        assertTrue("角度和 $sum 应该约等于 360", abs(sum - 360f) < 0.05f)
    }

    @Test
    fun `大中小都正常时按比例分配`() {
        // 60% / 30% / 10% → 216 / 108 / 36
        val a = donutSweepAngles(listOf(6000L, 3000L, 1000L), gapDeg = 0f)
        assertEquals(216f, a[0], 0.1f)
        assertEquals(108f, a[1], 0.1f)
        assertEquals(36f, a[2], 0.1f)
        assertConserved(a)
    }

    @Test
    fun `小到看不见的片被抬到最小角`() {
        // 99% + 1%：1% 原本 3.6°，抬到 6°，缺口由 99% 那片让出
        val a = donutSweepAngles(listOf(9900L, 100L), gapDeg = 0f)
        assertEquals(DONUT_MIN_DEG, a[1], 0.01f)
        assertEquals(360f - DONUT_MIN_DEG, a[0], 0.1f)
        assertConserved(a)
    }

    @Test
    fun `多个碎片一起被抬起来`() {
        // 大块 + 4 个各 0.5% 的碎片：碎片各 6°，大块吃掉剩下的 336°
        val a = donutSweepAngles(listOf(98000L, 500L, 500L, 500L, 500L), gapDeg = 0f)
        (1..4).forEach { assertEquals(DONUT_MIN_DEG, a[it], 0.01f) }
        assertEquals(336f, a[0], 0.15f)
        assertConserved(a)
    }

    @Test
    fun `抬升是连锁的 挤出后中块又不够了也要抬`() {
        // 这组的构造很刻意：中间那片按原始比例是 6.5°（够），
        // 但 5 个碎片各被抬到 6° 之后，剩余额度只剩 330°，
        // 它按剩余额度重算掉到 5.99° —— 必须再抬一次。
        // 只做一轮的实现会在这里留下一个 5.99° 的片（即那条「差一点点」的 bug）。
        val values = listOf(97_694L, 1_806L, 100L, 100L, 100L, 100L, 100L)
        val a = donutSweepAngles(values, gapDeg = 0f)
        a.indices.forEach { i ->
            assertTrue("第 $i 片 ${a[i]}° 不该小于最小角", a[i] >= DONUT_MIN_DEG - 0.05f)
        }
        assertEquals(324f, a[0], 0.2f)
        assertConserved(a)
    }

    @Test
    fun `金额为零的片不占角度`() {
        val a = donutSweepAngles(listOf(5000L, 0L, 5000L), gapDeg = 0f)
        assertEquals(0f, a[1], 0.001f)
        assertEquals(180f, a[0], 0.1f)
        assertEquals(180f, a[2], 0.1f)
        assertConserved(a)
    }

    @Test
    fun `片多到保底角度放不下时退化为平分`() {
        // 100 个等额分类：保底 6° * 100 = 600° 装不下 → 每片 3.6°
        val n = 100
        val a = donutSweepAngles(List(n) { 100L }, gapDeg = 0f)
        a.forEach { assertEquals(3.6f, it, 0.05f) }
        assertConserved(a)
    }

    @Test
    fun `单一片独占整圈`() {
        val a = donutSweepAngles(listOf(1234L), gapDeg = 0f)
        assertEquals(360f, a[0], 0.01f)
    }

    @Test
    fun `空列表不炸`() {
        assertTrue(donutSweepAngles(emptyList(), gapDeg = 0f).isEmpty())
    }

    @Test
    fun `全是零时平分 不产生 NaN`() {
        val a = donutSweepAngles(listOf(0L, 0L, 0L, 0L), gapDeg = 0f)
        assertEquals(4, a.size)
        a.forEach {
            assertTrue("不能是 NaN", !it.isNaN())
            assertEquals(90f, it, 0.01f)
        }
    }
    // ---------------- v2.56.0：片间间隙（厘米 gap = 4°） ----------------

    @Test
    fun `默认带 4 度间隙 三段合计少 12 度`() {
        val a = donutSweepAngles(listOf(6000L, 3000L, 1000L))
        assertEquals(360f - DONUT_GAP_DEG * 3, a.sum(), 0.05f)
    }

    @Test
    fun `带间隙时每片仍不小于最小角`() {
        val a = donutSweepAngles(listOf(99_000L, 400L, 300L, 200L, 100L))
        a.forEach { assertTrue("每片都该看得见：$it", it >= DONUT_MIN_DEG - 0.05f) }
        assertEquals(360f - DONUT_GAP_DEG * 5, a.sum(), 0.05f)
    }

    @Test
    fun `只有一片时不留缝`() {
        // 单分类的月份：留一个 4° 缺口会看起来像「还有一块没画出来」
        val a = donutSweepAngles(listOf(1234L))
        assertEquals(360f, a[0], 0.001f)
    }

    @Test
    fun `金额为零的片不占缝`() {
        val a = donutSweepAngles(listOf(5000L, 0L, 5000L))
        assertEquals(360f - DONUT_GAP_DEG * 2, a.sum(), 0.05f)
        assertEquals(0f, a[1], 0.001f)
    }
}
