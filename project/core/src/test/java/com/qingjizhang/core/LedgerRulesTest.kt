package com.qingjizhang.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 账务口径单一真源的守卫测试：三处重复实现统一后仍保持原有行为 */
class LedgerRulesTest {

    @Test
    fun effectiveCents_incomeExpense_appliesRefundDiscountFee() {
        // 100.00 - 10.00 退款 - 5.00 优惠 + 2.00 手续费 = 87.00
        assertEquals(8700L, LedgerRules.effectiveCents(true, 10000L, 1000L, 500L, 200L))
    }

    @Test
    fun effectiveCents_neverNegative() {
        assertEquals(0L, LedgerRules.effectiveCents(true, 1000L, 1500L, 0L, 0L))
    }

    @Test
    fun effectiveCents_transferUsesOriginalAmount() {
        // 关键回归：HouseInsight 旧实现漏了这一支，互转 / 借贷会错误套用退款优惠
        assertEquals(10000L, LedgerRules.effectiveCents(false, 10000L, 1000L, 500L, 200L))
        assertEquals(10000L, LedgerRules.effectiveCents(false, 10000L, 0L, 0L, 0L))
    }

    @Test
    fun countsRules() {
        assertTrue(LedgerRules.affectsIncomeExpense(true, false))
        assertTrue(LedgerRules.affectsIncomeExpense(false, true))
        assertFalse(LedgerRules.affectsIncomeExpense(false, false))

        assertTrue(LedgerRules.countsInStats(true, false, excludeFromStats = false))
        assertFalse(LedgerRules.countsInStats(true, false, excludeFromStats = true))
        assertFalse(LedgerRules.countsInStats(false, false, excludeFromStats = false))

        assertTrue(LedgerRules.countsInBudget(true, excludeFromBudget = false))
        assertFalse(LedgerRules.countsInBudget(true, excludeFromBudget = true))
        assertFalse(LedgerRules.countsInBudget(false, excludeFromBudget = false))
    }

    @Test
    fun hints() {
        assertTrue(LedgerRules.hasRefund(1L))
        assertFalse(LedgerRules.hasRefund(0L))
        assertTrue(LedgerRules.hasFeeOrDiscount(0L, 1L))
        assertTrue(LedgerRules.hasFeeOrDiscount(1L, 0L))
        assertFalse(LedgerRules.hasFeeOrDiscount(0L, 0L))
    }
}
