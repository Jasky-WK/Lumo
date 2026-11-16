package com.qingjizhang.app

import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.CreditCard
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/**
 * 信用卡摘要的口径测试（v2.41.0 · §4.2）。
 *
 * 三个坑各一个用例：账单日跨月、还款日夹取、账单日与还款日互不干扰。
 * 这些在真机上几乎无法验证（要等到特定日期），只能靠固定 today 的单测钉住。
 */
class CreditCardTest {

    private val today = LocalDate.of(2026, 11, 3)

    private fun account(
        statementDay: Int = 5,
        dueDay: Int = 25,
        limit: Long = 0L,
        type: String = "信用卡"
    ) = Account(
        id = 1L,
        ledgerId = 1L,
        name = "招行",
        type = type,
        creditStatementDay = statementDay,
        creditDueDay = dueDay,
        creditLimitCents = limit
    )

    private fun ms(y: Int, m: Int, d: Int): Long = DateFmt.toMillis(LocalDate.of(y, m, d))

    private fun txn(id: Long, dateMillis: Long, cents: Long, type: TxnType = TxnType.EXPENSE) = Txn(
        id = id,
        ledgerId = 1L,
        accountId = 1L,
        type = type,
        amountCents = cents,
        dateMillis = dateMillis
    )

    @Test
    fun `账单日还没到时应取上月那个账单日`() {
        // 今天 11/3，账单日 5 号 → 最近一个账单日是 10/5，不是 11/5
        assertEquals(LocalDate.of(2026, 10, 5), CreditCard.lastStatementDay(today, 5))
    }

    @Test
    fun `账单日当天与之后都取本月的账单日`() {
        // 账单日是固定的「几号」，不是「往后推一期」：过了 5 号，最近一个账单日仍是本月 5 号
        assertEquals(LocalDate.of(2026, 11, 5), CreditCard.lastStatementDay(LocalDate.of(2026, 11, 5), 5))
        assertEquals(LocalDate.of(2026, 11, 5), CreditCard.lastStatementDay(LocalDate.of(2026, 11, 6), 5))
    }

    @Test
    fun `账单日超出 28 时按 28 处理`() {
        assertEquals(LocalDate.of(2026, 10, 28), CreditCard.lastStatementDay(today, 31))
    }

    @Test
    fun `还款日当天返回今天`() {
        assertEquals(LocalDate.of(2026, 11, 25), CreditCard.nextDueDay(today, 25))
    }

    @Test
    fun `还款日已过时跳到下个月`() {
        assertEquals(LocalDate.of(2026, 12, 25), CreditCard.nextDueDay(LocalDate.of(2026, 11, 26), 25))
    }

    @Test
    fun `还款日 31 号在 2 月夹取到月末`() {
        // 2026 不是闰年，2 月 28 天
        assertEquals(LocalDate.of(2026, 2, 28), CreditCard.nextDueDay(LocalDate.of(2026, 2, 10), 31))
        // 2028 是闰年
        assertEquals(LocalDate.of(2028, 2, 29), CreditCard.nextDueDay(LocalDate.of(2028, 2, 10), 31))
    }

    @Test
    fun `不是信用卡时不给摘要`() {
        val txns = listOf(txn(1, ms(2026, 10, 1), 10000))
        assertNull(CreditCard.summary(account(type = "储蓄卡"), txns, today))
    }

    @Test
    fun `没设账单日时不给摘要`() {
        val txns = listOf(txn(1, ms(2026, 10, 1), 10000))
        assertNull(CreditCard.summary(account(statementDay = 0), txns, today))
    }

    @Test
    fun `已出账与未出账按账单日切开`() {
        val txns = listOf(
            txn(1, ms(2026, 9, 5), 1000),      // 上一个账单日当天 → 算上一期，不算本期
            txn(2, ms(2026, 9, 6), 20000),     // 本期第一天的第一笔
            txn(3, ms(2026, 10, 5), 30000),    // 本期账单日当天 → 算本期
            txn(4, ms(2026, 10, 6), 40000),    // 下一期，未出账
            txn(5, ms(2026, 11, 3), 5000)      // 今天，未出账
        )
        val s = CreditCard.summary(account(), txns, today)!!
        // 本期账单 = 9/6 + 10/5 = 500 元
        assertEquals(50000L, s.statementCents)
        // 未出账 = 10/6 + 11/3 = 450 元
        assertEquals(45000L, s.pendingCents)
        assertEquals(LocalDate.of(2026, 9, 6), s.statementStart)
        assertEquals(LocalDate.of(2026, 10, 6), s.statementEnd)
    }

    @Test
    fun `收入与退款冲减应还金额`() {
        val txns = listOf(
            txn(1, ms(2026, 9, 10), 10000),
            txn(2, ms(2026, 9, 12), 3000, TxnType.INCOME),
            txn(3, ms(2026, 9, 15), 2000).copy(refundCents = 500)
        )
        val s = CreditCard.summary(account(), txns, today)!!
        // 100 + (-30) + 15 = 85 元
        assertEquals(8500L, s.statementCents)
    }

    @Test
    fun `可用额度扣掉已出账与未出账`() {
        val txns = listOf(
            txn(1, ms(2026, 9, 10), 100000),
            txn(2, ms(2026, 10, 10), 50000)
        )
        val s = CreditCard.summary(account(limit = 1000000L), txns, today)!!
        assertEquals(850000L, s.availableCents)
    }

    @Test
    fun `没设额度时可用额度为 null 而不是 0`() {
        val txns = listOf(txn(1, ms(2026, 9, 10), 10000))
        val s = CreditCard.summary(account(limit = 0L), txns, today)!!
        assertNull(s.availableCents)
    }

    @Test
    fun `距还款日按天算`() {
        val txns = listOf(txn(1, ms(2026, 9, 10), 10000))
        val s = CreditCard.summary(account(dueDay = 25), txns, today)!!
        // 11/3 → 11/25 = 22 天
        assertEquals(22, s.daysToDue)
        assertEquals(LocalDate.of(2026, 11, 25), s.dueDate)
    }

    @Test
    fun `没设还款日时不给天数`() {
        val txns = listOf(txn(1, ms(2026, 9, 10), 10000))
        val s = CreditCard.summary(account(dueDay = 0), txns, today)!!
        assertNull(s.dueDate)
        assertNull(s.daysToDue)
    }
}
