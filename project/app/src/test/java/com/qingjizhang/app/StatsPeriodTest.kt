package com.qingjizhang.app

import com.qingjizhang.app.data.StatsPeriod
import com.qingjizhang.app.util.DateFmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * v2.31.0 统计区间模型的单测（三合一 Step 1）。
 *
 * 这个类接手了以前分散在五处的「这段时间算哪几天」：
 * `statsWindow` / `buildStats` / `buildReport` / `calDays` / `TxnListSpecs.rangeOf`。
 * 只要它的边界错了，总览、报表、日历会同时错，所以每个分支都要钉住。
 */
class StatsPeriodTest {

    private val today = LocalDate.of(2026, 11, 15)

    // ---------------------------------------------------------------- 区间边界

    /**
     * 决策 D3：按日 = **最近 7 天**（锚点是区间的最后一天）。
     * v2.31 曾误写成 1 天，结果趋势图 7 个点、上面的合计只算当天。
     */
    @Test
    fun `按日 是最近七天`() {
        val p = StatsPeriod.day(today)
        assertEquals(LocalDate.of(2026, 11, 9), p.start)
        assertEquals(today, p.lastDay)
        assertEquals(today.plusDays(1), p.endExclusive)
        assertEquals(7, p.dayCount)
        // 趋势窗口和统计区间是同一段，否则「图里有数、合计没有」
        assertEquals(p.start, p.trendStart)
    }

    @Test
    fun `按月 是自然月初到月末`() {
        val p = StatsPeriod.month(today)
        assertEquals(LocalDate.of(2026, 11, 1), p.start)
        assertEquals(LocalDate.of(2026, 12, 1), p.endExclusive)
        assertEquals(30, p.dayCount)
    }

    @Test
    fun `按年 是自然年初到年末`() {
        val p = StatsPeriod.year(today)
        assertEquals(LocalDate.of(2026, 1, 1), p.start)
        assertEquals(LocalDate.of(2027, 1, 1), p.endExclusive)
        assertEquals(365, p.dayCount)
    }

    /** 2026-11-15 是周日：本周 = 11-09(周一) ~ 11-16(周一，不含) */
    @Test
    fun `按周 以周一为第一天`() {
        val p = StatsPeriod.week(today)
        assertEquals(LocalDate.of(2026, 11, 9), p.start)
        assertEquals(LocalDate.of(2026, 11, 16), p.endExclusive)
        assertEquals(7, p.dayCount)
        // 周日选「本周」不能跳到下一周
        assertEquals(LocalDate.of(2026, 11, 9), StatsPeriod.week(LocalDate.of(2026, 11, 15)).start)
    }

    @Test
    fun `自定义区间 首尾顺序反了会纠正`() {
        val p = StatsPeriod.of(
            StatsPeriod.CUSTOM,
            today,
            LocalDate.of(2026, 3, 31),
            LocalDate.of(2026, 3, 1)
        )
        assertEquals(LocalDate.of(2026, 3, 1), p.start)
        assertEquals(LocalDate.of(2026, 4, 1), p.endExclusive)
        assertEquals(31, p.dayCount)
    }

    @Test
    fun `越界的 kind 退回按月`() {
        val p = StatsPeriod.of(99, today, today, today)
        assertEquals(StatsPeriod.MONTH, p.kind)
        assertEquals(LocalDate.of(2026, 11, 1), p.start)
    }

    // ---------------------------------------------------------------- 翻页

    @Test
    fun `翻页 各档位步长不同`() {
        assertEquals(today.plusDays(3), StatsPeriod.day(today).shift(3).anchor)
        assertEquals(today.plusWeeks(1), StatsPeriod.week(today).shift(1).anchor)
        assertEquals(today.plusMonths(1), StatsPeriod.month(today).shift(1).anchor)
        assertEquals(today.plusYears(-1), StatsPeriod.year(today).shift(-1).anchor)
    }

    /** 自定义区间平移后长度不变，且首尾一起走 */
    @Test
    fun `翻页 自定义区间整段平移`() {
        val p = StatsPeriod.custom(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 20))
        val next = p.next
        assertEquals(LocalDate.of(2026, 3, 21), next.start)
        assertEquals(LocalDate.of(2026, 3, 31), next.lastDay)
        assertEquals(p.dayCount, next.dayCount)
    }

    @Test
    fun `上一期 是等长且紧挨着的`() {
        val p = StatsPeriod.month(today)
        assertEquals(LocalDate.of(2026, 10, 1), p.prev.start)
        assertEquals(LocalDate.of(2026, 11, 1), p.prev.endExclusive)
    }

    // ---------------------------------------------------------------- 取数窗口

    /**
     * 这是本轮真正的 bug 修复点：窗口必须一次覆盖「本期 + 上一期 + 趋势 + 12 个月分类趋势」。
     * 以前窗口只按趋势开，环比和分类趋势去查了根本不存在的账单，结果恒为 0。
     */
    @Test
    fun `取数窗口 覆盖上一期与12个月分类趋势`() {
        val cases = listOf(
            StatsPeriod.day(today),
            StatsPeriod.week(today),
            StatsPeriod.month(today),
            StatsPeriod.year(today),
            StatsPeriod.custom(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 20)),
            StatsPeriod.custom(LocalDate.of(2025, 6, 1), LocalDate.of(2026, 2, 1))
        )
        cases.forEach { p ->
            assertTrue("${p.kind} 的窗口没覆盖本期", p.fetchStart <= p.start)
            assertTrue("${p.kind} 的窗口没覆盖上一期", p.fetchStart <= p.prev.start)
            assertTrue("${p.kind} 的窗口没覆盖 12 个月分类趋势", p.fetchStart <= p.catTrendStart)
            assertEquals("${p.kind} 的窗口尾部必须是本期结束", p.endMs, p.fetchRange.second)
        }
    }

    @Test
    fun `趋势起点 各档位回看长度`() {
        assertEquals(today.minusDays(6), StatsPeriod.day(today).trendStart)
        assertEquals(LocalDate.of(2026, 10, 19), StatsPeriod.week(today).trendStart)
        assertEquals(LocalDate.of(2026, 6, 1), StatsPeriod.month(today).trendStart)
        assertEquals(LocalDate.of(2022, 1, 1), StatsPeriod.year(today).trendStart)
    }

    @Test
    fun `指数 分类趋势恰好看12个月`() {
        val p = StatsPeriod.month(today)
        assertEquals(LocalDate.of(2025, 12, 1), p.catTrendStart)
        assertEquals(LocalDate.of(2026, 12, 1), p.catTrendEndExclusive)
    }

    // ---------------------------------------------------------------- 文案与索引

    @Test
    fun `区间文案 按月按年与旧实现逐字一致`() {
        assertEquals(DateFmt.periodLabel(1, today), StatsPeriod.month(today).label)
        assertEquals(DateFmt.periodLabel(2, today), StatsPeriod.year(today).label)
        assertEquals(
            "2026-03-01 ~ 2026-03-20",
            StatsPeriod.custom(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 20)).label
        )
        assertEquals("11月9日 那周", StatsPeriod.week(today).label)
    }

    @Test
    fun `按日文案 写首尾日期而不是锚点`() {
        // 7 天窗口写「11月15日」会让人以为只统计当天
        assertEquals("11月9日 ~ 11月15日", StatsPeriod.day(today).label)
    }

    @Test
    fun `区间内索引 首尾与越界`() {
        val p = StatsPeriod.month(today)
        assertEquals(0, p.indexOf(LocalDate.of(2026, 11, 1)))
        assertEquals(14, p.indexOf(today))
        assertEquals(-1, p.indexOf(LocalDate.of(2026, 10, 31)))
        assertEquals(-1, p.indexOf(LocalDate.of(2026, 12, 1)))
    }
}
