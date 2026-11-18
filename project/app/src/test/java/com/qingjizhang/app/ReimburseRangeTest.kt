package com.qingjizhang.app

import com.qingjizhang.app.ui.rangeBounds
import com.qingjizhang.app.util.DateFmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 报销页的时间段口径（v2.70.0）。
 *
 * 这里最容易错的是「自选」的右端点：区间是 `[from, to)`，如果直接拿用户选的结束日
 * 转成毫秒当上界，**结束那一天会被整个切掉**（只留下 00:00 那一刻）。
 * 所以内部统一取「结束日次日 0 点」。
 */
class ReimburseRangeTest {

    private val today = LocalDate.of(2026, 11, 18)

    private fun ms(y: Int, m: Int, d: Int) = DateFmt.toMillis(LocalDate.of(y, m, d))

    @Test
    fun thisMonth_isFirstToNextFirst() {
        val (a, b) = rangeBounds(0, today, 0L, 0L)
        assertEquals(ms(2026, 11, 1), a)
        assertEquals(ms(2026, 12, 1), b)
    }

    @Test
    fun lastMonth_isOctober() {
        val (a, b) = rangeBounds(1, today, 0L, 0L)
        assertEquals(ms(2026, 10, 1), a)
        assertEquals(ms(2026, 11, 1), b)
    }

    @Test
    fun lastThreeMonths_startsFromSeptember() {
        val (a, b) = rangeBounds(2, today, 0L, 0L)
        assertEquals(ms(2026, 9, 1), a)
        assertEquals(ms(2026, 12, 1), b)
    }

    @Test
    fun all_isUnbounded() {
        val (a, b) = rangeBounds(3, today, 0L, 0L)
        assertEquals(0L, a)
        assertEquals(Long.MAX_VALUE, b)
    }

    @Test
    fun custom_includesTheWholeEndDay() {
        val from = ms(2026, 10, 5)
        val to = ms(2026, 10, 9)
        val (a, b) = rangeBounds(4, today, from, to)
        assertEquals(from, a)
        // 上界是 10-10 00:00 —— 10-09 23:59 必须还在区间里
        assertEquals(ms(2026, 10, 10), b)
        assertTrue(DateFmt.toMillis(LocalDateTime.of(2026, 10, 9, 23, 59)) < b)
    }

    @Test
    fun custom_singleDayIsThatWholeDay() {
        val d = ms(2026, 10, 9)
        val (a, b) = rangeBounds(4, today, d, d)
        assertEquals(d, a)
        assertEquals(ms(2026, 10, 10), b)
    }

    @Test
    fun custom_swappedEndsStillWork() {
        // 用户先点结束日再改开始日：两个值反过来传也得算对
        val from = ms(2026, 10, 5)
        val to = ms(2026, 10, 9)
        val (a, b) = rangeBounds(4, today, to, from)
        assertEquals(from, a)
        assertEquals(ms(2026, 10, 10), b)
    }
}
