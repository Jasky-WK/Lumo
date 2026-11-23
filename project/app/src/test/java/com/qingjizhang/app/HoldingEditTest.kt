package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AccountType
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.Holding
import com.qingjizhang.app.data.HoldingLog
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.TxnType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs

/**
 * 改 / 删子账户流水（v2.79.0）。
 *
 * 用户原话：「要允许像修改账单一样修改理财的流水」。所以这里断言的是一句人话：
 * **改完 / 删完，账面（份额 / 成本 / 市值）必须等于「剩下这些流水依次执行的结果」**，
 * 而且它写的那几笔账单也要跟着改，不能留着旧金额。
 */
@RunWith(RobolectricTestRunner::class)
class HoldingEditTest {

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

    private suspend fun addHolding(ledgerId: Long, accountId: Long): Holding {
        val draft = Holding(
            ledgerId = ledgerId,
            accountId = accountId,
            name = "易方达蓝筹",
            units = 1000.0,
            costCents = 10_000_00L,
            netValue = 2.0,
            valueCents = 12_000_00L,
            updatedAt = NOW
        )
        val id = repo.addHolding(draft)
        return draft.copy(id = id)
    }

    private suspend fun current(id: Long): Holding = db.holdingDao().byId(id)!!

    private fun assertMoney(expected: Long, actual: Long, what: String) =
        assertTrue("$what：期望 $expected，实际 $actual", abs(expected - actual) <= 1L)

    // ---------------- 改 ----------------

    @Test
    fun 改加仓金额_份额与账单一起重算() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId)
        // 500 元 / 净值 2.5 = 200 份
        assertTrue(repo.addPosition(h, 500_00L, 2.5, NOW))
        val addLog = db.holdingLogDao().byHolding(h.id).first { it.type == HoldingLog.TYPE_ADD }
        assertEquals(1200.0, current(h.id).units, 0.0001)

        // 改成 1000 元 → 400 份
        assertTrue(
            repo.updateHoldingLog(
                log = addLog,
                amountCents = 1000_00L,
                netValue = 2.5,
                dateMillis = addLog.dateMillis
            )
        )

        val after = current(h.id)
        assertEquals(1400.0, after.units, 0.0001)
        assertMoney(11_000_00L, after.costCents, "成本 = 建仓 10000 + 加仓 1000")
        assertMoney(13_000_00L, after.valueCents, "市值 = 建仓 12000 + 加仓 1000")

        // 账单只剩一笔，金额跟着改
        val txns = db.txnDao().byLedger(ledgerId)
        assertEquals(1, txns.size)
        assertMoney(1000_00L, txns.single().amountCents, "加仓账单金额")

        // 流水自己的快照也刷新了
        val fixed = db.holdingLogDao().byId(addLog.id)!!
        assertEquals(400.0, fixed.unitsDelta, 0.0001)
        assertEquals(1400.0, fixed.unitsAfter, 0.0001)
    }

    @Test
    fun 改卖出到账_本金与收益都重算() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId)
        // 卖 6000 / 市值 12000 = 一半，成本 5000，落袋 1000
        assertTrue(repo.sellHolding(h, 600_00L * 10, 0L, allOut = false, dateMillis = NOW))
        val sellLog = db.holdingLogDao().byHolding(h.id).first { it.type == HoldingLog.TYPE_SELL }
        assertMoney(1000_00L, sellLog.gainCents, "原来落袋 1000")

        // 改成卖 9000 → 3/4，成本 7500，落袋 1500
        assertTrue(repo.updateHoldingLog(log = sellLog, amountCents = 9000_00L))

        val after = current(h.id)
        assertEquals(250.0, after.units, 0.0001)
        assertMoney(2500_00L, after.costCents, "剩余成本")
        assertMoney(3000_00L, after.valueCents, "剩余市值")

        val incomes = db.txnDao().byLedger(ledgerId).filter { it.type == TxnType.INCOME }
        assertEquals(2, incomes.size)
        assertMoney(7500_00L, incomes.single { it.excludeFromStats }.amountCents, "本金回流")
        assertMoney(1500_00L, incomes.single { !it.excludeFromStats }.amountCents, "落袋收益")

        assertEquals(1500_00L, db.holdingLogDao().byId(sellLog.id)!!.gainCents)
    }

    @Test
    fun 改净值流水_只动市值不动成本() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId)
        assertTrue(repo.addPosition(h, 500_00L, 2.5, NOW))
        repo.updateHoldingQuote(current(h.id), units = 1200.0, netValue = 1.4, valueCents = 13_500_00L)

        val quote = db.holdingLogDao().byHolding(h.id).first { it.type == HoldingLog.TYPE_QUOTE }
        assertTrue(repo.updateHoldingLog(log = quote, valueCents = 14_000_00L, netValue = 1.45))

        val after = current(h.id)
        assertMoney(14_000_00L, after.valueCents, "改市值")
        assertMoney(10_500_00L, after.costCents, "成本不动")
        assertEquals(1.45, after.netValue, 0.00001)
        // 净值流水不写账单
        assertEquals(1, db.txnDao().byLedger(ledgerId).size)
    }

    @Test
    fun 改建仓市值_后面的加仓跟着重算() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId)
        assertTrue(repo.addPosition(h, 500_00L, 2.5, NOW))
        val create = db.holdingLogDao().byHolding(h.id).first { it.type == HoldingLog.TYPE_CREATE }

        // 建仓市值估多了：12000 → 11000
        assertTrue(repo.updateHoldingLog(log = create, valueCents = 11_000_00L))

        val after = current(h.id)
        assertMoney(11_500_00L, after.valueCents, "11000 + 加仓 500")
        assertEquals(1200.0, after.units, 0.0001)
    }

    @Test
    fun 金额为负_拒绝() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId)
        assertTrue(repo.addPosition(h, 500_00L, 2.5, NOW))
        val addLog = db.holdingLogDao().byHolding(h.id).first { it.type == HoldingLog.TYPE_ADD }
        assertFalse(repo.updateHoldingLog(log = addLog, amountCents = -1L))
    }

    // ---------------- 删 ----------------

    @Test
    fun 删加仓流水_回到建仓状态且账单一起删() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId)
        assertTrue(repo.addPosition(h, 500_00L, 2.5, NOW))
        val addLog = db.holdingLogDao().byHolding(h.id).first { it.type == HoldingLog.TYPE_ADD }

        assertTrue(repo.deleteHoldingLog(addLog))

        val after = current(h.id)
        assertEquals(1000.0, after.units, 0.0001)
        assertMoney(10_000_00L, after.costCents, "成本回到建仓")
        assertMoney(12_000_00L, after.valueCents, "市值回到建仓")
        assertTrue(db.txnDao().byLedger(ledgerId).isEmpty())
        assertEquals(1, db.holdingLogDao().byHolding(h.id).size)
    }

    @Test
    fun 建仓那条不能删() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId)
        val create = db.holdingLogDao().byHolding(h.id).first { it.type == HoldingLog.TYPE_CREATE }

        assertFalse(repo.deleteHoldingLog(create))
        assertNotNull(db.holdingDao().byId(h.id))
        assertEquals(1, db.holdingLogDao().byHolding(h.id).size)
    }

    /** 改完再删，账面依然等于「剩下的流水依次执行」—— 重放是最小惊讶的关键 */
    @Test
    fun 连改带删之后账面仍然自洽() = runBlocking {
        val (ledgerId, investId) = seed()
        val h = addHolding(ledgerId, investId)
        // 每次都要拿最新的持仓（加仓是基于当前份额累加的，别用过期的对象）
        assertTrue(repo.addPosition(current(h.id), 300_00L, 2.0, NOW))   // +150 份
        assertTrue(repo.addPosition(current(h.id), 700_00L, 2.0, NOW))   // +350 份
        assertTrue(repo.recordHoldingDividend(current(h.id), 200_00L, reinvest = true, dateMillis = NOW))
        assertEquals(1600.0, current(h.id).units, 0.0001)

        val firstAdd = db.holdingLogDao().byHolding(h.id)
            .filter { it.type == HoldingLog.TYPE_ADD }
            .minByOrNull { it.id }!!
        assertTrue(repo.deleteHoldingLog(firstAdd))

        val after = current(h.id)
        // 建仓 1000 + 350 + 100
        assertEquals(1450.0, after.units, 0.0001)
        assertMoney(10_700_00L, after.costCents, "10000 + 700")
    }

    private companion object {
        const val NOW = 1_760_000_000_000L
    }
}
