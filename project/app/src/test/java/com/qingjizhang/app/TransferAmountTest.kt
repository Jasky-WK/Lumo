package com.qingjizhang.app

import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 互转两边不等额（v2.43.0 · §3.3 跨行手续费）。
 *
 * 这块动的是**余额**，算错不会报错、只会静默对不上账，所以规则在这里钉死：
 * 1. `toAmountCents = 0`（老账单 / 没填）→ 到账 = 转出，与升级前一模一样；
 * 2. 填了到账金额 → 转出账户按**转出**扣、转入账户按**到账**加；
 * 3. 差额**不进收支**（`countsInStats` 仍为 false，`effectiveCents` 仍等于转出金额），
 *    只有「两个账户的余额变化之和」等于 −差额，这正是手续费 / 汇损该有的表现。
 */
class TransferAmountTest {

    private fun transfer(
        from: Long = 1L,
        to: Long = 2L,
        amountCents: Long = 100_000L,
        toAmountCents: Long = 0L
    ) = Txn(
        id = 1L,
        ledgerId = 1L,
        accountId = from,
        transferToAccountId = to,
        type = TxnType.TRANSFER,
        amountCents = amountCents,
        toAmountCents = toAmountCents,
        dateMillis = 1_800_000_000_000L
    )

    @Test
    fun `没填到账金额时与升级前一致`() {
        val t = transfer()
        assertEquals(100_000L, Repository.transferInCents(t))
        val delta = Repository.accountDeltas(listOf(t))
        assertEquals(-100_000L, delta[1L])
        assertEquals(100_000L, delta[2L])
    }

    @Test
    fun `到账金额等于转出时按等额处理`() {
        // 面板不会存这种数据，但脏数据 / 手改备份都可能出现，必须仍然等额
        val t = transfer(toAmountCents = 100_000L)
        assertEquals(100_000L, Repository.transferInCents(t))
        val delta = Repository.accountDeltas(listOf(t))
        assertEquals(-100_000L, delta[1L])
        assertEquals(100_000L, delta[2L])
    }

    @Test
    fun `跨行手续费只让转入侧少一点`() {
        val t = transfer(amountCents = 100_000L, toAmountCents = 99_800L)
        val delta = Repository.accountDeltas(listOf(t))
        assertEquals("转出账户扣满额", -100_000L, delta[1L])
        assertEquals("转入账户按实际到账加", 99_800L, delta[2L])
        // 两个账户的变化之和 = −差额（2 元去哪了？手续费，资产确实少了）
        assertEquals(-200L, (delta[1L] ?: 0L) + (delta[2L] ?: 0L))
    }

    @Test
    fun `差额不改变收支口径`() {
        val t = transfer(amountCents = 100_000L, toAmountCents = 99_800L)
        assertFalse("互转从来不计收支", Repository.countsInStats(t))
        assertEquals("实计金额仍是转出金额，不因为差额变小", 100_000L, Repository.effectiveCents(t))
        assertFalse(Repository.affectsIncomeExpense(t))
    }

    @Test
    fun `多笔互转叠加后余额仍然可加`() {
        val a = transfer(amountCents = 100_000L, toAmountCents = 99_800L)
        val b = transfer(amountCents = 50_000L, toAmountCents = 49_900L)
        val delta = Repository.accountDeltas(listOf(a, b))
        assertEquals(-150_000L, delta[1L])
        assertEquals(149_700L, delta[2L])
        assertEquals(-300L, (delta[1L] ?: 0L) + (delta[2L] ?: 0L))
    }

    @Test
    fun `借贷与收支不受新字段影响`() {
        val expense = Txn(
            id = 2L, ledgerId = 1L, accountId = 1L, type = TxnType.EXPENSE,
            amountCents = 3_000L, toAmountCents = 999_999L, dateMillis = 1_800_000_000_000L
        )
        // 支出就算带了脏的 toAmountCents，也要按 effectiveCents 扣，不能按到账金额
        assertEquals(-3_000L, Repository.accountDeltas(listOf(expense))[1L])
        assertTrue(Repository.countsInStats(expense))
    }
}
