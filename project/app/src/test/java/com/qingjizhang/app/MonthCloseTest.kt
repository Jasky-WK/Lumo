package com.qingjizhang.app

import com.qingjizhang.app.data.MonthClose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 月末结账提醒（v2.43.0 · §8.10）。
 *
 * 这条提醒每个月只在最后三天出现，真机上一年才能验十二次，
 * 所以边界（窗口 / 门槛 / 跨月）全靠这里钉住。
 *
 * 三个必须成立的性质：
 * 1. 非月末窗口一律不提醒（否则每月中旬开始天天弹）；
 * 2. 缺得少不提醒（月末缺两三天是常态，不是「忘了记」）；
 * 3. 只统计**本月且不超过今天**的日期 —— 上个月的记录、未来的日期都不能算进来。
 */
class MonthCloseTest {

    private fun dates(vararg d: Int, month: Int = 11, year: Int = 2026): Set<LocalDate> =
        d.map { LocalDate.of(year, month, it) }.toSet()

    /** 整段日期（测试里常要「这个月记了 1~N 号」） */
    private fun days(range: IntRange, month: Int = 11, year: Int = 2026): Set<LocalDate> =
        range.map { LocalDate.of(year, month, it) }.toSet()

    /** 整月减去几个空档日（模拟「就那几天忘了记」） */
    private fun daysExcept(excluded: Set<Int>, month: Int = 11, year: Int = 2026): Set<LocalDate> {
        val last = LocalDate.of(year, month, 1).lengthOfMonth()
        return (1..last).filter { it !in excluded }.map { LocalDate.of(year, month, it) }.toSet()
    }

    @Test
    fun `非月末窗口不提醒`() {
        val today = LocalDate.of(2026, 11, 16)
        assertFalse(MonthClose.inWindow(today))
        assertNull(MonthClose.evaluate(today, emptySet()))
    }

    @Test
    fun `11月最后三天在窗口内`() {
        // 11 月 30 天 → 28 / 29 / 30 号
        assertTrue(MonthClose.inWindow(LocalDate.of(2026, 11, 28)))
        assertTrue(MonthClose.inWindow(LocalDate.of(2026, 11, 30)))
        assertFalse(MonthClose.inWindow(LocalDate.of(2026, 11, 27)))
    }

    @Test
    fun `2月按28天算窗口`() {
        // 2026 不是闰年，2 月 28 天 → 26 / 27 / 28
        assertTrue(MonthClose.inWindow(LocalDate.of(2026, 2, 26)))
        assertFalse(MonthClose.inWindow(LocalDate.of(2026, 2, 25)))
    }

    @Test
    fun `缺够5天才提醒`() {
        val today = LocalDate.of(2026, 11, 30)
        // 30 天里记了 26 天 → 缺 4 天，不够门槛
        assertNull(MonthClose.evaluate(today, days(1..26)))

        // 记了 25 天（跳过 5 个空档） → 缺 5 天，提醒
        val info = MonthClose.evaluate(today, daysExcept(setOf(3, 8, 15, 22, 29)))
        assertEquals(5, info?.missingDays)
        assertEquals(25, info?.recordedDays)
        assertEquals("11 月", info?.label)
        assertEquals("2026-11", info?.monthKey)
    }

    @Test
    fun `一笔都没记时不提醒`() {
        // 新装 App / 空账本：整月零记录时提示「还有 29 天没记」既是废话又像催债
        assertNull(MonthClose.evaluate(LocalDate.of(2026, 11, 29), emptySet()))
        // 只记了 2 天也不够「在用的用户」，仍然不提醒
        assertNull(MonthClose.evaluate(LocalDate.of(2026, 11, 29), dates(5, 12)))
        // 记够 3 天就进入提醒范围
        assertEquals(26, MonthClose.evaluate(LocalDate.of(2026, 11, 29), dates(5, 12, 20))?.missingDays)
    }

    @Test
    fun `别的月份与未来的日期都不算`() {
        val today = LocalDate.of(2026, 11, 30)
        // 10 月记满、12 月 1 号也记了 → 11 月只记了 3 天，缺额必须是 27（跨月的不算）
        val recorded = days(1..31, month = 10) +
            dates(1, month = 12) +
            dates(2, 9, 16)
        val info = MonthClose.evaluate(today, recorded)
        assertEquals(27, info?.missingDays)
        assertEquals(3, info?.recordedDays)
    }

    @Test
    fun `同一天多笔只算一天`() {
        val today = LocalDate.of(2026, 11, 30)
        // 只记了 3 天（每天可能好几笔）→ 记了 3 天、缺 27 天；Set 天然去重
        val recorded = dates(1, 1, 1, 15, 20)
        val info = MonthClose.evaluate(today, recorded)
        assertEquals(27, info?.missingDays)
        assertEquals(3, info?.recordedDays)
    }

    @Test
    fun `月末当天缺额按实际天数算而非整月`() {
        // 11 月 28 号（窗口第一天）：已过 28 天，记了 20 天 → 缺 8 天
        val today = LocalDate.of(2026, 11, 28)
        val info = MonthClose.evaluate(today, days(1..20))
        assertEquals(8, info?.missingDays)
    }
}
