package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AccountType
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.AutoInvest
import com.qingjizhang.app.data.AutoInvestLogic
import com.qingjizhang.app.data.Holding
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.TxnType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * 加仓与定投的单测（v2.77.0）。
 *
 * 两者都会写流水（`投资买入`，`excludeFromStats`），所以走真实内存库，
 * 断言四件事：**余额真的减少**、**份额/成本怎么涨**、**定投按净值折算**、**关掉透支时余额不足会跳过**。
 *
 * ⚠️ 两条不能破的约定：
 * 1. 加仓 / 定投的流水必须 `excludeFromStats = true` —— 投资不是消费，不能进支出曲线与预算；
 * 2. `allowOverdraft = true` 时**不校验余额**（用户明确要求），余额可以扣成负数。
 */
@RunWith(RobolectricTestRunner::class)
class InvestAddTest {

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

    private suspend fun seed(balanceCents: Long = 10_000_00L): Triple<Long, Long, Long> {
        val ledgerId = db.ledgerDao().insert(Ledger(name = "测试账本"))
        val accountId = repo.addAccount(
            Account(
                ledgerId = ledgerId,
                name = "天天基金",
                type = AccountType.INVEST,
                initialBalanceCents = balanceCents
            )
        )
        val holdingId = repo.addHolding(
            Holding(
                ledgerId = ledgerId,
                accountId = accountId,
                name = "易方达蓝筹精选",
                units = 1000.0,
                costCents = 200_000L,
                netValue = 2.0,
                valueCents = 200_000L
            )
        )
        val bankId = repo.addAccount(
            Account(ledgerId = ledgerId, name = "工资卡", type = AccountType.BANK_CARD)
        )
        return Triple(ledgerId, accountId, holdingId)
    }

    private suspend fun balanceOf(ledgerId: Long, accountId: Long): Long =
        repo.balancesOf(db.accountDao().byLedger(ledgerId), db.txnDao().byLedger(ledgerId))
            .first { it.account.id == accountId }.balanceCents

    // ---------------------------------------------------------------- 加仓

    @Test
    fun addPosition_movesMoneyFromBalanceIntoHolding() = runBlocking {
        val (ledgerId, accountId, holdingId) = seed()
        val holding = db.holdingDao().byId(holdingId)!!

        val ok = repo.addPosition(holding, 200_000L, 2.0, System.currentTimeMillis())
        assertTrue(ok)

        // 余额真的少了 2000（投资买入是支出），持仓份额多了 1000 份、成本与市值同步 +2000
        assertEquals(800_000L, balanceOf(ledgerId, accountId))
        val after = db.holdingDao().byId(holdingId)!!
        assertEquals(2000.0, after.units, 0.0001)
        assertEquals(400_000L, after.costCents)
        assertEquals(400_000L, after.valueCents)
        assertEquals(2.0, after.netValue, 0.0001)

        // 一笔支出、且不计入统计
        val txns = db.txnDao().byLedger(ledgerId)
        assertEquals(1, txns.size)
        assertEquals(TxnType.EXPENSE, txns[0].type)
        assertEquals(200_000L, txns[0].amountCents)
        assertTrue(txns[0].excludeFromStats)
    }

    @Test
    fun addPosition_allowsOverdraft() = runBlocking {
        // 账上只有 100 块，加仓 2000 块：用户要求「允许透支」，不能拦
        val (ledgerId, accountId, holdingId) = seed(balanceCents = 10_000L)
        val holding = db.holdingDao().byId(holdingId)!!

        assertTrue(repo.addPosition(holding, 200_000L, 2.0, System.currentTimeMillis()))
        assertEquals(-190_000L, balanceOf(ledgerId, accountId))
    }

    @Test
    fun addPosition_rejectsZeroAmount() = runBlocking {
        val (_, _, holdingId) = seed()
        val holding = db.holdingDao().byId(holdingId)!!
        assertFalse(repo.addPosition(holding, 0L, 2.0, System.currentTimeMillis()))
    }

    // ---------------------------------------------------------------- 定投

    @Test
    fun createAutoInvest_schedulesFromNextPeriod() = runBlocking {
        val (ledgerId, _, holdingId) = seed()
        repo.createAutoInvest(
            ledgerId = ledgerId,
            holdingId = holdingId,
            amountCents = 50_000L,
            period = AutoInvest.PERIOD_MONTHLY,
            dayOfPeriod = 15,
            allowOverdraft = true
        )
        val plan = repo.autoInvestsOfHolding(holdingId).single()
        assertTrue(plan.enabled)
        assertTrue(plan.allowOverdraft)
        // 下次扣款必须在未来，且是 15 号
        assertTrue(plan.nextAt > System.currentTimeMillis())
        assertEquals(15, AutoInvestLogic.millisToDate(plan.nextAt).dayOfMonth)
    }

    @Test
    fun runDueAutoInvest_paysOnePeriodAndAdvances() = runBlocking {
        val (ledgerId, accountId, holdingId) = seed()
        repo.createAutoInvest(
            ledgerId = ledgerId,
            holdingId = holdingId,
            amountCents = 50_000L,
            period = AutoInvest.PERIOD_MONTHLY,
            dayOfPeriod = 15,
            allowOverdraft = true
        )
        // 把计划推到「昨天到期」
        val plan = repo.autoInvestsOfHolding(holdingId).single()
        val due = plan.copy(nextAt = System.currentTimeMillis() - 60_000L)
        db.autoInvestDao().update(due)

        val ran = repo.runDueAutoInvest()

        assertEquals(1, ran)
        // 扣了 500 块：余额 -500，份额按净值 2.0 加 250 份
        assertEquals(950_000L, balanceOf(ledgerId, accountId))
        val after = db.holdingDao().byId(holdingId)!!
        assertEquals(1250.0, after.units, 0.0001)
        assertEquals(250_000L, after.costCents)
        // 下次扣款推到未来，且记录过上次扣款时间
        val next = repo.autoInvestsOfHolding(holdingId).single()
        assertTrue(next.nextAt > System.currentTimeMillis())
        assertTrue(next.lastRunAt > 0L)
        // 流水一笔支出、不计入统计
        val buy = db.txnDao().byLedger(ledgerId).single()
        assertEquals("定投 易方达蓝筹精选", buy.note)
        assertTrue(buy.excludeFromStats)
    }

    @Test
    fun runDueAutoInvest_skipsWhenOverdraftDisabledAndBalanceTooLow() = runBlocking {
        val (ledgerId, accountId, holdingId) = seed(balanceCents = 10_000L) // 只有 100 块
        repo.createAutoInvest(
            ledgerId = ledgerId,
            holdingId = holdingId,
            amountCents = 50_000L, // 每期 500
            period = AutoInvest.PERIOD_MONTHLY,
            dayOfPeriod = 15,
            allowOverdraft = false
        )
        val plan = repo.autoInvestsOfHolding(holdingId).single()
        db.autoInvestDao().update(plan.copy(nextAt = System.currentTimeMillis() - 60_000L))

        val ran = repo.runDueAutoInvest()

        assertEquals(0, ran)
        assertEquals(10_000L, balanceOf(ledgerId, accountId))
        assertTrue(db.txnDao().byLedger(ledgerId).isEmpty())
        // 照样推进到下一期，否则永远卡在这一期
        assertTrue(repo.autoInvestsOfHolding(holdingId).single().nextAt > System.currentTimeMillis())
    }

    @Test
    fun runDueAutoInvest_disablesPlanWhenHoldingGone() = runBlocking {
        val (ledgerId, _, holdingId) = seed()
        repo.createAutoInvest(
            ledgerId = ledgerId,
            holdingId = holdingId,
            amountCents = 50_000L,
            period = AutoInvest.PERIOD_WEEKLY,
            dayOfPeriod = 1,
            allowOverdraft = true
        )
        val plan = repo.autoInvestsOfHolding(holdingId).single()
        db.autoInvestDao().update(plan.copy(nextAt = System.currentTimeMillis() - 60_000L))
        db.holdingDao().deleteById(holdingId)

        assertEquals(0, repo.runDueAutoInvest())
        assertFalse(repo.autoInvestsOfHolding(holdingId).single().enabled)
    }
}

/** 定投的日期推算（纯逻辑，不需要数据库） */
class AutoInvestLogicTest {

    @Test
    fun monthly_firstDateGoesToNextMonthWhenPast() {
        // 2026-11-23 开启，扣款日 15 号 → 12-15
        val d = AutoInvestLogic.firstDate(AutoInvest.PERIOD_MONTHLY, 15, LocalDate.of(2026, 11, 23))
        assertEquals(LocalDate.of(2026, 12, 15), d)
    }

    @Test
    fun monthly_firstDateKeepsSameMonthWhenAhead() {
        val d = AutoInvestLogic.firstDate(AutoInvest.PERIOD_MONTHLY, 25, LocalDate.of(2026, 11, 23))
        assertEquals(LocalDate.of(2026, 11, 25), d)
    }

    @Test
    fun monthly_firstDateSkipsWhenTodayIsPayday() {
        // 当天就是扣款日也顺延，避免刚点开启就扣一笔
        val d = AutoInvestLogic.firstDate(AutoInvest.PERIOD_MONTHLY, 23, LocalDate.of(2026, 11, 23))
        assertEquals(LocalDate.of(2026, 12, 23), d)
    }

    @Test
    fun weekly_firstDatePicksNextMatchingWeekday() {
        // 2026-11-23 是周一，周投选周三 → 11-25
        val d = AutoInvestLogic.firstDate(AutoInvest.PERIOD_WEEKLY, 3, LocalDate.of(2026, 11, 23))
        assertEquals(LocalDate.of(2026, 11, 25), d)
        assertEquals(3, d.dayOfWeek.value)
    }

    @Test
    fun advance_biweeklyJumpsTwoWeeks() {
        val start = LocalDate.of(2026, 11, 25)
        assertEquals(
            LocalDate.of(2026, 12, 9),
            AutoInvestLogic.advance(start, AutoInvest.PERIOD_BIWEEKLY, 3)
        )
    }

    @Test
    fun advance_monthlyKeepsPayday() {
        assertEquals(
            LocalDate.of(2026, 12, 15),
            AutoInvestLogic.advance(LocalDate.of(2026, 11, 15), AutoInvest.PERIOD_MONTHLY, 15)
        )
    }

    @Test
    fun labelReadsLikeChinese() {
        assertEquals("每月 15 日", AutoInvestLogic.label(AutoInvest.PERIOD_MONTHLY, 15))
        assertEquals("每周三", AutoInvestLogic.label(AutoInvest.PERIOD_WEEKLY, 3))
        assertEquals("每两周五", AutoInvestLogic.label(AutoInvest.PERIOD_BIWEEKLY, 5))
    }

    @Test
    fun unitsOfConvertsByNav() {
        // 500 元 / 净值 2.0 = 250 份
        assertEquals(250.0, AutoInvestLogic.unitsOf(50_000L, 2.0), 0.0001)
        // 没填净值不加份额
        assertEquals(0.0, AutoInvestLogic.unitsOf(50_000L, 0.0), 0.0001)
    }
}
