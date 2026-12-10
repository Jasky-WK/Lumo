package com.qingjizhang.app

import com.qingjizhang.app.data.RecurringPrice
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 周期账单变价（v3.0.1-beta1）。
 *
 * 不建表、从流水反推，所以这里的边界特别重要：
 * 软删的不能算、只有一笔不能算、变两次只报最近一次。
 */
class RecurringPriceTest {

    private fun txn(
        ruleId: Long,
        cents: Long,
        day: Long,
        deleted: Long = 0L,
        refund: Long = 0L
    ) = Txn(
        ledgerId = 1L,
        accountId = 2L,
        type = TxnType.EXPENSE,
        amountCents = cents,
        dateMillis = day,
        ruleId = ruleId,
        refundCents = refund,
        deletedAt = deleted
    )

    @Test
    fun `金额一直没变就没有变价`() {
        val txns = listOf(
            txn(7L, 6800, 3000),
            txn(7L, 6800, 2000),
            txn(7L, 6800, 1000)
        )
        assertNull(RecurringPrice.latest(7L, txns))
    }

    @Test
    fun `只有一笔也算不出变价`() {
        assertNull(RecurringPrice.latest(7L, listOf(txn(7L, 6800, 1000))))
    }

    @Test
    fun `变一次能报出前后金额和生效时间`() {
        val txns = listOf(
            txn(7L, 7800, 3000),
            txn(7L, 7800, 2000),   // ← 新价格从这笔开始
            txn(7L, 6800, 1000)
        )
        val c = RecurringPrice.latest(7L, txns)!!
        assertEquals(6800L, c.oldCents)
        assertEquals(7800L, c.newCents)
        assertEquals(2000L, c.atMillis)
        assertEquals(1000L, c.deltaCents)
        assertTrue(c.isUp)
    }

    @Test
    fun `变两次只报最近一次`() {
        val txns = listOf(
            txn(7L, 9800, 4000),
            txn(7L, 7800, 3000),
            txn(7L, 7800, 2000),
            txn(7L, 6800, 1000)
        )
        val c = RecurringPrice.latest(7L, txns)!!
        assertEquals(7800L, c.oldCents)
        assertEquals(9800L, c.newCents)
        assertEquals(4000L, c.atMillis)
    }

    @Test
    fun `软删的那笔不参与判断`() {
        // 最新一笔被删了，剩下 7800 / 6800 → 仍能算出一次变价
        val txns = listOf(
            txn(7L, 9800, 4000, deleted = 123L),
            txn(7L, 7800, 3000),
            txn(7L, 6800, 1000)
        )
        val c = RecurringPrice.latest(7L, txns)!!
        assertEquals(6800L, c.oldCents)
        assertEquals(7800L, c.newCents)
    }

    @Test
    fun `降价时 isUp 为假`() {
        val txns = listOf(txn(7L, 5800, 3000), txn(7L, 6800, 1000))
        val c = RecurringPrice.latest(7L, txns)!!
        assertTrue(!c.isUp)
        assertEquals(-1000L, c.deltaCents)
    }

    @Test
    fun `实计口径按退款后的金额比`() {
        // 原价都是 6800，但最新那笔退了 1000 → 实计 5800，算一次变价
        val txns = listOf(
            txn(7L, 6800, 3000, refund = 1000),
            txn(7L, 6800, 1000)
        )
        val c = RecurringPrice.latest(7L, txns)!!
        assertEquals(6800L, c.oldCents)
        assertEquals(5800L, c.newCents)
    }

    @Test
    fun `ruleId 为 0 时直接返回空`() {
        assertNull(RecurringPrice.latest(0L, listOf(txn(0L, 100, 1), txn(0L, 200, 2))))
    }

    @Test
    fun `整本账本一次算出多条规则的变价`() {
        val txns = listOf(
            txn(7L, 7800, 3000), txn(7L, 6800, 1000),
            txn(9L, 2500, 3000), txn(9L, 2000, 1000),
            txn(11L, 500, 3000), txn(11L, 500, 1000)   // 没变价，不该出现
        )
        val map = RecurringPrice.latestByRule(txns)
        assertEquals(setOf(7L, 9L), map.keys)
        assertEquals(7800L, map[7L]!!.newCents)
        assertEquals(2500L, map[9L]!!.newCents)
    }
}
