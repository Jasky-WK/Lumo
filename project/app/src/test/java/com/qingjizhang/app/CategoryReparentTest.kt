package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.ArAp
import com.qingjizhang.app.data.ArApDirection
import com.qingjizhang.app.data.BillTemplate
import com.qingjizhang.app.data.Budget
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.RecurringRule
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import kotlinx.coroutines.flow.first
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

    // ---------------- v2.86.1：删除 / 合并的分类引用 ----------------

    @Test
    fun `删除一级分类后账单不悬空，预算模板规则应收应付的引用一起清掉`() = runBlocking {
        val s = seed()
        val onLunch = addTxn(s.lunch.id)
        val onNone = addTxn(s.foodNone.id)
        val budgetId = db.budgetDao().insert(
            Budget(
                ledgerId = ledgerId, name = "午饭预算", startMillis = 0L, endMillis = 1L,
                amountCents = 10_000L, categoryId = s.lunch.id
            )
        )
        val tplId = db.templateDao().insert(
            BillTemplate(ledgerId = ledgerId, name = "午饭模板", categoryId = s.lunch.id)
        )
        val ruleId = db.ruleDao().insert(
            RecurringRule(
                ledgerId = ledgerId, name = "周期午饭", amountCents = 1000L,
                accountId = 1L, categoryId = s.food.id, startMillis = 0L
            )
        )
        val arApId = db.arApDao().insert(
            ArAp(
                ledgerId = ledgerId, direction = ArApDirection.RECEIVABLE,
                amountCents = 1000L, categoryId = s.foodNone.id, dateMillis = 1L
            )
        )

        repo.deleteCategory(s.food)

        // 分类整棵没了
        val alive = db.categoryDao().byLedger(ledgerId).map { it.id }.toSet()
        assertFalse(s.food.id in alive)
        assertFalse(s.lunch.id in alive)
        assertFalse(s.foodNone.id in alive)

        // 账单还在，但不再指向已删分类
        val all = db.txnDao().byLedger(ledgerId)
        assertEquals(2, all.size)
        assertTrue(
            "删分类不能让账单挂着已经不存在的 id",
            all.all { it.categoryId == 0L || it.categoryId in alive }
        )
        assertTrue(all.any { it.id == onLunch })
        assertTrue(all.any { it.id == onNone })

        // 预算：分类预算整条删掉（清成 0 会变成「时段预算」，凭空多一条额度）
        assertTrue(db.budgetDao().byLedger(ledgerId).none { it.id == budgetId })
        // 模板 / 周期规则 / 应收应付：清成「未选分类」
        assertEquals(0L, db.templateDao().byId(tplId)!!.categoryId)
        assertEquals(0L, db.ruleDao().byId(ruleId)!!.categoryId)
        assertEquals(0L, db.arApDao().observeByLedger(ledgerId).first().first { it.id == arApId }.categoryId)
    }

    @Test
    fun `删除占位无，账单回到它的一级分类而不是变成未分类`() = runBlocking {
        val s = seed()
        val onNone = addTxn(s.foodNone.id)

        repo.deleteCategory(s.foodNone)

        assertEquals(
            "「无」的语义就是「这个大类没细分」，删掉它不该把账变成未分类",
            s.food.id, txnOf(onNone)!!.categoryId
        )
    }

    @Test
    fun `合并分类把预算改指到目标分类`() = runBlocking {
        val s = seed()
        val budgetId = db.budgetDao().insert(
            Budget(
                ledgerId = ledgerId, name = "餐饮预算", startMillis = 0L, endMillis = 1L,
                amountCents = 50_000L, categoryId = s.food.id
            )
        )

        repo.mergeCategory(s.food, s.shop)

        val after = db.budgetDao().byLedger(ledgerId).first { it.id == budgetId }
        assertEquals("预算必须跟着分类一起并过去", s.shop.id, after.categoryId)
    }
}
