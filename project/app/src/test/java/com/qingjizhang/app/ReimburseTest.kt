package com.qingjizhang.app

import com.qingjizhang.app.data.Direction
import com.qingjizhang.app.data.ReimburseLogic
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 报销口径（v2.69.0）。
 *
 * 报销里最容易错的是两处一分钱级的算术：
 * 1. **可报额度**：实计金额减已报，填过「报销 / 退款」的部分不能再报一次；
 * 2. **按比例分摊**：总额必须一分不多一分不少地摊完，且任一条不超自己的额度。
 * 这两处错一分，用户对账时就会怀疑整个账本。
 */
class ReimburseTest {

    private fun expense(
        amount: Long,
        refund: Long = 0L,
        discount: Long = 0L,
        fee: Long = 0L,
        reimbursed: Long = 0L
    ) = Txn(
        ledgerId = 1,
        accountId = 1,
        type = TxnType.EXPENSE,
        direction = Direction.NONE,
        amountCents = amount,
        dateMillis = 0L,
        refundCents = refund,
        discountCents = discount,
        feeCents = fee,
        reimbursedCents = reimbursed
    )

    @Test
    fun reimburseable_excludesRefundDiscountAndAlreadyReported() {
        // 100 元，当场退了 20、优惠 5、手续费 1 → 实计 76
        assertEquals(7600L, Repository.reimburseableCents(expense(10000, refund = 2000, discount = 500, fee = 100)))
        // 报了 3000，剩 4600
        assertEquals(4600L, Repository.reimburseableCents(expense(10000, refund = 2000, discount = 500, fee = 100, reimbursed = 3000)))
        // 报满了就是 0，不会变负数
        assertEquals(0L, Repository.reimburseableCents(expense(10000, reimbursed = 12000)))
    }

    @Test
    fun reimburseable_onlyCountsExpense() {
        val income = expense(10000).copy(type = TxnType.INCOME)
        assertEquals(0L, Repository.reimburseableCents(income))
        val transfer = expense(10000).copy(type = TxnType.TRANSFER)
        assertEquals(0L, Repository.reimburseableCents(transfer))
    }

    @Test
    fun allocate_keepsTotalExact() {
        val rooms = listOf(3333L, 3333L, 3334L)
        val out = ReimburseLogic.allocate(10000L, rooms)
        assertEquals(10000L, out.sum())
        assertTrue(out.all { it >= 0L })
    }

    @Test
    fun allocate_neverExceedsEachRoom() {
        val rooms = listOf(1000L, 2000L, 3000L)
        val out = ReimburseLogic.allocate(6000L, rooms)
        rooms.indices.forEach { i ->
            assertTrue("第 $i 条摊到 ${out[i]}，超过额度 ${rooms[i]}", out[i] <= rooms[i])
        }
        assertEquals(6000L, out.sum())
    }

    @Test
    fun allocate_capsAtRoomSum() {
        // 只想报 100 元，但可报总额只有 60 元：最多摊 60
        val out = ReimburseLogic.allocate(10000L, listOf(2000L, 4000L))
        assertEquals(6000L, out.sum())
        assertEquals(listOf(2000L, 4000L), out)
    }

    @Test
    fun allocate_remainderGoesToLargestRoom() {
        // 101 分按 3333:3333:3334 摊：先各取 33，剩 2 分按「余量最大」补
        // （第三条额度最大 → 先得 1 分；补完三条余量都是 3300 → 回到第一条）
        val out = ReimburseLogic.allocate(101L, listOf(3333L, 3333L, 3334L))
        assertEquals(listOf(34L, 33L, 34L), out)
        assertEquals(101L, out.sum())
    }

    @Test
    fun allocate_isDeterministic() {
        val a = ReimburseLogic.allocate(7777L, listOf(1111L, 2222L, 3333L, 4444L))
        val b = ReimburseLogic.allocate(7777L, listOf(1111L, 2222L, 3333L, 4444L))
        assertEquals(a, b)
        assertEquals(7777L, a.sum())
    }

    @Test
    fun allocate_handlesEmptyAndZero() {
        assertTrue(ReimburseLogic.allocate(1000L, emptyList()).isEmpty())
        assertEquals(listOf(0L, 0L), ReimburseLogic.allocate(1000L, listOf(0L, 0L)))
        assertEquals(listOf(0L, 0L), ReimburseLogic.allocate(0L, listOf(100L, 200L)))
    }

    @Test
    fun clamp_keepsAmountInsideRoom() {
        assertEquals(500L, ReimburseLogic.clamp(900L, 500L))
        assertEquals(0L, ReimburseLogic.clamp(-1L, 500L))
        assertEquals(300L, ReimburseLogic.clamp(300L, 500L))
        assertEquals(0L, ReimburseLogic.clamp(300L, -5L))
    }

    @Test
    fun total_sumsAmounts() {
        assertEquals(600L, ReimburseLogic.total(listOf(100L, 500L)))
        assertEquals(0L, ReimburseLogic.total(emptyList()))
    }
}
