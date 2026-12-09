package com.qingjizhang.app

import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.BalanceForecaster
import com.qingjizhang.app.data.EndMode
import com.qingjizhang.app.data.Freq
import com.qingjizhang.app.data.RecurringEngine
import com.qingjizhang.app.data.RecurringRule
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * 余额推演（v2.99.0 · 09 台账「余额推演图」）。
 *
 * 推演最容易出的错不是画得丑，是**算错钱**：把周期账单算两遍（日均里已经含了它）、
 * 把今天已经入账的钱再扣一次、或者把「不计入净资产」的账户算进来。
 * 这三条都钉在下面。
 */
class BalanceForecastTest {

    private val today = LocalDate.of(2026, 12, 9)
    private val now = DateFmt.toMillis(today.atTime(LocalTime.of(9, 0)))

    private fun account(id: Long, counted: Boolean = true) =
        Account(id = id, ledgerId = 1L, name = "账户$id", countInNetWorth = counted)

    private fun txn(
        date: LocalDate,
        cents: Long,
        type: TxnType = TxnType.EXPENSE,
        accountId: Long = 1L,
        ruleId: Long = 0L
    ) = Txn(
        ledgerId = 1L,
        accountId = accountId,
        type = type,
        amountCents = cents,
        dateMillis = DateFmt.toMillis(date.atTime(12, 0)),
        ruleId = ruleId
    )

    private fun rule(
        name: String = "Claude",
        type: TxnType = TxnType.EXPENSE,
        cents: Long = 200_00,
        accountId: Long = 1L,
        start: LocalDate = LocalDate.of(2026, 12, 10),
        freq: Freq = Freq.MONTHLY,
        lastGenerated: Long = 0L
    ) = RecurringRule(
        ledgerId = 1L,
        name = name,
        type = type,
        amountCents = cents,
        accountId = accountId,
        freq = freq,
        startMillis = DateFmt.toMillis(start.atTime(9, 0)),
        lastGeneratedMillis = lastGenerated
    )

    private fun build(
        startCents: Long = 1000_00,
        accounts: List<Account> = listOf(account(1L)),
        txns: List<Txn> = emptyList(),
        rules: List<RecurringRule> = emptyList(),
        threshold: Long = 0L
    ) = BalanceForecaster.build(today, startCents, accounts, txns, rules, now, threshold)

    // ---------------- 横轴 ----------------

    @Test
    fun `横轴从今天到本月最后一天`() {
        val f = build()
        assertEquals(today, f.start)
        assertEquals(LocalDate.of(2026, 12, 31), f.end)
        assertEquals(23, f.points.size)
        assertEquals(today, f.points.first().date)
        assertEquals(f.end, f.points.last().date)
    }

    @Test
    fun `没有流水也没有规则时曲线是平的`() {
        val f = build()
        assertEquals(0L, f.dailyNetCents)
        assertTrue(f.points.all { it.cents == 1000_00L })
        assertNull(f.breach)
    }

    // ---------------- 日均 ----------------

    @Test
    fun `日均只看手动记账 周期生成的流水不进日均`() {
        // 90 天里手动支出 900 元；另有 3 笔周期生成的 100 元
        val txns = List(90) { txn(today.minusDays(it.toLong()), 1_00) } +
            List(3) { txn(today.minusDays(it.toLong()), 100_00, ruleId = 7L) }
        val f = build(txns = txns)
        // 900 元 / 90 天 = 每天 1 元；周期那 300 元不算
        assertEquals(-1_00L, f.dailyNetCents)
    }

    @Test
    fun `日均向下取整 宁可估紧一点`() {
        // 9070 分 / 90 天 = 100.78 → 净变化是 -100.78，向下取整成 -101
        val txns = List(90) { txn(today.minusDays(it.toLong()), 1_00) } + txn(today, 70)
        val f = build(txns = txns)
        assertEquals(-101L, f.dailyNetCents)
    }

    @Test
    fun `窗口外的流水不参与日均`() {
        val f = build(txns = listOf(txn(today.minusDays(200), 900_00)))
        assertEquals(0L, f.dailyNetCents)
    }

    @Test
    fun `不计入净资产的账户流水不进日均`() {
        val f = build(
            accounts = listOf(account(1L), account(2L, counted = false)),
            txns = listOf(txn(today, 900_00, accountId = 2L))
        )
        assertEquals(0L, f.dailyNetCents)
    }

    @Test
    fun `收入算正 支出算负`() {
        val f = build(txns = listOf(txn(today, 300_00, type = TxnType.INCOME)))
        assertEquals(3_33L, f.dailyNetCents)
    }

    // ---------------- 周期账单 ----------------

    @Test
    fun `今天之后才扣 得到拐点`() {
        val f = build(startCents = 100_00, rules = listOf(rule(cents = 200_00)))
        assertEquals(1, f.events.size)
        assertEquals(LocalDate.of(2026, 12, 10), f.events.first().date)
        assertEquals(-200_00L, f.events.first().deltaCents)
        // 12/9 是 100 元，12/10 扣 200 元 → -100 元，跌破 0
        assertEquals(LocalDate.of(2026, 12, 10), f.breach?.date)
        assertEquals("Claude", f.breach?.eventName)
    }

    @Test
    fun `今天已经落过账的规则不再重复算`() {
        // lastGenerated 已经推到今天 09:00（等于 now），规则下一次是下个月
        val f = build(
            rules = listOf(rule(start = LocalDate.of(2026, 12, 9), lastGenerated = now))
        )
        assertTrue(f.events.isEmpty())
    }

    @Test
    fun `已经跌破阈值时拐点就是今天`() {
        val f = build(startCents = -50_00)
        assertEquals(today, f.breach?.date)
        assertNull(f.breach?.eventName)
    }

    @Test
    fun `不计入净资产的账户上的周期账单不影响推演`() {
        val f = build(
            accounts = listOf(account(1L), account(2L, counted = false)),
            rules = listOf(rule(accountId = 2L, cents = 900_00))
        )
        assertTrue(f.events.isEmpty())
        assertNull(f.breach)
    }

    @Test
    fun `互转两边都计入净资产时净值为 0`() {
        val f = build(
            rules = listOf(
                rule(
                    type = TxnType.TRANSFER,
                    cents = 500_00,
                    accountId = 1L
                ).copy(transferToAccountId = 2L)
            ),
            accounts = listOf(account(1L), account(2L))
        )
        assertTrue(f.events.isEmpty())
    }

    @Test
    fun `互转只有一边计入净资产时按单边算`() {
        val f = build(
            accounts = listOf(account(1L), account(2L, counted = false)),
            rules = listOf(
                rule(type = TxnType.TRANSFER, cents = 500_00, accountId = 1L)
                    .copy(transferToAccountId = 2L)
            )
        )
        assertEquals(1, f.events.size)
        assertEquals(-500_00L, f.events.first().deltaCents)
    }

    @Test
    fun `借贷不影响净资产`() {
        val f = build(rules = listOf(rule(type = TxnType.LEND_BORROW, cents = 900_00)))
        assertTrue(f.events.isEmpty())
    }

    @Test
    fun `阈值可配`() {
        // 起点 1000 元、阈值 1200 元 → 今天就已经低于阈值
        val f = build(startCents = 1000_00, threshold = 1200_00)
        assertEquals(today, f.breach?.date)
    }

    // ---------------- upcomingDates ----------------

    @Test
    fun `upcomingDates 只给区间内的期数`() {
        val r = rule(start = LocalDate.of(2026, 12, 1), freq = Freq.DAILY)
        val from = DateFmt.toMillis(LocalDate.of(2026, 12, 9))
        val until = DateFmt.toMillis(LocalDate.of(2026, 12, 12).plusDays(1)) - 1L
        val list = RecurringEngine.upcomingDates(r, from, until)
        assertEquals(4, list.size)
        assertEquals(LocalDate.of(2026, 12, 9), DateFmt.dateOf(list[0]))
        assertEquals(LocalDate.of(2026, 12, 12), DateFmt.dateOf(list[3]))
    }

    @Test
    fun `upcomingDates 尊重结束日期`() {
        val r = rule(
            start = LocalDate.of(2026, 12, 1),
            freq = Freq.DAILY
        ).copy(endMode = EndMode.UNTIL, endMillis = DateFmt.toMillis(LocalDate.of(2026, 12, 11)))
        val from = DateFmt.toMillis(LocalDate.of(2026, 12, 9))
        val until = DateFmt.toMillis(LocalDate.of(2026, 12, 31).plusDays(1)) - 1L
        // 12/9、12/10、12/11 三期；12/12 已经过了结束日
        assertEquals(3, RecurringEngine.upcomingDates(r, from, until).size)
    }

    @Test
    fun `upcomingDates 停用的规则返回空`() {
        val r = rule().copy(enabled = false)
        val from = DateFmt.toMillis(today)
        val until = DateFmt.toMillis(LocalDate.of(2026, 12, 31).plusDays(1)) - 1L
        assertTrue(RecurringEngine.upcomingDates(r, from, until).isEmpty())
    }
}
