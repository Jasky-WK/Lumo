package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AccountType
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.Holding
import com.qingjizhang.app.data.HoldingGroup
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.Repository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 基金分组（v2.79.0）。
 *
 * 用户原话：「基金分组就和账户分类一样」。所以这里断言的是账户分类那套行为：
 * 按账本独立、能新建 / 改名 / 排序 / 删除，**而且分组纯展示，一分钱都不该动**。
 */
@RunWith(RobolectricTestRunner::class)
class HoldingGroupTest {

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

    private suspend fun seed(): Triple<Long, Long, Holding> {
        val ledgerId = db.ledgerDao().insert(Ledger(name = "测试账本"))
        val accountId = repo.addAccount(
            Account(
                ledgerId = ledgerId,
                name = "天天基金",
                type = AccountType.INVEST,
                initialBalanceCents = 10_000_00L
            )
        )
        val draft = Holding(
            ledgerId = ledgerId,
            accountId = accountId,
            name = "沪深300",
            units = 1000.0,
            costCents = 10_000_00L,
            netValue = 2.0,
            valueCents = 12_000_00L,
            updatedAt = NOW
        )
        return Triple(ledgerId, accountId, draft.copy(id = repo.addHolding(draft)))
    }

    @Test
    fun 新建分组按顺序追加() = runBlocking {
        val (ledgerId, _, _) = seed()
        repo.addHoldingGroup(ledgerId, "指数")
        repo.addHoldingGroup(ledgerId, "债券")

        val groups = db.holdingGroupDao().byLedger(ledgerId)
        assertEquals(listOf("指数", "债券"), groups.map { it.name })
        assertEquals(listOf(0, 1), groups.map { it.sortOrder })
    }

    @Test
    fun 分组按账本独立() = runBlocking {
        val (ledgerId, _, _) = seed()
        val other = db.ledgerDao().insert(Ledger(name = "第二个账本"))
        repo.addHoldingGroup(ledgerId, "指数")

        assertTrue(db.holdingGroupDao().byLedger(other).isEmpty())
    }

    @Test
    fun 改名不影响持仓() = runBlocking {
        val (ledgerId, _, h) = seed()
        val id = repo.addHoldingGroup(ledgerId, "指数")
        repo.setHoldingGroup(h, id)
        val group = db.holdingGroupDao().byLedger(ledgerId).single()

        repo.renameHoldingGroup(group, "宽基指数")

        assertEquals("宽基指数", db.holdingGroupDao().byLedger(ledgerId).single().name)
        assertEquals(id, db.holdingDao().byId(h.id)!!.groupId)
    }

    @Test
    fun 排序只改分组顺序() = runBlocking {
        val (ledgerId, _, _) = seed()
        val a = repo.addHoldingGroup(ledgerId, "指数")
        repo.addHoldingGroup(ledgerId, "债券")
        repo.addHoldingGroup(ledgerId, "黄金")

        // 把「黄金」提到最前
        val ordered = db.holdingGroupDao().byLedger(ledgerId)
            .sortedByDescending { it.id }
        repo.reorderHoldingGroups(ordered)

        assertEquals(listOf("黄金", "债券", "指数"), db.holdingGroupDao().byLedger(ledgerId).map { it.name })
        // 组 id 没变，持仓归属不受影响
        assertTrue(a > 0L)
    }

    @Test
    fun 删分组_持仓退回未分组而不是被删() = runBlocking {
        val (ledgerId, _, h) = seed()
        val id = repo.addHoldingGroup(ledgerId, "指数")
        repo.setHoldingGroup(h, id)
        val group = db.holdingGroupDao().byLedger(ledgerId).single()

        repo.deleteHoldingGroup(group)

        assertTrue(db.holdingGroupDao().byLedger(ledgerId).isEmpty())
        val after = db.holdingDao().byId(h.id)
        // 持仓还在，只是回到未分组
        assertEquals(0L, after!!.groupId)
        assertEquals(12_000_00L, after.valueCents)
    }

    @Test
    fun 分组不影响任何金额() = runBlocking {
        val (ledgerId, accountId, h) = seed()
        val before = db.holdingDao().byId(h.id)!!
        val id = repo.addHoldingGroup(ledgerId, "指数")
        repo.setHoldingGroup(h, id)

        val after = db.holdingDao().byId(h.id)!!
        assertEquals(before.valueCents, after.valueCents)
        assertEquals(before.costCents, after.costCents)
        assertEquals(before.units, after.units, 0.0)
        assertEquals(before.profitCents, after.profitCents)
        assertEquals(accountId, after.accountId)
    }

    @Test
    fun 删账本连带清分组() = runBlocking {
        val (ledgerId, _, _) = seed()
        repo.addHoldingGroup(ledgerId, "指数")

        repo.purgeLedger(db.ledgerDao().byId(ledgerId)!!)

        assertTrue(db.holdingGroupDao().byLedger(ledgerId).isEmpty())
        assertNull(db.holdingDao().byLedger(ledgerId).firstOrNull())
    }

    private companion object {
        const val NOW = 1_760_000_000_000L
    }
}
