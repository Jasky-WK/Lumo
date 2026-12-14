package com.qingjizhang.app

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
    }

    @Test fun dayIncludesExactAmounts() {
        assertEquals("今天，2026年12月14日，共3笔，支出¥0.01，收入¥1,250.50，其中1笔不计收支", dayDescription(today, day, true))
        assertEquals("2026年12月14日，无账单", dayDescription(today, DayStat(14), false))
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
