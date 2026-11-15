package com.qingjizhang.app

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.qingjizhang.app.data.AccountLedgerSync
import com.qingjizhang.app.data.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * N60：数据库迁移测试。
 *
 * 用手写 SQL 的迁移链最大的风险是「SQL 写错 → 用户升级闪退丢数据」。
 * 这里用 Robolectric 提供真实 SQLite，把库从旧版本一级级升到最新，
 * 并校验升级后的 schema 与 Room 期望的完全一致（表、列、索引），老数据原样保留。
 *
 * schema JSON 由构建时导出到 app/schemas/，再复制到 src/debug/assets/ 下
 * （只进 Debug 包，Release APK 不携带）；MigrationTestHelper 从 assets 读它们。
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    companion object {
        private const val TEST_DB = "migration-test.db"

        /**
         * 2.16.4 升底座（Room 2.8.5 + androidx.sqlite 2.6+）后必须加的一层包装。
         *
         * Room 的旧版 `createDatabase(name, version)` 内部用 SupportSQLiteDriver 包住
         * SupportSQLiteOpenHelper，打开时拿「绝对路径」去比对 helper 里的「库名」；
         * sqlite 2.7.1 虽然改成只比文件名，但它按 '/' 切分 —— 在 Windows 上（反斜杠）
         * 依然不等，于是必抛：
         *   IllegalArgumentException: This driver is configured to open a database named
         *   'migration-test.db' but 'C:\...\migration-test.db' was requested.
         *
         * 这里让 helper 自己报告「绝对路径」作为库名，比对就相等了；真正的打开仍交给
         * FrameworkSQLiteOpenHelperFactory。
         */
        private val openFactory = SupportSQLiteOpenHelper.Factory { config ->
            val real = FrameworkSQLiteOpenHelperFactory().create(config)
            val dbName = config.name
            object : SupportSQLiteOpenHelper by real {
                override val databaseName: String?
                    get() = if (dbName == null) ":memory:"
                    else InstrumentationRegistry.getInstrumentation()
                        .targetContext.getDatabasePath(dbName).absolutePath
            }
        }
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        openFactory
    )

    private val migrations = AppDatabase.allMigrations.toTypedArray()

    /** v14（= 已发布的 v2.3.4 / v2.3.5 结构）一路升到 v16：数据、表、列、索引全对 */
    @Test
    fun migrate14To16_keepsData_andAddsReceiptPhotosLedgerSoftDeleteIndices() {
        // 1) 建 v14 库，写入模拟老用户的真实数据（列必须写全：Room 建的表没有 DEFAULT）
        helper.createDatabase(TEST_DB, 14).use { db ->
            db.execSQL(
                "INSERT INTO ledger (id, name, isDefault, monthlyBudgetCents) " +
                    "VALUES (1, '日常账', 1, 50000)"
            )
            db.execSQL(
                "INSERT INTO account (id, ledgerId, name, type, initialBalanceCents, sortOrder, " +
                    "ledgerIdsCsv, countInNetWorth, hidden, note, creditDueDay, creditRemind, deletedAt) " +
                    "VALUES (1, 1, '支付宝', '网络账户', 100000, 0, '1', 1, 0, '', 0, 0, 0)"
            )
            db.execSQL(
                "INSERT INTO txn (id, ledgerId, accountId, transferToAccountId, categoryId, type, " +
                    "direction, amountCents, counterparty, note, dateMillis, createdAt, ruleId, " +
                    "excludeFromStats, excludeFromBudget, refundCents, feeCents, discountCents, " +
                    "settledTxnId, deletedAt, transferKind) " +
                    "VALUES (1, 1, 1, 0, 0, 'EXPENSE', 'NONE', 3800, '', '午餐', 1727000000000, " +
                    "1727000000000, 0, 0, 0, 0, 0, 0, 0, 0, '互转')"
            )
        }
        // 2) 升级到 16：schema 校验 + 依次跑 15→16 的迁移
        val db = helper.runMigrationsAndValidate(TEST_DB, 16, true, *migrations)

        // 3) 老数据原样还在；ledger 新列默认 0（= 未删除）
        db.query("SELECT name, monthlyBudgetCents, deletedAt FROM ledger WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("日常账", c.getString(0))
            assertEquals(50000L, c.getLong(1))
            assertEquals(0L, c.getLong(2))
        }
        db.query("SELECT amountCents, note FROM txn WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(3800L, c.getLong(0))
            assertEquals("午餐", c.getString(1))
        }

        // 4) receipt_photos 表已存在且可写（v15 迁移建的）
        db.execSQL("INSERT INTO receipt_photos (txnId, filePath, createdAt) VALUES (1, '/x.jpg', 1)")

        // 5) v16 迁移建的 5 个索引都在（名字必须和实体注解生成的一致，否则 Room 校验会挂）
        listOf(
            "txn" to "index_txn_ledgerId_dateMillis",
            "txn" to "index_txn_ledgerId_deletedAt",
            "txn" to "index_txn_ruleId",
            "account" to "index_account_ledgerId_deletedAt",
            "receipt_photos" to "index_receipt_photos_txnId"
        ).forEach { (table, index) ->
            db.query("PRAGMA index_list(`$table`)").use { c ->
                var found = false
                while (c.moveToNext()) {
                    if (c.getString(1) == index) found = true
                }
                assertTrue("缺少索引 $index（$table）", found)
            }
        }

        // 6) 软删除语义：删账本只写 deletedAt，账本数据一行不动
        db.execSQL("UPDATE ledger SET deletedAt = 1727000000000 WHERE id = 1")
        db.query("SELECT COUNT(*) FROM ledger WHERE deletedAt > 0").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1L, c.getLong(0))
        }
        db.query("SELECT COUNT(*) FROM txn").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1L, c.getLong(0))
        }
    }

    /** v15（= v2.3.5-step 结构）升到 v16：小票数据保留，账本软删除与索引到位 */
    @Test
    fun migrate15To16_addsLedgerSoftDeleteAndIndices_keepsReceiptPhotos() {
        helper.createDatabase(TEST_DB, 15).use { db ->
            db.execSQL(
                "INSERT INTO ledger (id, name, isDefault, monthlyBudgetCents) " +
                    "VALUES (1, '日常账', 1, 0)"
            )
            db.execSQL(
                "INSERT INTO receipt_photos (id, txnId, filePath, createdAt) " +
                    "VALUES (1, 1, '/receipts/1/x.jpg', 1)"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 16, true, *migrations)

        db.query("SELECT filePath FROM receipt_photos WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("/receipts/1/x.jpg", c.getString(0))
        }
        db.query("SELECT deletedAt FROM ledger WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0L, c.getLong(0))
        }
        // 索引同样要建出来（从 v15 升上来的老库）
        db.query("PRAGMA index_list(txn)").use { c ->
            val names = mutableListOf<String>()
            while (c.moveToNext()) names += c.getString(1)
            assertTrue(names.contains("index_txn_ledgerId_dateMillis"))
            assertTrue(names.contains("index_txn_ruleId"))
        }
    }

    /** v16 升到 v17（P2-2）：account_ledgers 从 CSV 回填，同步幂等 */
    @Test
    fun migrate16To17_backfillsAccountLedgersFromCsv() {
        helper.createDatabase(TEST_DB, 16).use { db ->
            db.execSQL(
                "INSERT INTO ledger (id, name, isDefault, monthlyBudgetCents, deletedAt) " +
                    "VALUES (1, '日常账', 1, 0, 0)"
            )
            db.execSQL(
                "INSERT INTO ledger (id, name, isDefault, monthlyBudgetCents, deletedAt) " +
                    "VALUES (2, '家庭账', 0, 0, 0)"
            )
            // 空 CSV：只关联自己的账本
            db.execSQL(
                "INSERT INTO account (id, ledgerId, name, type, initialBalanceCents, sortOrder, " +
                    "ledgerIdsCsv, countInNetWorth, hidden, note, creditDueDay, creditRemind, deletedAt) " +
                    "VALUES (1, 1, '支付宝', '网络账户', 0, 0, '', 1, 0, '', 0, 0, 0)"
            )
            // CSV 多账本：1 和 2 都要进来
            db.execSQL(
                "INSERT INTO account (id, ledgerId, name, type, initialBalanceCents, sortOrder, " +
                    "ledgerIdsCsv, countInNetWorth, hidden, note, creditDueDay, creditRemind, deletedAt) " +
                    "VALUES (2, 1, '共用卡', '银行卡', 0, 1, '1,2', 1, 0, '', 0, 0, 0)"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 17, true, *migrations)

        db.query("SELECT ledgerId FROM account_ledgers WHERE accountId = 1 ORDER BY ledgerId").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1L, c.getLong(0))
            assertTrue("空 CSV 只应关联自己的账本", !c.moveToNext())
        }
        db.query("SELECT ledgerId FROM account_ledgers WHERE accountId = 2 ORDER BY ledgerId").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1L, c.getLong(0))
            assertTrue(c.moveToNext())
            assertEquals(2L, c.getLong(0))
            assertTrue(!c.moveToNext())
        }
        // 同步幂等：再跑一遍，行数不变（不会重复插）
        AccountLedgerSync.sync(db)
        db.query("SELECT COUNT(*) FROM account_ledgers").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(3L, c.getLong(0))
        }
    }

    /**
     * v22 升到 v23（v2.38.0）：账单加 `merchant`（商家）。
     *
     * 这条迁移只有一个 `ALTER TABLE ... ADD COLUMN merchant TEXT NOT NULL DEFAULT ''`，
     * 但它是**唯一会碰到用户全部账单**的一次结构变更，所以单独钉住：
     * 老账单字段一个不少，新列默认空串（不是 null，实体是 `String` 非空）。
     */
    @Test
    fun migrate22To23_addsMerchant_keepsOldTxns() {
        helper.createDatabase(TEST_DB, 22).use { db ->
            db.execSQL(
                "INSERT INTO txn (id, ledgerId, accountId, transferToAccountId, categoryId, type, " +
                    "direction, amountCents, counterparty, note, dateMillis, createdAt, ruleId, " +
                    "excludeFromStats, excludeFromBudget, refundCents, feeCents, discountCents, " +
                    "settledTxnId, deletedAt, transferKind) " +
                    "VALUES (1, 1, 1, 0, 0, 'EXPENSE', 'NONE', 3800, '', '午餐', 1727000000000, " +
                    "1727000000000, 0, 0, 0, 0, 0, 0, 0, 0, '互转')"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 23, true, *migrations)

        db.query("SELECT amountCents, note, merchant FROM txn WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("老账单金额不能变", 3800L, c.getLong(0))
            assertEquals("老账单备注不能变", "午餐", c.getString(1))
            assertEquals("新列在老数据上必须是空串（非 null）", "", c.getString(2))
        }
        // 新列可写：商家历史与 CSV 导出都靠它
        db.execSQL("UPDATE txn SET merchant = '楼下便利店' WHERE id = 1")
        db.query("SELECT merchant FROM txn WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("楼下便利店", c.getString(0))
        }
    }
}
