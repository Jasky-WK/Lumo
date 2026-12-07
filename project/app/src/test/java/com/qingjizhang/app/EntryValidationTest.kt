package com.qingjizhang.app

import com.qingjizhang.app.data.EntryValidation
import com.qingjizhang.app.data.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 记一笔的保存校验（v2.29.0）。
 *
 * 这些断言看着琐碎，但它们锁住的是「用户看到的第一句话」——
 * 以前是一句「请先填写金额并选择账户」，现在每种情况各有说法，
 * 顺序（先金额、再账户、最后第二账户）也不该随手改。
 */
class EntryValidationTest {

    @Test
    fun 金额为零时先提示金额() {
        val msg = EntryValidation.error(
            type = TxnType.EXPENSE, amountCents = 0L,
            accountId = 0L, toAccountId = 0L, loanAccountId = 0L
        )
        assertEquals("请先填写金额", msg)
    }

    @Test
    fun 金额为零优先于账户未选() {
        // 两个都没填时，先说金额 —— 金额是用户正在输入的东西
        assertEquals(
            "请先填写金额",
            EntryValidation.error(TxnType.EXPENSE, 0L, 0L, 0L, 0L)
        )
    }

    @Test
    fun 金额有值但没选账户() {
        assertEquals(
            "请选择账户",
            EntryValidation.error(TxnType.EXPENSE, 12_00L, 0L, 0L, 0L)
        )
    }

    @Test
    fun 收支类型填齐就能存() {
        assertNull(EntryValidation.error(TxnType.EXPENSE, 12_00L, 1L, 0L, 0L))
        assertNull(EntryValidation.error(TxnType.INCOME, 12_00L, 1L, 0L, 0L))
    }

    @Test
    fun 收支类型不校验转入与借贷账户() {
        // 即便调用方把 toAccountId / loanAccountId 传成 0，收支也不该被拦
        assertTrue(EntryValidation.ok(TxnType.INCOME, 5_00L, 2L, 0L, 0L))
    }

    @Test
    fun 互转没选转入账户() {
        assertEquals(
            "请选择转入账户",
            EntryValidation.error(TxnType.TRANSFER, 12_00L, 1L, 0L, 0L)
        )
    }

    @Test
    fun 互转转出转入不能同一个() {
        assertEquals(
            "转出和转入不能是同一个账户",
            EntryValidation.error(TxnType.TRANSFER, 12_00L, 1L, 1L, 0L)
        )
    }

    @Test
    fun 互转填齐就能存() {
        assertNull(EntryValidation.error(TxnType.TRANSFER, 12_00L, 1L, 2L, 0L))
    }

    @Test
    fun 借贷没选借贷账户() {
        assertEquals(
            "请选择借贷账户",
            EntryValidation.error(TxnType.LEND_BORROW, 12_00L, 1L, 0L, 0L)
        )
    }

    @Test
    fun 借贷两个账户不能相同() {
        assertEquals(
            "资金账户和借贷账户不能是同一个",
            EntryValidation.error(TxnType.LEND_BORROW, 12_00L, 1L, 0L, 1L)
        )
    }

    @Test
    fun 借贷填齐就能存() {
        assertNull(EntryValidation.error(TxnType.LEND_BORROW, 12_00L, 1L, 0L, 3L))
    }

    @Test
    fun 每种类型都有一条可读提示而不是空字符串() {
        val cases = listOf(
            EntryValidation.error(TxnType.EXPENSE, 0L, 0L, 0L, 0L),
            EntryValidation.error(TxnType.EXPENSE, 1L, 0L, 0L, 0L),
            EntryValidation.error(TxnType.TRANSFER, 1L, 1L, 0L, 0L),
            EntryValidation.error(TxnType.TRANSFER, 1L, 1L, 1L, 0L),
            EntryValidation.error(TxnType.LEND_BORROW, 1L, 1L, 0L, 0L),
            EntryValidation.error(TxnType.LEND_BORROW, 1L, 1L, 0L, 1L)
        )
        cases.forEach {
            assertNotNull(it)
            assertTrue("提示不能是空白", it!!.isNotBlank())
        }
    }

    // ---------------- v2.86.1：退款 + 优惠不能超过金额 ----------------

    @Test
    fun 退款与优惠之和超过金额要拦下() {
        // 账单 100、退款 80、优惠 80：两项各自都没超，加起来 160 超了。
        // 以前会静默落库成 0 元账单，退款列还写着 80，对账永远对不上。
        assertEquals(
            "退款和优惠加起来不能超过账单金额",
            EntryValidation.error(TxnType.EXPENSE, 100_00L, 1L, 0L, 0L, refundCents = 80_00L, discountCents = 80_00L)
        )
    }

    @Test
    fun 退款与优惠之和正好等于金额可以存() {
        // 实计 0 元是合法的（全额退款），不该拦
        assertNull(
            EntryValidation.error(TxnType.EXPENSE, 100_00L, 1L, 0L, 0L, refundCents = 60_00L, discountCents = 40_00L)
        )
    }

    @Test
    fun 退款优惠校验不影响其它类型() {
        // 互转 / 借贷没有退款优惠字段，传 0 时行为不变
        assertNull(EntryValidation.error(TxnType.TRANSFER, 100_00L, 1L, 2L, 0L))
    }
}
