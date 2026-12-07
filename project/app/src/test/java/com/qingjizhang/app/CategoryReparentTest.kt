package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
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
 * 一级 / 二级分类互转（v2.86.0）。
 *
 * 用户报的：「二级分类和一级分类没法互转」。
 * 这里断言两件事：结构按预期变、**账单一条都不丢、金额一分不改**。
 */
@RunWith(RobolectricTestRunner::class)
class CategoryReparentTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: Repository
    private var ledgerId = 0L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = Repository(db)
        ledgerId = runBlocking { db.ledgerDao().insert(Ledger(name = "测试账本")) }
    }

    @After
    fun tearDown() = db.close()

    private class Seed(
        val food: Category,
        val shop: Category,
        val foodNone: Category,
        val lunch: Category
    )

    private suspend fun seed(): Seed {
        val dao = db.categoryDao()
        val food = dao.insert(
            Category(ledgerId = ledgerId, name = "餐饮", type = CategoryType.EXPENSE, sortOrder = 0)
        )
        val shop = dao.insert(
            Category(ledgerId = ledgerId, name = "购物", type = CategoryType.EXPENSE, sortOrder = 1)
        )
        val foodNone = dao.insert(
            Category(
                ledgerId = ledgerId, name = Repository.PLACEHOLDER_CHILD,
                type = CategoryType.EXPENSE, parentId = food, sortOrder = -1
            )
        )
        val lunch = dao.insert(
            Category(
                ledgerId = ledgerId, name = "午饭",
                type = CategoryType.EXPENSE, parentId = food, sortOrder = 0
            )
        )
        return Seed(dao.byId(food)!!, dao.byId(shop)!!, dao.byId(foodNone)!!, dao.byId(lunch)!!)
    }

    private suspend fun addTxn(categoryId: Long, cents: Long = 1000): Long =
        db.txnDao().insert(
            Txn(
                ledgerId = ledgerId, accountId = 1, categoryId = categoryId,
                type = TxnType.EXPENSE, amountCents = cents, dateMillis = 1_790_000_000_000L
            )
        )

    private suspend fun catOf(id: Long): Category? = db.categoryDao().byId(id)
    private suspend fun txnOf(id: Long): Txn? = db.txnDao().byLedger(ledgerId).firstOrNull { it.id == id }

    // ---------------- 二级 → 一级 ----------------

    @Test
    fun `升格只改父子关系，账单与金额不动`() = runBlocking {
        val s = seed()
        val txnId = addTxn(s.lunch.id)

        repo.promoteCategory(s.lunch)

        val after = catOf(s.lunch.id)!!
        assertEquals(0L, after.parentId)
        assertTrue("要排到一级分类末尾", after.sortOrder > s.shop.sortOrder)
        // 账单原样挂在它下面
        val t = txnOf(txnId)!!
        assertEquals(s.lunch.id, t.categoryId)
        assertEquals(1000L, t.amountCents)
    }

    // ---------------- 一级 → 二级 ----------------

    @Test
    fun `降格会把子分类账单并入它自己，并删掉子分类`() = runBlocking {
        val s = seed()
        val onLunch = addTxn(s.lunch.id, 2000)
        val onNone = addTxn(s.foodNone.id, 500)

        val merged = repo.demoteCategory(s.food, s.shop)

        assertEquals("餐饮下面有「无」和「午饭」两个子分类", 2, merged)
        val after = catOf(s.food.id)!!
        assertEquals(s.shop.id, after.parentId)

        // 子分类已经删掉（分类只允许两层）
        assertNull(catOf(s.lunch.id))
        assertNull(catOf(s.foodNone.id))

        // 两笔账单都还活着，并且改挂到「餐饮」自己
        val a = txnOf(onLunch)!!
        val b = txnOf(onNone)!!
        assertEquals(s.food.id, a.categoryId)
        assertEquals(s.food.id, b.categoryId)
        assertEquals("金额不能变", 2000L, a.amountCents)
        assertEquals("金额不能变", 500L, b.amountCents)
    }

    @Test
    fun `降格后不会留下指向已删分类的悬空账单`() = runBlocking {
        val s = seed()
        addTxn(s.lunch.id)
        addTxn(s.foodNone.id)

        repo.demoteCategory(s.food, s.shop)

        val all = db.txnDao().byLedger(ledgerId)
        val alive = db.categoryDao().byLedger(ledgerId).map { it.id }.toSet()
        assertFalse(all.isEmpty())
        assertTrue(
            "每一笔的分类必须仍然存在（悬空会让它掉进「未分类」，历史上就丢过归属）",
            all.all { it.categoryId == 0L || it.categoryId in alive }
        )
    }
}
