package com.qingjizhang.app

import com.qingjizhang.app.data.Budget
import com.qingjizhang.app.data.BudgetPeriod
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 预算循环与结转（v2.41.0 · §8.2）。
 *
 * 循环预算是「现算区间」，不落库；所以这一批用例是本功能唯一的正确性保障 ——
 * 真机上要等跨月才能看到一轮，不可能靠手点验证。
 *
 * 重点钉住四件事：
 * 1. 每期都是**左闭右开**，跨月 / 跨年 / 周一起算的边界不错一天；
 * 2. 不循环预算的行为与升级前完全一致（`endMillis` 含当天）；
 * 3. 循环预算永远「进行中」，不会因为日期过期变成「已结束」；
 * 4. 结转只加不摊：上期超支按 0 处理，不把负数压到下期。
 */
class BudgetPeriodTest {

    /** 2026-11-16 是周一 */
    private val monday = LocalDate.of(2026, 11, 16)
    private val wednesday = LocalDate.of(2026, 11, 18)

    private fun ms(y: Int, m: Int, d: Int): Long = DateFmt.toMillis(LocalDate.of(y, m, d))

    private fun budget(
        recurKind: Int = BudgetPeriod.NONE,
        carryOver: Boolean = false,
        amountCents: Long = 200000L,
        start: LocalDate = LocalDate.of(2026, 11, 1),
        end: LocalDate = LocalDate.of(2026, 11, 30),
        categoryId: Long = 0L
    ) = Budget(
        id = 1L,
        ledgerId = 1L,
        name = "餐饮",
        startMillis = DateFmt.toMillis(start),
        endMillis = DateFmt.toMillis(end),
        amountCents = amountCents,
        categoryId = categoryId,
        recurKind = recurKind,
        carryOver = carryOver
    )

    private fun txn(id: Long, date: LocalDate, cents: Long, categoryId: Long = 0L) = Txn(
        id = id,
        ledgerId = 1L,
        accountId = 1L,
        categoryId = categoryId,
        type = TxnType.EXPENSE,
        amountCents = cents,
        dateMillis = DateFmt.toMillis(date)
    )

    // ---------------- 区间 ----------------

    @Test
    fun `每月循环取自然月`() {
        val (s, e) = BudgetPeriod.rangeOf(budget(BudgetPeriod.MONTHLY), wednesday)
        assertEquals(ms(2026, 11, 1), s)
        assertEquals(ms(2026, 12, 1), e)
    }

    @Test
    fun `每月循环跨年时结束日是次年 1 月 1 日`() {
        val (s, e) = BudgetPeriod.rangeOf(budget(BudgetPeriod.MONTHLY), LocalDate.of(2026, 12, 20))
        assertEquals(ms(2026, 12, 1), s)
        assertEquals(ms(2027, 1, 1), e)
    }

    @Test
    fun `每周循环从周一开始`() {
        val (s, e) = BudgetPeriod.rangeOf(budget(BudgetPeriod.WEEKLY), wednesday)
        assertEquals(ms(2026, 11, 16), s)
        assertEquals(ms(2026, 11, 23), e)
    }

    @Test
    fun `每周循环在周日仍算上一周`() {
        // 2026-11-22 是周日，仍属于 11/16 那一周
        val (s, e) = BudgetPeriod.rangeOf(budget(BudgetPeriod.WEEKLY), LocalDate.of(2026, 11, 22))
        assertEquals(ms(2026, 11, 16), s)
        assertEquals(ms(2026, 11, 23), e)
    }

    @Test
    fun `每周循环在周一切到新一周`() {
        val (s, _) = BudgetPeriod.rangeOf(budget(BudgetPeriod.WEEKLY), LocalDate.of(2026, 11, 23))
        assertEquals(ms(2026, 11, 23), s)
    }

    @Test
    fun `每年循环取自然年`() {
        val (s, e) = BudgetPeriod.rangeOf(budget(BudgetPeriod.YEARLY), wednesday)
        assertEquals(ms(2026, 1, 1), s)
        assertEquals(ms(2027, 1, 1), e)
    }

    @Test
    fun `不循环预算沿用起止日期且结束日当天算入`() {
        val (s, e) = BudgetPeriod.rangeOf(budget(), wednesday)
        assertEquals(ms(2026, 11, 1), s)
        // endMillis 是 11/30 当天 0 点，右开区间要推到 12/1
        assertEquals(ms(2026, 12, 1), e)
        val lastDay = DateFmt.toMillis(LocalDate.of(2026, 11, 30))
        assertTrue("结束日当天必须落在区间内", lastDay in s until e)
    }

    // ---------------- 状态 ----------------

    @Test
    fun `循环预算永远进行中`() {
        // 起止写的是 11 月，今天是次年 3 月，仍然算进行中
        assertEquals(1, BudgetPeriod.phaseOf(budget(BudgetPeriod.MONTHLY), LocalDate.of(2027, 3, 1)))
    }

    @Test
    fun `不循环预算按日期判未开始与已结束`() {
        val b = budget()
        assertEquals(0, BudgetPeriod.phaseOf(b, LocalDate.of(2026, 10, 31)))
        assertEquals(1, BudgetPeriod.phaseOf(b, wednesday))
        assertEquals(2, BudgetPeriod.phaseOf(b, LocalDate.of(2026, 12, 1)))
    }

    // ---------------- 上一期 ----------------

    @Test
    fun `每月循环的上一期是上个月`() {
        val (s, e) = BudgetPeriod.previousRangeOf(budget(BudgetPeriod.MONTHLY), wednesday)
        assertEquals(ms(2026, 10, 1), s)
        assertEquals(ms(2026, 11, 1), e)
    }

    @Test
    fun `每周循环的上一期是上一周`() {
        val (s, e) = BudgetPeriod.previousRangeOf(budget(BudgetPeriod.WEEKLY), wednesday)
        assertEquals(ms(2026, 11, 9), s)
        assertEquals(ms(2026, 11, 16), e)
    }

    // ---------------- 结转 ----------------

    @Test
    fun `上期没用完的部分结转进本期`() {
        val b = budget(BudgetPeriod.MONTHLY, carryOver = true, amountCents = 200000L)
        // 上期（10 月）只花了 1200 元
        val txns = listOf(
            txn(1, LocalDate.of(2026, 10, 10), 120000L),
            txn(2, LocalDate.of(2026, 11, 5), 999900L) // 本期的不影响结转
        )
        assertEquals(80000L, BudgetPeriod.carryOverCents(b, txns, emptySet(), wednesday))
    }

    @Test
    fun `上期超支不往下摊`() {
        val b = budget(BudgetPeriod.MONTHLY, carryOver = true, amountCents = 100000L)
        val txns = listOf(txn(1, LocalDate.of(2026, 10, 10), 150000L))
        assertEquals(0L, BudgetPeriod.carryOverCents(b, txns, emptySet(), wednesday))
    }

    @Test
    fun `没开结转时不结转`() {
        val b = budget(BudgetPeriod.MONTHLY, carryOver = false)
        val txns = listOf(txn(1, LocalDate.of(2026, 10, 10), 1000L))
        assertEquals(0L, BudgetPeriod.carryOverCents(b, txns, emptySet(), wednesday))
    }

    @Test
    fun `不循环预算不结转`() {
        val b = budget(BudgetPeriod.NONE, carryOver = true)
        val txns = listOf(txn(1, LocalDate.of(2026, 10, 10), 1000L))
        assertEquals(0L, BudgetPeriod.carryOverCents(b, txns, emptySet(), wednesday))
    }

    @Test
    fun `结转按预算绑定条件过滤`() {
        val b = budget(BudgetPeriod.MONTHLY, carryOver = true, amountCents = 100000L, categoryId = 7L)
        val txns = listOf(
            txn(1, LocalDate.of(2026, 10, 10), 30000L, categoryId = 7L),  // 算
            txn(2, LocalDate.of(2026, 10, 11), 50000L, categoryId = 8L)   // 不算
        )
        assertEquals(70000L, BudgetPeriod.carryOverCents(b, txns, emptySet(), wednesday))
    }

    // ---------------- 文案 ----------------

    @Test
    fun `循环预算的副标题写期号而不是日期段`() {
        assertEquals("11 月", BudgetPeriod.labelOf(budget(BudgetPeriod.MONTHLY), wednesday))
        assertEquals("11/16 那周", BudgetPeriod.labelOf(budget(BudgetPeriod.WEEKLY), wednesday))
        assertEquals("2026 年", BudgetPeriod.labelOf(budget(BudgetPeriod.YEARLY), wednesday))
    }

    @Test
    fun `不循环预算的副标题仍是日期段`() {
        assertEquals("2026-11-01 ~ 2026-11-30", BudgetPeriod.labelOf(budget(), wednesday))
    }

    @Test
    fun `标签表与常量对齐`() {
        assertEquals(4, BudgetPeriod.labels.size)
        assertEquals("不循环", BudgetPeriod.labels[BudgetPeriod.NONE])
        assertEquals("每月", BudgetPeriod.labels[BudgetPeriod.MONTHLY])
        assertEquals("每周", BudgetPeriod.labels[BudgetPeriod.WEEKLY])
        assertEquals("每年", BudgetPeriod.labels[BudgetPeriod.YEARLY])
    }
}
