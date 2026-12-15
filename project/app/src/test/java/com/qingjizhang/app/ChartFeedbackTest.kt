package com.qingjizhang.app

import com.qingjizhang.app.ui.calendarGridRows
import com.qingjizhang.app.ui.compactYuan
import com.qingjizhang.app.ui.dayDescription
import com.qingjizhang.app.ui.unfinishedMonthIndex
import com.qingjizhang.app.vm.CalendarMonth
import com.qingjizhang.app.vm.DayStat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ChartFeedbackTest {
    private val today = LocalDate.of(2026, 12, 14)
    private val day = DayStat(14, incomeCents = 125050, expenseCents = 1, otherCount = 1, count = 3)

    @Test fun showsSmallAmounts() {
        assertEquals("<1", compactYuan(1))
        assertEquals("<1", compactYuan(99))
        assertEquals("1", compactYuan(100))
        // 9999.99 元四舍五入成 10.0k → 10k，不出现 10000 或 10.0k
        assertEquals("10k", compactYuan(999_999))
        assertEquals("1w", compactYuan(1_000_000))
        assertEquals("10w", compactYuan(10_000_000))
    }

    @Test fun dayIncludesExactAmounts() {
        assertEquals("今天，2026年12月14日，共3笔，支出¥0.01，收入¥1,250.50，其中1笔不计收支", dayDescription(today, day, true))
        assertEquals("2026年12月14日，无账单", dayDescription(today, DayStat(14), false))
        assertEquals(
            "2026年12月14日，共2笔，其中2笔不计收支",
            dayDescription(today, DayStat(14, otherCount = 2, count = 2), false)
        )
    }

    @Test fun monthGridCoversFourFiveAndSixWeekMonths() {
        assertEquals("2027-02 周一开始的 28 天", 4, calendarGridRows(LocalDate.of(2027, 2, 1)))
        assertEquals("2026-12 周二开始的 31 天", 5, calendarGridRows(LocalDate.of(2026, 12, 1)))
        assertEquals("2026-08 周六开始的 31 天要 6 行", 6, calendarGridRows(LocalDate.of(2026, 8, 1)))
        assertEquals("2026-11 周日开始的 30 天要 6 行", 6, calendarGridRows(LocalDate.of(2026, 11, 1)))
        assertEquals("2024-02 闰年 29 天", 5, calendarGridRows(LocalDate.of(2024, 2, 10)))
        assertEquals("月中 anchor 也按当月第一天算", 5, calendarGridRows(LocalDate.of(2026, 12, 31)))
    }

    @Test fun rejectsOtherMonthsAndLedgers() {
        val month = CalendarMonth(1, today.withDayOfMonth(1), listOf(day))
        assertEquals(listOf(day), month.daysFor(1, today))
        assertNull(month.daysFor(2, today))
        assertNull(month.daysFor(1, today.plusMonths(1)))
        assertNull(month.daysFor(1, today.minusYears(1)))
    }

    @Test fun onlyCurrentYearHasUnfinishedMonth() {
        assertEquals(11, unfinishedMonthIndex(2026, today))
        assertEquals(0, unfinishedMonthIndex(2027, today.plusMonths(1)))
        assertNull(unfinishedMonthIndex(2025, today))
    }
}
