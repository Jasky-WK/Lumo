package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.Budget
import com.qingjizhang.app.data.BudgetPeriod
import com.qingjizhang.app.data.BudgetReminder
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * v2.74.0：`BudgetReminder.overspentOf` 不再读整本账，改成「月度走 SQL 聚合 +
 * 自定义预算只取区间并集」。
 *
 * 收窄区间最容易出的错是**悄悄漏掉该算的账**（跨月预算、二级分类、上月结转的支出），
 * 所以这里用一批刻意贴边界的账单，把新实现和「读全表 + Repository 口径」的参考实现对拍。
 */
@RunWith(RobolectricTestRunner::class)
class BudgetReminderTest {

    private suspend fun freshDb(): AppDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun overspent_matchesFullScanReference() = runBlocking {
        val db = freshDb()
        try {
            val today = LocalDate.now()
            val monthStart = today.withDayOfMonth(1)
            fun at(d: LocalDate) = DateFmt.toMillis(d)

            val ledgerId = db.ledgerDao().insert(Ledger(name = "测试", monthlyBudgetCents = 10_000))
            val cash = db.accountDao().insert(Account(ledgerId = ledgerId, name = "现金", type = "现金与储值"))
            // 不计入净资产的账户：它名下的流水不该进月度预算
            val hidden = db.accountDao().insert(
                Account(ledgerId = ledgerId, name = "不计净资产", type = "其他", countInNetWorth = false)
            )
            val food = db.categoryDao().insert(
                Category(ledgerId = ledgerId, name = "餐饮", type = CategoryType.EXPENSE, isPreset = true)
            )
            val lunch = db.categoryDao().insert(
                Category(ledgerId = ledgerId, name = "午餐", type = CategoryType.EXPENSE, parentId = food)
            )
            val travel = db.categoryDao().insert(
                Category(ledgerId = ledgerId, name = "旅行", type = CategoryType.EXPENSE)
            )

            fun txn(
                cents: Long,
                date: LocalDate,
                categoryId: Long = food,
                accountId: Long = cash,
                excludeFromBudget: Boolean = false
            ) = Txn(
                ledgerId = ledgerId,
                accountId = accountId,
                categoryId = categoryId,
                type = TxnType.EXPENSE,
                amountCents = cents,
                dateMillis = at(date),
                excludeFromBudget = excludeFromBudget
            )

            listOf(
                // 本月正常支出 5000 + 餐饮二级 6000 = 11000（> 月度 10000，超支）
                txn(5000, monthStart.plusDays(2)),
                txn(6000, monthStart.plusDays(3), categoryId = lunch),
                // 不计入预算：月度与自定义都不算
                txn(500, monthStart.plusDays(4), excludeFromBudget = true),
                // 不计入净资产账户：算在「区间并集」里也要被口径排除
                txn(3000, monthStart.plusDays(5), accountId = hidden),
                // 上个月：只该进「跨月旅行预算」，不该进月度
                txn(4000, monthStart.minusDays(10), categoryId = travel),
                // 去年：任何预算区间都覆盖不到，用于验证区间收窄没把它算进来
                txn(99_000, monthStart.minusYears(1), categoryId = travel)
            ).forEach { db.txnDao().insert(it) }

            // ① 每月循环，绑一级「餐饮」→ 本月二级 6000 也算进来，> 5000 超支
            db.budgetDao().insert(
                Budget(
                    ledgerId = ledgerId,
                    name = "餐饮预算",
                    startMillis = at(monthStart),
                    endMillis = at(monthStart.plusMonths(1)),
                    amountCents = 5000,
                    categoryId = food,
                    recurKind = BudgetPeriod.MONTHLY
                )
            )
            // ② 不循环、跨上月与本月：上月那笔 4000 必须覆盖到，> 3000 超支
            db.budgetDao().insert(
                Budget(
                    ledgerId = ledgerId,
                    name = "跨月旅行",
                    startMillis = at(monthStart.minusMonths(1)),
                    endMillis = at(monthStart.plusMonths(1).minusDays(1)),
                    amountCents = 3000,
                    categoryId = travel
                )
            )
            // ③ 已暂停：额度 1 分也不该出现在结果里
            db.budgetDao().insert(
                Budget(
                    ledgerId = ledgerId,
                    name = "已暂停",
                    startMillis = at(monthStart),
                    endMillis = at(monthStart.plusMonths(1)),
                    amountCents = 1,
                    categoryId = food,
                    enabled = false,
                    recurKind = BudgetPeriod.MONTHLY
                )
            )

            val state = BudgetReminder.overspentOf(db, ledgerId, today)

            // 月度：11000（500 + 3000 都不算）
            assertEquals(11_000L, state.monthUsedCents)
            assertTrue(state.monthOver)
            assertEquals(setOf("餐饮预算", "跨月旅行"), state.customNames.toSet())
            assertFalse(state.customNames.contains("已暂停"))

            // ---- 参考实现：读全表 + Repository 口径 ----
            val all = db.txnDao().byLedger(ledgerId)
            val excluded = Repository.statsExcludedAccountIds(db.accountDao().byLedger(ledgerId))
            val (s, e) = DateFmt.monthRange(today)
            val refUsed = all
                .filter {
                    it.dateMillis in s until e &&
                        Repository.countsInBudget(it) &&
                        Repository.inStatsAccountScope(it, excluded)
                }
                .sumOf { Repository.effectiveCents(it) }
            assertEquals(refUsed, state.monthUsedCents)

            val parents = Repository.categoryParents(db.categoryDao().byLedger(ledgerId))
            val refNames = db.budgetDao().byLedger(ledgerId)
                .filter { it.enabled }
                .filter { Repository.budgetUsedCents(it, all, excluded, today, parents) > it.amountCents }
                .map { it.name }
            assertEquals(refNames.sorted(), state.customNames.sorted())
        } finally {
            db.close()
        }
    }

    /** 没有任何自定义预算时，月度那一路仍然只有一句 SQL，结果照常 */
    @Test
    fun overspent_withoutCustomBudgets() = runBlocking {
        val db = freshDb()
        try {
            val today = LocalDate.now()
            val monthStart = today.withDayOfMonth(1)
            val ledgerId = db.ledgerDao().insert(Ledger(name = "L", monthlyBudgetCents = 1000))
            val acc = db.accountDao().insert(Account(ledgerId = ledgerId, name = "现金", type = "现金与储值"))
            db.txnDao().insert(
                Txn(
                    ledgerId = ledgerId, accountId = acc, type = TxnType.EXPENSE,
                    amountCents = 1500, dateMillis = DateFmt.toMillis(monthStart.plusDays(1))
                )
            )

            val state = BudgetReminder.overspentOf(db, ledgerId, today)
            assertEquals(1500L, state.monthUsedCents)
            assertTrue(state.monthOver)
            assertTrue(state.customNames.isEmpty())
            assertTrue(state.any)
        } finally {
            db.close()
        }
    }
}
