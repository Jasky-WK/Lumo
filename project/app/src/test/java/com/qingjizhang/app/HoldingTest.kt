package com.qingjizhang.app

import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AccountBalance
import com.qingjizhang.app.data.AccountType
import com.qingjizhang.app.data.Holding
import com.qingjizhang.app.data.Repository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 投资理财持仓的单测（v2.76.0）。
 *
 * 只测纯逻辑：类型判定 + 余额合并口径 + 盈亏计算。
 * 数据库那条链由 MigrationTest 覆盖（v30 → v31 建表 + 补类型）。
 */
class HoldingTest {

    private fun acc(
        id: Long,
        type: String = AccountType.INVEST,
        initial: Long = 0L
    ) = Account(id = id, ledgerId = 1L, name = "账户$id", type = type, initialBalanceCents = initial)

    private fun holding(accountId: Long, value: Long, cost: Long = 0L) = Holding(
        ledgerId = 1L,
        accountId = accountId,
        name = "基金",
        valueCents = value,
        costCents = cost
    )

    // ---------------- 类型判定 ----------------

    @Test
    fun isInvest_recognizes_preset_and_custom_names() {
        assertTrue(AccountType.isInvest(AccountType.INVEST))
        // 用户可能自己改名，包含匹配要认
        assertTrue(AccountType.isInvest("理财账户"))
        assertTrue(AccountType.isInvest("投资账户"))
        // 别的类型不能被误判
        assertFalse(AccountType.isInvest(AccountType.BANK_CARD))
        assertFalse(AccountType.isInvest(AccountType.NETWORK))
        assertFalse(AccountType.isInvest(AccountType.LEND))
        assertFalse(AccountType.isInvest("信用卡"))
    }

    @Test
    fun presets_include_invest_at_the_end() {
        // 追加在末尾：不抢现有分组的位置，用户自己用账户排序调
        assertEquals(AccountType.INVEST, AccountType.presets.last())
        assertEquals(6, AccountType.presets.size)
    }

    // ---------------- 余额合并口径 ----------------

    @Test
    fun invest_account_balance_is_overridden_by_holding_value() {
        val base = listOf(AccountBalance(acc(1, AccountType.INVEST, initial = 100_00L), 100_00L))
        val out = Repository.applyHoldingValues(
            base,
            listOf(holding(1, 300_00L), holding(1, 200_00L))
        )
        // 有持仓就不再是初始余额，而是市值合计
        assertEquals(500_00L, out.single().balanceCents)
    }

    @Test
    fun invest_account_without_holding_falls_back_to_initial_balance() {
        val base = listOf(AccountBalance(acc(1, AccountType.INVEST, initial = 88_00L), 88_00L))
        val out = Repository.applyHoldingValues(base, emptyList())
        assertEquals(88_00L, out.single().balanceCents)
    }

    @Test
    fun normal_account_is_not_touched_even_with_stray_holdings() {
        val base = listOf(AccountBalance(acc(2, AccountType.BANK_CARD, initial = 1000_00L), 1000_00L))
        val out = Repository.applyHoldingValues(base, listOf(holding(2, 999_00L)))
        // 银行卡的余额永远只由初始余额 + 流水决定
        assertEquals(1000_00L, out.single().balanceCents)
    }

    @Test
    fun zero_value_holding_still_counts_as_present() {
        val base = listOf(AccountBalance(acc(1, AccountType.INVEST, initial = 500_00L), 500_00L))
        val out = Repository.applyHoldingValues(base, listOf(holding(1, 0L)))
        // 用户把市值清成 0 是明确意图，不能回落成初始余额
        assertEquals(0L, out.single().balanceCents)
    }

    // ---------------- 盈亏 ----------------

    @Test
    fun profit_is_value_minus_cost() {
        assertEquals(120_00L, holding(1, value = 1000_00L, cost = 880_00L).profitCents)
        assertEquals(-30_00L, holding(1, value = 970_00L, cost = 1000_00L).profitCents)
        assertEquals(0L, holding(1, value = 500_00L, cost = 500_00L).profitCents)
    }

    @Test
    fun profit_ratio_guards_zero_cost() {
        // 成本为 0 时不除零，收益率给 0
        assertEquals(0f, holding(1, value = 500_00L, cost = 0L).profitRatio, 0.0001f)
        assertEquals(0.1f, holding(1, value = 1100_00L, cost = 1000_00L).profitRatio, 0.0001f)
    }
}
