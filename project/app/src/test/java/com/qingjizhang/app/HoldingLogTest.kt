package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AccountType
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.AutoInvest
import com.qingjizhang.app.data.Holding
import com.qingjizhang.app.data.HoldingLog
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.Repository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 子账户流水（v2.78.0）。
 *
 * 用户的模型：投资理财账户是一整个账户页，每只持仓是里面的一个子账户，
 * 点进去要能看到**它自己的流水**，和账单一样。所以这里断言的是：
 * **每个动作都在 holding_log 里留下一条，字段对得上**。
 *
 * 口径提醒：holding_log 只是流水，不参与余额；动钱的那几笔同时写 txn。
 */
@RunWith(RobolectricTestRunner::class)
class HoldingLogTest {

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

    private suspend fun seed(): Pair<Long, Long> {
        val ledgerId = db.ledgerDao().insert(Ledger(name = "测试账本"))
        val investId = repo.addAccount(
            Account(
                ledgerId = ledgerId,
                name = "天天基金",
                type = AccountType.INVEST,
                initialBalanceCents = 10_000_00L
            )
        )
        return ledgerId to investId
    }

    private suspend fun addHolding(
        ledgerId: Long,
        accountId: Long,
        value: Long,
        cost: Long,
        units: Double = 1000.0,
        netValue: Double = 2.0
    ): Holding {
        val draft = Holding(
            ledgerId = ledgerId,
            accountId = accountId,
            name = "易方达蓝筹",
            units = units,
            costCents = cost,
            netValue = netValue,
            valueCents = value,
            updatedAt = NOW
        )
        val id = repo.addHolding(draft)
        return draft.copy(id = id)
    }

    @Test
    fun 建仓就有一条流水() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L)

        val logs = db.holdingLogDao().byHolding(h.id)
        assertEquals(1, logs.size)
        val log = logs.single()
        assertEquals(HoldingLog.TYPE_CREATE, log.type)
        assertEquals(10_000_00L, log.amountCents)
        assertEquals(12_000_00L, log.valueAfter)
        assertEquals(1000.0, log.unitsDelta, 0.0001)
    }

    @Test
    fun 更新净值_留一条不动的流水() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L)

        repo.updateHoldingQuote(h, units = 1000.0, netValue = 1.35, valueCents = 13_500_00L)

        val logs = db.holdingLogDao().byHolding(h.id)
        assertEquals(2, logs.size)
        val quote = logs.first { it.type == HoldingLog.TYPE_QUOTE }
        // 不动钱、不动份额，只改净值与市值
        assertEquals(0L, quote.amountCents)
        assertEquals(0.0, quote.unitsDelta, 0.0001)
        assertEquals(1.35, quote.netValue, 0.00001)
        assertEquals(13_500_00L, quote.valueAfter)
        // 净值更新不写账单（否则账单里会出现 ¥0.00）
        assertTrue(db.txnDao().byLedger(ledgerId).isEmpty())
    }

    @Test
    fun 加仓_流水与账单各一条() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L)

        assertTrue(repo.addPosition(h, 500_00L, 2.5, NOW))

        val logs = db.holdingLogDao().byHolding(h.id)
        val add = logs.first { it.type == HoldingLog.TYPE_ADD }
        assertEquals(500_00L, add.amountCents)
        // 500 元 / 净值 2.5 = 200 份
        assertEquals(200.0, add.unitsDelta, 0.0001)
        assertEquals(12_500_00L, add.valueAfter)

        val txns = db.txnDao().byLedger(ledgerId)
        assertEquals(1, txns.size)
        assertTrue(txns.single().excludeFromStats)
    }

    @Test
    fun 红利再投_只改份额也有流水() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L, netValue = 2.0)

        assertTrue(repo.recordHoldingDividend(h, 500_00L, reinvest = true, dateMillis = NOW))

        val log = db.holdingLogDao().byHolding(h.id).first { it.type == HoldingLog.TYPE_REINVEST }
        assertEquals(500_00L, log.amountCents)
        assertEquals(250.0, log.unitsDelta, 0.0001)
        // 再投不动钱
        assertTrue(db.txnDao().byLedger(ledgerId).isEmpty())
    }

    @Test
    fun 现金分红_流水与收益账单各一条() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L)

        assertTrue(repo.recordHoldingDividend(h, 500_00L, reinvest = false, dateMillis = NOW))

        val log = db.holdingLogDao().byHolding(h.id).first { it.type == HoldingLog.TYPE_DIVIDEND }
        assertEquals(500_00L, log.amountCents)
        assertEquals(1, db.txnDao().byLedger(ledgerId).size)
    }

    @Test
    fun 定投补跑_每期各一条流水() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L, netValue = 2.0)

        val planId = repo.createAutoInvest(
            ledgerId = ledgerId,
            holdingId = h.id,
            amountCents = 500_00L,
            period = AutoInvest.PERIOD_MONTHLY,
            dayOfPeriod = 1,
            allowOverdraft = true
        )
        assertTrue(planId > 0L)
        assertEquals(0L, db.txnDao().byLedger(ledgerId).size.toLong())

        // createAutoInvest 用真实「今天」算首期，所以这里也从今天往后推 3 个月
        val later = AutoInvestLogicHelper.plusMonths(System.currentTimeMillis(), 3)
        val ran = repo.runDueAutoInvest(later)
        assertTrue("应该至少补跑一期，实际 $ran", ran >= 1)

        val autoLogs = db.holdingLogDao().byHolding(h.id).filter { it.type == HoldingLog.TYPE_AUTO }
        assertEquals(ran, autoLogs.size)
        assertEquals(500_00L, autoLogs.first().amountCents)
        assertEquals(250.0, autoLogs.first().unitsDelta, 0.0001)
    }

    @Test
    fun 删除持仓_流水一起清掉() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId, value = 12_000_00L, cost = 10_000_00L)

        repo.deleteHolding(h.id)

        assertTrue(db.holdingLogDao().byHolding(h.id).isEmpty())
    }

    private companion object {
        const val NOW = 1_760_000_000_000L
    }

    private object AutoInvestLogicHelper {
        fun plusMonths(millis: Long, months: Long): Long {
            val date = com.qingjizhang.app.data.AutoInvestLogic.millisToDate(millis).plusMonths(months)
            return com.qingjizhang.app.data.AutoInvestLogic.atMorning(date.plusDays(1))
        }
    }
}
