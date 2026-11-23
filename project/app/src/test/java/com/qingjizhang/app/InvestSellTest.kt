package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AccountType
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.Holding
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.TxnType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 卖出与分红的单测（v2.76.2）。
 *
 * 这两个动作会写流水，所以走真实内存库（Robolectric + Room in-memory），
 * 断言三件事：**持仓缩水是否按比例**、**余额净效果**、**写了几笔什么类型的流水**。
 *
 * 口径（`Repository.sellHolding`）：
 * - 落袋差额 = 到账 − 卖出部分的成本；赚了记「投资收益」收入（计收支），
 *   亏了记「投资亏损」支出但 `excludeFromStats`（不污染预算）；
 * - 到账金额走互转，理财账户 → 目标账户；
 * - 余额净效果 = −卖出部分的成本（本金离场，浮盈浮亏不虚增余额）。
 */
@RunWith(RobolectricTestRunner::class)
class InvestSellTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: Repository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = Repository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun seed(): Triple<Long, Long, Long> {
        val ledgerId = db.ledgerDao().insert(Ledger(name = "测试账本"))
        val investId = repo.addAccount(
            Account(
                ledgerId = ledgerId,
                name = "天天基金",
                type = AccountType.INVEST,
                initialBalanceCents = 10_000_00L
            )
        )
        val bankId = repo.addAccount(
            Account(ledgerId = ledgerId, name = "工资卡", type = AccountType.BANK_CARD)
        )
        return Triple(ledgerId, investId, bankId)
    }

    private suspend fun addHolding(
        ledgerId: Long,
        accountId: Long,
        value: Long,
        cost: Long,
        units: Double = 1000.0,
        netValue: Double = 0.0
    ): Holding {
        val draft = Holding(
            ledgerId = ledgerId,
            accountId = accountId,
            name = "易方达蓝筹",
            units = units,
            costCents = cost,
            netValue = netValue,
            valueCents = value
        )
        val id = repo.addHolding(draft)
        return draft.copy(id = id)
    }

    // ---------------- 卖出 ----------------

    @Test
    fun 部分卖出_按比例缩水且落袋收益进收入() = runBlocking {
        val (ledgerId, investId, bankId) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L)

        // 卖一半：到账 6000
        val ok = repo.sellHolding(h, 6_000_00L, bankId, allOut = false, dateMillis = NOW)
        assertTrue(ok)

        val left = db.holdingDao().byAccount(investId).single()
        assertEquals(6_000_00L, left.valueCents)
        assertEquals(5_000_00L, left.costCents)
        assertEquals(500.0, left.units, 0.001)

        val txns = db.txnDao().byLedger(ledgerId)
        assertEquals(2, txns.size)
        val income = txns.single { it.type == TxnType.INCOME }
        val transfer = txns.single { it.type == TxnType.TRANSFER }
        // 落袋 = 6000 − 成本 5000
        assertEquals(1_000_00L, income.amountCents)
        assertFalse(income.excludeFromStats)
        assertEquals(6_000_00L, transfer.amountCents)
        assertEquals(bankId, transfer.transferToAccountId)

        // 余额：本金 10000 + 落袋 1000 − 转出 6000 = 5000
        val balances = repo.balancesOf(db.accountDao().byLedger(ledgerId), txns)
        assertEquals(5_000_00L, balances.single { it.account.id == investId }.balanceCents)
        assertEquals(6_000_00L, balances.single { it.account.id == bankId }.balanceCents)
    }

    @Test
    fun 全部卖出_持仓删除且余额等于卖出后剩余() = runBlocking {
        val (ledgerId, investId, bankId) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L)

        val ok = repo.sellHolding(h, 12_000_00L, bankId, allOut = false, dateMillis = NOW)
        assertTrue(ok)

        assertNull(db.holdingDao().byAccount(investId).firstOrNull())
        val txns = db.txnDao().byLedger(ledgerId)
        assertEquals(2_000_00L, txns.single { it.type == TxnType.INCOME }.amountCents)

        val balances = repo.balancesOf(db.accountDao().byLedger(ledgerId), txns)
        assertEquals(0L, balances.single { it.account.id == investId }.balanceCents)
        assertEquals(12_000_00L, balances.single { it.account.id == bankId }.balanceCents)
    }

    @Test
    fun 亏损卖出_记支出但不进收支统计() = runBlocking {
        val (ledgerId, investId, bankId) = seed()
        val h = addHolding(ledgerId, investId, value = 8_000_00L, cost = 10_000_00L)

        assertTrue(repo.sellHolding(h, 8_000_00L, bankId, allOut = true, dateMillis = NOW))

        val loss = db.txnDao().byLedger(ledgerId).single { it.type == TxnType.EXPENSE }
        assertEquals(2_000_00L, loss.amountCents)
        assertTrue(loss.excludeFromStats)
    }

    @Test
    fun 卖出参数非法时不写任何东西() = runBlocking {
        val (ledgerId, investId, bankId) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L)

        assertFalse(repo.sellHolding(h, 0L, bankId, allOut = false, dateMillis = NOW))
        assertFalse(repo.sellHolding(h, 100_00L, 0L, allOut = false, dateMillis = NOW))
        // 转给自己也不行
        assertFalse(repo.sellHolding(h, 100_00L, investId, allOut = false, dateMillis = NOW))

        assertTrue(db.txnDao().byLedger(ledgerId).isEmpty())
        assertEquals(1, db.holdingDao().byAccount(investId).size)
    }

    // ---------------- 分红 ----------------

    @Test
    fun 现金分红_进余额并记投资收益() = runBlocking {
        val (ledgerId, investId, _) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L)

        assertTrue(repo.recordHoldingDividend(h, 500_00L, reinvest = false, dateMillis = NOW))

        val txns = db.txnDao().byLedger(ledgerId)
        val income = txns.single()
        assertEquals(TxnType.INCOME, income.type)
        assertEquals(500_00L, income.amountCents)
        assertFalse(income.excludeFromStats)

        // 持仓不动，余额 +500
        val left = db.holdingDao().byAccount(investId).single()
        assertEquals(12_000_00L, left.valueCents)
        assertEquals(10_000_00L, left.costCents)
        val balances = repo.balancesOf(db.accountDao().byLedger(ledgerId), txns)
        assertEquals(10_500_00L, balances.single { it.account.id == investId }.balanceCents)
    }

    @Test
    fun 红利再投_只加份额不动钱() = runBlocking {
        val (ledgerId, investId, _) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L, units = 1000.0, netValue = 2.0)

        assertTrue(repo.recordHoldingDividend(h, 500_00L, reinvest = true, dateMillis = NOW))

        val left = db.holdingDao().byAccount(investId).single()
        // 500 元 / 净值 2 = 250 份
        assertEquals(1250.0, left.units, 0.001)
        // 成本与市值都不动：分红是收益，不是又投了一笔本金
        assertEquals(10_000_00L, left.costCents)
        assertEquals(12_000_00L, left.valueCents)
        assertTrue(db.txnDao().byLedger(ledgerId).isEmpty())
    }

    @Test
    fun 红利再投没净值时拒绝() = runBlocking {
        val (ledgerId, investId, _) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L, netValue = 0.0)
        assertFalse(repo.recordHoldingDividend(h, 500_00L, reinvest = true, dateMillis = NOW))
        assertEquals(1000.0, db.holdingDao().byAccount(investId).single().units, 0.001)
    }

    // ---------------- 分类懒创建 ----------------

    @Test
    fun 投资收益分类只建一次() = runBlocking {
        val ledgerId = db.ledgerDao().insert(Ledger(name = "测试账本"))
        val first = repo.ensureInvestIncomeCategory(ledgerId)
        val second = repo.ensureInvestIncomeCategory(ledgerId)
        assertEquals(first, second)

        val cats = db.categoryDao().byLedger(ledgerId)
        assertEquals(1, cats.count { it.name == Repository.INVEST_INCOME_CATEGORY && it.type == CategoryType.INCOME })
        // 带「无」二级占位，和预设分类结构一致
        assertEquals(1, cats.count { it.parentId == first })
    }

    companion object {
        /** 固定时间戳，避免用例之间因为「今天」不同产生漂移 */
        private const val NOW = 1_760_000_000_000L
    }
}
