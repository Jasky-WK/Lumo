package com.qingjizhang.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.Ledger
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.vm.SearchMatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * N60：统计 / 搜索 SQL 下推的一致性测试。
 *
 * 统计聚合（当月收支、当月预算已用）改成 SQL 后，必须与 Repository 里的 Kotlin
 * 口径算出一模一样的结果——这里用一批覆盖边界的账单对拍（退款超额、手续费 /
 * 优惠、不计收支、不计预算、排除账户、互转借贷、跨月边界）。
 */
@RunWith(RobolectricTestRunner::class)
class SqlPushdownTest {

    private suspend fun freshDb(): AppDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun monthSumAndBudget_sqlMatchesKotlin() = runBlocking {
        val db = freshDb()
        try {
            val ledgerId = db.ledgerDao().insert(Ledger(name = "测试账", isDefault = true))
            val accId = db.accountDao().insert(
                Account(ledgerId = ledgerId, name = "现金", type = "现金与储值")
            )
            val excludedAccId = db.accountDao().insert(
                Account(ledgerId = ledgerId, name = "排除账户", type = "其他", countInNetWorth = false)
            )
            val catId = db.categoryDao().insert(
                Category(ledgerId = ledgerId, name = "餐饮", type = CategoryType.EXPENSE, isPreset = true)
            )

            val monthStart = LocalDate.now().withDayOfMonth(1)
            fun at(day: Int) = DateFmt.toMillis(monthStart.plusDays(day.toLong() - 1))
            listOf(
                // 普通支出 / 收入
                Txn(ledgerId = ledgerId, accountId = accId, categoryId = catId, type = TxnType.EXPENSE, amountCents = 3800, dateMillis = at(1)),
                Txn(ledgerId = ledgerId, accountId = accId, categoryId = catId, type = TxnType.INCOME, amountCents = 1200000, dateMillis = at(2)),
                // 退款 > 金额 → 实计 0
                Txn(ledgerId = ledgerId, accountId = accId, categoryId = catId, type = TxnType.EXPENSE, amountCents = 1000, refundCents = 5000, dateMillis = at(3)),
                // 手续费 + 优惠 → 实计 9700
                Txn(ledgerId = ledgerId, accountId = accId, categoryId = catId, type = TxnType.EXPENSE, amountCents = 10000, feeCents = 200, discountCents = 500, dateMillis = at(4)),
                // 不计入收支（仍进预算之外的一切）
                Txn(ledgerId = ledgerId, accountId = accId, categoryId = catId, type = TxnType.EXPENSE, amountCents = 9999, excludeFromStats = true, dateMillis = at(5)),
                // 排除账户名下的支出（整笔不进统计）
                Txn(ledgerId = ledgerId, accountId = excludedAccId, categoryId = catId, type = TxnType.EXPENSE, amountCents = 7777, dateMillis = at(6)),
                // 不计入预算（但计入收支）
                Txn(ledgerId = ledgerId, accountId = accId, categoryId = catId, type = TxnType.EXPENSE, amountCents = 5000, excludeFromBudget = true, dateMillis = at(7)),
                // 互转 / 借贷不计收支
                Txn(ledgerId = ledgerId, accountId = accId, transferToAccountId = excludedAccId, type = TxnType.TRANSFER, amountCents = 100, dateMillis = at(8)),
                Txn(ledgerId = ledgerId, accountId = accId, transferToAccountId = excludedAccId, type = TxnType.LEND_BORROW, amountCents = 200, dateMillis = at(9)),
                // 上个月 / 下个月：不在当月区间
                Txn(ledgerId = ledgerId, accountId = accId, categoryId = catId, type = TxnType.EXPENSE, amountCents = 12345, dateMillis = DateFmt.toMillis(monthStart.minusMonths(1).plusDays(2))),
                Txn(ledgerId = ledgerId, accountId = accId, categoryId = catId, type = TxnType.INCOME, amountCents = 54321, dateMillis = DateFmt.toMillis(monthStart.plusMonths(1).plusDays(1)))
            ).forEach { db.txnDao().insert(it) }

            val (s, e) = DateFmt.monthRange(LocalDate.now())
            val all = db.txnDao().byLedger(ledgerId)
            val excluded = Repository.statsExcludedAccountIds(db.accountDao().byLedger(ledgerId))

            // Kotlin 参考实现（与改造前的 VM 逻辑一致）
            var income = 0L
            var expense = 0L
            var budget = 0L
            all.forEach { t ->
                if (t.dateMillis in s until e && Repository.inStatsAccountScope(t, excluded)) {
                    if (Repository.countsInStats(t)) {
                        when (t.type) {
                            TxnType.INCOME -> income += Repository.effectiveCents(t)
                            TxnType.EXPENSE -> expense += Repository.effectiveCents(t)
                            else -> Unit
                        }
                    }
                    if (Repository.countsInBudget(t)) budget += Repository.effectiveCents(t)
                }
            }

            val sentinel = excluded.ifEmpty { setOf(-1L) }
            val sql = db.txnDao().observeMonthIncomeExpense(ledgerId, s, e, sentinel).first()
            val gross = db.txnDao().observeMonthIncomeExpense(ledgerId, s, e, sentinel, true).first()
            assertEquals(1205000L, gross.incomeCents)
            assertEquals(19500L, gross.expenseCents)
            val sqlBudget = db.txnDao().observeBudgetUsedCents(ledgerId, s, e, sentinel).first()

            assertEquals(income, sql.incomeCents)
            assertEquals(expense, sql.expenseCents)
            assertEquals(budget, sqlBudget)
        } finally {
            db.close()
        }
    }

    /** 搜索下推：文本 / 金额 / 类型 / 分类 / 账户各维度 + LIKE 转义 */
    @Test
    fun search_matches_merchant_amount_and_incoming_account() = runBlocking {
        val database = freshDb()
        try {
            val ledger = database.ledgerDao().insert(Ledger(name = "日常"))
            val origin = database.accountDao().insert(Account(ledgerId = ledger, name = "现金"))
            val destination = database.accountDao().insert(Account(ledgerId = ledger, name = "CMB"))
            val transfer = Txn(ledgerId = ledger, accountId = origin, transferToAccountId = destination,
                type = TxnType.TRANSFER, amountCents = 123450, dateMillis = 123L, merchant = "Lumo_50%")
            val dao = database.txnDao()
            dao.insert(transfer)
            suspend fun reasons(query: String): List<String> {
                val matcher = SearchMatcher(query, emptyList(), database.accountDao().byLedger(ledger))
                return dao.observeSearch(ledger, matcher.escaped, listOf(-1), matcher.accountIds.ifEmpty { listOf(-1L) },
                    matcher.types.ifEmpty { listOf("-") }, 401, matcher.amount, matcher.direction)
                    .first().flatMap { matcher.hit(it).reasons }
            }
            assertEquals(listOf("商家"), reasons("lumo_50%"))
            assertTrue(reasons("lumo%50").isEmpty())
            assertEquals(listOf("转入账户"), reasons("cmb"))
            assertEquals(listOf("金额"), reasons("￥1,234.50"))
            assertEquals(listOf("类型"), reasons("转账"))
        } finally {
            database.close()
        }
    }

    @Test
    fun search_pushdownMatchesExpectations() = runBlocking {
        val db = freshDb()
        try {
            val ledgerId = db.ledgerDao().insert(Ledger(name = "测试账", isDefault = true))
            val accId = db.accountDao().insert(
                Account(ledgerId = ledgerId, name = "支付宝", type = "网络账户")
            )
            val otherAccId = db.accountDao().insert(
                Account(ledgerId = ledgerId, name = "现金", type = "现金与储值")
            )
            val catId = db.categoryDao().insert(
                Category(ledgerId = ledgerId, name = "餐饮美食", type = CategoryType.EXPENSE, isPreset = true)
            )
            val now = System.currentTimeMillis()
            val ids = listOf(
                db.txnDao().insert(Txn(ledgerId = ledgerId, accountId = accId, categoryId = catId, type = TxnType.EXPENSE, amountCents = 3800, note = "公司楼下午餐", dateMillis = now)),
                db.txnDao().insert(Txn(ledgerId = ledgerId, accountId = otherAccId, categoryId = catId, type = TxnType.INCOME, amountCents = 1200000, note = "工资", dateMillis = now - 1000)),
                db.txnDao().insert(Txn(ledgerId = ledgerId, accountId = accId, categoryId = catId, type = TxnType.TRANSFER, transferToAccountId = otherAccId, amountCents = 50000, note = "转到现金", dateMillis = now - 2000))
            )

            suspend fun search(q: String, catIds: List<Long> = emptyList(), accIds: List<Long> = emptyList(), types: List<String> = emptyList()) =
                db.txnDao().observeSearch(
                    ledgerId, q,
                    catIds.ifEmpty { listOf(-1L) },
                    accIds.ifEmpty { listOf(-1L) },
                    types.ifEmpty { listOf("__no_match__") },
                    400
                ).first().map { it.id }

            // 备注包含
            assertEquals(listOf(ids[0]), search("午餐"))
            // 金额：38 命中 38.00；12 命中 12000.00
            assertEquals(listOf(ids[0]), search("38"))
            assertEquals(listOf(ids[1]), search("12"))
            // 类型名（VM 的 searchTypes 会把「互转」解析成 TRANSFER 传下来）
            assertEquals(listOf(ids[2]), search("互转", types = listOf("TRANSFER")))
            // 分类名 / 账户名（按 id）
            assertEquals(listOf(ids[0], ids[1], ids[2]), search("餐饮", catIds = listOf(catId)).sorted())
            assertEquals(listOf(ids[0], ids[2]), search("支付宝", accIds = listOf(accId)).sorted())
            // LIKE 转义：VM 会先把 % _ \ 转掉再进 SQL，这里按同样方式转义后按字面匹配
            fun esc(s: String) = s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            assertTrue(search(esc("%")).isEmpty())
            assertTrue(search(esc("_")).isEmpty())
        } finally {
            db.close()
        }
    }
    /**
     * v2.26.0：备注记忆改成 SQL 聚合（GROUP BY note）之后，排序语义必须和原来的
     * 内存实现一致 —— 最近使用优先，同一次时间戳再按使用次数降序；空备注与已删除的不算。
     */
    @Test
    fun note_history_matches_old_in_memory_semantics() = runBlocking {
        val db = freshDb()
        try {
            val ledgerId = db.ledgerDao().insert(Ledger(name = "L", isDefault = true))
            val accId = db.accountDao().insert(
                Account(ledgerId = ledgerId, name = "现金", type = "现金与储值")
            )

            suspend fun add(note: String, at: Long, deleted: Long = 0L) {
                val id = db.txnDao().insert(
                    Txn(
                        ledgerId = ledgerId, accountId = accId, type = TxnType.EXPENSE,
                        amountCents = 100L, note = note, dateMillis = at
                    )
                )
                if (deleted > 0L) db.txnDao().setDeletedAt(id, deleted)
            }

            val base = 1_700_000_000_000L
            add("午餐", base + 3000)      // 最近
            add("午餐", base + 2000)      // 同备注再记一次
            add("打车", base + 1000)
            add("打车", base + 500)
            add("打车", base + 400)       // 三次，但最近时间比午餐早
            add("", base + 9000)          // 空备注要排除
            add("已删除", base + 8000, deleted = base + 9000)

            val stats = db.txnDao().observeNoteHistory(ledgerId, 200).first()
            // 午餐最近（base+3000）→ 打车（base+1000）；空备注和已删除不入榜
            assertEquals(listOf("午餐", "打车"), stats.map { it.note })
            assertEquals(2, stats.first { it.note == "午餐" }.useCount)
            assertEquals(3, stats.first { it.note == "打车" }.useCount)
            assertEquals(base + 3000, stats.first { it.note == "午餐" }.lastAt)
        } finally {
            db.close()
        }
    }

    /**
     * v2.26.0：搜索加 LIMIT 之后，超限只返回前 N 条（按 dateMillis DESC），
     * 且不会因为 LIMIT 把本该命中的更早记录的错误顺序带进来。
     */
    @Test
    fun search_respects_limit() = runBlocking {
        val db = freshDb()
        try {
            val ledgerId = db.ledgerDao().insert(Ledger(name = "L", isDefault = true))
            val accId = db.accountDao().insert(
                Account(ledgerId = ledgerId, name = "现金", type = "现金与储值")
            )
            val base = 1_700_000_000_000L
            repeat(5) { i ->
                db.txnDao().insert(
                    Txn(
                        ledgerId = ledgerId, accountId = accId, type = TxnType.EXPENSE,
                        amountCents = 100L, note = "咖啡$i", dateMillis = base + i * 1000L
                    )
                )
            }

            suspend fun q(limit: Int) = db.txnDao().observeSearch(
                ledgerId, "咖啡", listOf(-1L), listOf(-1L), listOf("__no_match__"), limit
            ).first()

            assertEquals(3, q(3).size)
            // 最新的在前：咖啡4 / 咖啡3 / 咖啡2
            assertEquals(listOf("咖啡4", "咖啡3", "咖啡2"), q(3).map { it.note })
            assertEquals(5, q(100).size)
        } finally {
            db.close()
        }
    }

}
