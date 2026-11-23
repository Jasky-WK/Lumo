package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AccountType
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.Holding
import com.qingjizhang.app.data.InvestLogic
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 投资理财持仓的单测（v2.76.0 建立 / v2.76.1 改口径）。
 *
 * 只测纯逻辑：类型判定 + 资金分配口径（余额、已分配、未分配、提醒）+ 盈亏计算。
 * 数据库那条链由 MigrationTest 覆盖（v30 → v31 建表 + 补类型）。
 *
 * ⚠️ 两条不能破的红线：
 * 1. 余额只认「初始余额 + 流水」，**持仓不参与**（v2.76.0 覆盖余额导致转账进来的钱消失）；
 * 2. 类型判定只认 `投资理财` 这四个字，**不能按名字模糊匹配**
 *    （老用户的「理财」「理财-基金」自定义类型会被误判，账单全看不到）。
 *
 * [Repository.balancesOf] 是纯函数，但仍然挂在 Repository 上，所以这里开一个
 * 内存库只为拿到实例，不往里写任何数据。
 */
@RunWith(RobolectricTestRunner::class)
class HoldingTest {

    private val repo: Repository by lazy {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Repository(
            Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        )
    }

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

    private fun transferIn(fromId: Long, toId: Long, cents: Long) = Txn(
        ledgerId = 1L,
        accountId = fromId,
        transferToAccountId = toId,
        type = TxnType.TRANSFER,
        amountCents = cents,
        dateMillis = 1_700_000_000_000L
    )

    // ---------------- 类型判定 ----------------

    @Test
    fun isInvest_only_accepts_the_exact_preset_name() {
        assertTrue(AccountType.isInvest(AccountType.INVEST))
        assertTrue(AccountType.isInvest(" 投资理财 ")) // 用户改名时多打空格
        // 别的类型不能被误判，尤其是老用户的自定义类型
        assertFalse(AccountType.isInvest(AccountType.BANK_CARD))
        assertFalse(AccountType.isInvest(AccountType.NETWORK))
        assertFalse(AccountType.isInvest(AccountType.LEND))
        assertFalse(AccountType.isInvest("信用卡"))
    }

    /** 回归：老用户把钱放在自定义类型「理财」「理财-基金」里，不能被新功能吞掉 */
    @Test
    fun isInvest_does_not_swallow_legacy_custom_types() {
        assertFalse(AccountType.isInvest("理财"))
        assertFalse(AccountType.isInvest("理财-基金"))
        assertFalse(AccountType.isInvest("投资"))
        assertFalse(AccountType.isInvest("基金理财"))
    }

    @Test
    fun presets_include_invest_at_the_end() {
        // 追加在末尾：不抢现有分组的位置，用户自己用账户排序调
        assertEquals(AccountType.INVEST, AccountType.presets.last())
        assertEquals(6, AccountType.presets.size)
    }

    // ---------------- 余额口径（持仓不参与） ----------------

    /** 回归 v2.76.0 的 bug：从银行卡转 7.8w 进理财账户，余额必须到账 */
    @Test
    fun transfer_into_invest_account_lands_in_balance() {
        val accounts = listOf(
            acc(1, AccountType.BANK_CARD, initial = 100_000_00L),
            acc(2, AccountType.INVEST, initial = 0L)
        )
        val out = repo.balancesOf(accounts, listOf(transferIn(1, 2, 78_000_00L)))
        assertEquals(22_000_00L, out.first { it.account.id == 1L }.balanceCents)
        assertEquals(78_000_00L, out.first { it.account.id == 2L }.balanceCents)
    }

    /** 持仓只影响「市值」，不参与余额 —— 这也是老账户余额不被抹平的原因 */
    @Test
    fun holding_value_never_touches_balance() {
        val balance = repo.balanceOf(acc(1, initial = 78_000_00L), emptyList())
        assertEquals(78_000_00L, balance)
        val holdings = listOf(holding(1, 50_000_00L), holding(1, 10_000_00L))
        assertEquals(60_000_00L, InvestLogic.allocatedCents(holdings))
        // v2.78.0：账户 = 现金 + 市值。现金就是余额，总资产把两块加起来
        assertEquals(78_000_00L, InvestLogic.cashCents(balance))
        assertEquals(138_000_00L, InvestLogic.totalCents(balance, InvestLogic.allocatedCents(holdings)))
        // 余额算了两遍也不受持仓影响
        assertEquals(78_000_00L, balance)
    }

    // ---------------- 现金 / 总资产口径 ----------------

    @Test
    fun total_is_cash_plus_value() {
        assertEquals(128_000_00L, InvestLogic.totalCents(78_000_00L, 50_000_00L))
        // 市值涨过现金也照加：168000 = 78000 现金 + 90000 市值
        assertEquals(168_000_00L, InvestLogic.totalCents(78_000_00L, 90_000_00L))
        // 没有持仓时总资产就等于现金（老账户只转钱不买产品的情况）
        assertEquals(78_000_00L, InvestLogic.totalCents(78_000_00L, 0L))
    }

    @Test
    fun idle_cash_ignores_overdraft() {
        assertEquals(78_000_00L, InvestLogic.idleCashCents(78_000_00L))
        assertEquals(0L, InvestLogic.idleCashCents(0L))
        // 透支买入：不提醒，也不显示负数闲钱
        assertEquals(0L, InvestLogic.idleCashCents(-5_000_00L))
    }

    @Test
    fun allocated_groups_by_account() {
        val map = InvestLogic.allocatedByAccount(
            listOf(holding(1, 100_00L), holding(1, 50_00L), holding(2, 7_00L))
        )
        assertEquals(150_00L, map.getValue(1L))
        assertEquals(7_00L, map.getValue(2L))
        assertEquals(null, map[3L])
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
