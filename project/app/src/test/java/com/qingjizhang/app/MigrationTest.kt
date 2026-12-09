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

    /**
     * v24（v2.41.0）：账户加信用卡额度 / 账单日，预算加循环 / 结转 / 上级。
     *
     * 五个新列全是 `NOT NULL DEFAULT 0`，迁移后老数据的语义必须是：
     * 「没有额度、没有账单日、预算不循环、不结转、没有上级」—— 也就是**行为与升级前一致**。
     * 这一条比字段本身更重要：用户升级后打开，预算不能突然从「已结束」变成「每月循环」。
     */
    @Test
    fun migrate23To24_creditAndBudgetPeriod_defaultsKeepOldBehaviour() {
        helper.createDatabase(TEST_DB, 23).use { db ->
            db.execSQL(
                "INSERT INTO account (id, ledgerId, name, type, initialBalanceCents, sortOrder, " +
                    "ledgerIdsCsv, cardStyle, cardColorArgb, cardNumber, cardImagePath, cardTexture, " +
                    "countInNetWorth, hidden, note, creditDueDay, creditRemind, deletedAt) " +
                    "VALUES (1, 1, '招行信用卡', '信用卡', 0, 0, '1', 0, 0, '', '', 0, 1, 0, '', 25, 1, 0)"
            )
            db.execSQL(
                "INSERT INTO budgets (id, ledgerId, name, startMillis, endMillis, amountCents, " +
                    "direction, categoryId, accountId, keyword, enabled, createdAt) " +
                    "VALUES (1, 1, '旅游基金', 1761926400000, 1764518400000, 500000, 0, 0, 0, '', 1, " +
                    "1761926400000)"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 24, true, *migrations)

        db.query("SELECT name, creditDueDay, creditLimitCents, creditStatementDay FROM account WHERE id = 1")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("招行信用卡", c.getString(0))
                assertEquals("老账户的还款日不能变", 25, c.getInt(1))
                assertEquals("老账户默认没有额度", 0L, c.getLong(2))
                assertEquals("老账户默认没有账单日", 0, c.getInt(3))
            }

        db.query("SELECT name, amountCents, recurKind, carryOver, parentId FROM budgets WHERE id = 1")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("旅游基金", c.getString(0))
                assertEquals("老预算金额不能变", 500000L, c.getLong(1))
                assertEquals("老预算必须是不循环（否则会突然每月重开）", 0, c.getInt(2))
                assertEquals("老预算必须不结转", 0, c.getInt(3))
                assertEquals("老预算必须是顶层", 0L, c.getLong(4))
            }

        // 新列可写：循环 + 结转 + 层级都要能存进去
        db.execSQL("UPDATE budgets SET recurKind = 1, carryOver = 1, parentId = 9 WHERE id = 1")
        db.execSQL("UPDATE account SET creditLimitCents = 2000000, creditStatementDay = 5 WHERE id = 1")
        db.query("SELECT recurKind, carryOver, parentId FROM budgets WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
            assertEquals(1, c.getInt(1))
            assertEquals(9L, c.getLong(2))
        }
        db.query("SELECT creditLimitCents, creditStatementDay FROM account WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(2000000L, c.getLong(0))
            assertEquals(5, c.getInt(1))
        }
    }

    /**
     * v25（v2.42.0）：新增记账模板表。
     *
     * 纯新增表，风险主要在「建表语句和 Room 期望的 schema 不一致」——
     * `runMigrationsAndValidate` 会逐列比对类型与 NOT NULL，对不上就让测试红，
     * 而不是等用户升级后打开账单页闪退。
     */
    @Test
    fun migrate24To25_createsBillTemplateTable() {
        helper.createDatabase(TEST_DB, 24).use { db ->
            db.execSQL(
                "INSERT INTO txn (id, ledgerId, accountId, transferToAccountId, categoryId, type, " +
                    "direction, amountCents, counterparty, note, merchant, dateMillis, createdAt, ruleId, " +
                    "excludeFromStats, excludeFromBudget, refundCents, feeCents, discountCents, " +
                    "settledTxnId, deletedAt, transferKind) " +
                    "VALUES (1, 1, 1, 0, 0, 'EXPENSE', 'NONE', 3800, '', '午餐', '', 1727000000000, " +
                    "1727000000000, 0, 0, 0, 0, 0, 0, 0, 0, '互转')"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 25, true, *migrations)

        // 1) 老账单不受影响
        db.query("SELECT amountCents, note FROM txn WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(3800L, c.getLong(0))
            assertEquals("午餐", c.getString(1))
        }

        // 2) 新表可用：插一条模板再读回来（含 bool / 枚举列的往返）
        db.execSQL(
            "INSERT INTO bill_template (id, ledgerId, name, type, amountCents, categoryId, accountId, " +
                "note, merchant, tagIdsCsv, pinned, useCount, createdAt) " +
                "VALUES (1, 1, '房租', 'EXPENSE', 250000, 7, 3, '每月房租', '房东', '11,12', 1, 4, " +
                "1727000000000)"
        )
        db.query(
            "SELECT name, type, amountCents, merchant, tagIdsCsv, pinned, useCount " +
                "FROM bill_template WHERE id = 1"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("房租", c.getString(0))
            assertEquals("EXPENSE", c.getString(1))
            assertEquals(250000L, c.getLong(2))
            assertEquals("房东", c.getString(3))
            assertEquals("11,12", c.getString(4))
            assertEquals(1, c.getInt(5))
            assertEquals(4, c.getInt(6))
        }

        // 3) ledgerId 索引在（面板按账本查模板，没索引会全表扫）
        db.query("PRAGMA index_list(`bill_template`)").use { c ->
            var found = false
            while (c.moveToNext()) {
                if (c.getString(1) == "index_bill_template_ledgerId") found = true
            }
            assertTrue("bill_template.ledgerId 必须有索引", found)
        }
    }

    /**
     * v25 -> v26：标签颜色 + 互转到账金额（v2.43.0）。
     *
     * 两列都是纯增量且带默认值，最容易出的错是「忘了加 NOT NULL DEFAULT」
     * ——那样 runMigrationsAndValidate 会直接报 schema 不一致。
     * 这里同时钉住「老数据语义不变」：老标签颜色落到 0（青），老互转的到账金额落到 0（= 转出）。
     */
    @Test
    fun migrate25To26_addsTagColorAndTransferToAmount_keepsOldRows() {
        helper.createDatabase(TEST_DB, 25).use { db ->
            db.execSQL(
                "INSERT INTO tags (id, ledgerId, name, sortOrder, createdAt) " +
                    "VALUES (1, 1, '出差', 0, 1727000000000)"
            )
            db.execSQL(
                "INSERT INTO txn (id, ledgerId, accountId, transferToAccountId, categoryId, type, " +
                    "direction, amountCents, counterparty, note, merchant, dateMillis, createdAt, ruleId, " +
                    "excludeFromStats, excludeFromBudget, refundCents, feeCents, discountCents, " +
                    "settledTxnId, deletedAt, transferKind) " +
                    "VALUES (1, 1, 1, 2, 0, 'TRANSFER', 'NONE', 100000, '', '跨行转账', '', " +
                    "1727000000000, 1727000000000, 0, 0, 0, 0, 0, 0, 0, 0, '互转')"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 26, true, *migrations)

        // 1) 老标签颜色默认 0（青色，和升级前一样）
        db.query("SELECT name, colorIndex FROM tags WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("出差", c.getString(0))
            assertEquals(0, c.getInt(1))
        }

        // 2) 老互转的到账金额默认 0 = 与转出相同，余额不会被迁移改动
        db.query("SELECT amountCents, toAmountCents FROM txn WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(100000L, c.getLong(0))
            assertEquals(0L, c.getLong(1))
        }

        // 3) 新列可写：颜色与到账金额都能正常往返
        db.execSQL("UPDATE tags SET colorIndex = 5 WHERE id = 1")
        db.execSQL("UPDATE txn SET toAmountCents = 99800 WHERE id = 1")
        db.query("SELECT (SELECT colorIndex FROM tags WHERE id = 1), toAmountCents FROM txn WHERE id = 1")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(5, c.getInt(0))
                assertEquals(99800L, c.getLong(1))
            }
    }

    /**
     * v26 -> v27：模板记住口径开关与退款 / 手续费 / 优惠（v2.50.0）。
     *
     * 五列都是纯增量带默认值，钉住两件事：
     * 1. 老模板必须落到「全关 + 三项 0」—— 否则升级后一按「房租」模板，
     *    用户会发现这笔账突然不计入收支了；
     * 2. `useCount` 不能被迁移碰到 —— 它决定模板横条的排序，迁移改它就等于替用户重排了面板。
     */
    @Test
    fun migrate26To27_addsTemplateCaliberFields_keepsOldRows() {
        helper.createDatabase(TEST_DB, 26).use { db ->
            db.execSQL(
                "INSERT INTO bill_template (id, ledgerId, name, type, amountCents, categoryId, " +
                    "accountId, note, merchant, tagIdsCsv, pinned, useCount, createdAt) " +
                    "VALUES (1, 1, '房租', 'EXPENSE', 250000, 0, 0, '', '', '', 0, 3, 1727000000000)"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 27, true, *migrations)

        // 1) 五列默认值 = 升级前语义
        db.query(
            "SELECT excludeFromStats, excludeFromBudget, refundCents, feeCents, discountCents, useCount " +
                "FROM bill_template WHERE id = 1"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("老模板不能凭空变成不计入收支", 0, c.getInt(0))
            assertEquals("老模板不能凭空变成不计入预算", 0, c.getInt(1))
            assertEquals(0L, c.getLong(2))
            assertEquals(0L, c.getLong(3))
            assertEquals(0L, c.getLong(4))
            assertEquals("使用次数决定横条排序，迁移不能动", 3, c.getInt(5))
        }

        // 2) 新列可写：口径能打开、退款额能往返
        db.execSQL(
            "UPDATE bill_template SET excludeFromStats = 1, excludeFromBudget = 1, refundCents = 1200 WHERE id = 1"
        )
        db.query("SELECT excludeFromStats, excludeFromBudget, refundCents FROM bill_template WHERE id = 1")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
                assertEquals(1, c.getInt(1))
                assertEquals(1200L, c.getLong(2))
            }
    }

    /**
     * v2.69.0：报销管理（28 → 29）。
     *
     * 纯增量：txn 多一列「累计已报」，另建两张新表。钉住两件事：
     * 1. **老账单的已报金额必须是 0** —— 否则升级后一堆历史支出会被当成「已经报过了」，
     *    直接从待报销列表里消失，用户会以为数据坏了；
     * 2. 两张新表与索引真的能写，明细能按 txnId 查回来。
     */
    @Test
    fun migrate28To29_addsReimburseTables_keepsOldTxnsUntouched() {
        helper.createDatabase(TEST_DB, 28).use { db ->
            db.execSQL(
                "INSERT INTO txn (id, ledgerId, accountId, transferToAccountId, toAmountCents, categoryId, " +
                    "type, direction, amountCents, counterparty, note, dateMillis, createdAt, ruleId, " +
                    "excludeFromStats, excludeFromBudget, refundCents, feeCents, discountCents, " +
                    "settledTxnId, deletedAt, transferKind, merchant) " +
                    "VALUES (1, 1, 1, 0, 0, 0, 'EXPENSE', 'NONE', 10000, '', '打车', 1727000000000, " +
                    "1727000000000, 0, 0, 0, 0, 0, 0, 0, 0, '互转', '')"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 29, true, *migrations)

        db.query("SELECT amountCents, reimbursedCents, note FROM txn WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("金额不能被迁移动", 10000L, c.getLong(0))
            assertEquals("老账单不能凭空变成已报销", 0L, c.getLong(1))
            assertEquals("打车", c.getString(2))
        }

        db.execSQL(
            "INSERT INTO reimburse (id, ledgerId, title, accountId, amountCents, dateMillis, txnId, createdAt) " +
                "VALUES (1, 1, '差旅', 1, 5000, 1727000000000, 2, 1727000000000)"
        )
        db.execSQL(
            "INSERT INTO reimburse_item (id, reimburseId, txnId, amountCents, sourceCents) " +
                "VALUES (1, 1, 1, 5000, 10000)"
        )
        db.query("SELECT COUNT(*), SUM(amountCents) FROM reimburse_item WHERE txnId = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
            assertEquals(5000L, c.getLong(1))
        }
    }

    /**
     * v2.71.0：待报销标记（29 → 30）。
     *
     * 一条纯增量列。钉住两件事：
     * 1. **老账单一律「没标记」** —— 若反过来把 `reimbursedCents > 0` 猜成已标记，
     *    所有历史上报过的账会在升级后突然挤进「待报销」列表，用户会以为数据错乱；
     * 2. 已报金额不能被这条迁移碰，它和标记是两件事（一个是结果、一个是意图）。
     */
    @Test
    fun migrate29To30_addsReimburseMarked_keepsOldRowsUnmarked() {
        helper.createDatabase(TEST_DB, 29).use { db ->
            db.execSQL(
                "INSERT INTO txn (id, ledgerId, accountId, transferToAccountId, toAmountCents, categoryId, " +
                    "type, direction, amountCents, counterparty, note, dateMillis, createdAt, ruleId, " +
                    "excludeFromStats, excludeFromBudget, refundCents, feeCents, discountCents, " +
                    "reimbursedCents, settledTxnId, deletedAt, transferKind, merchant) " +
                    "VALUES (1, 1, 1, 0, 0, 0, 'EXPENSE', 'NONE', 10000, '', '高铁', 1727000000000, " +
                    "1727000000000, 0, 0, 0, 0, 0, 0, 8000, 0, 0, '互转', '')"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 30, true, *migrations)

        db.query("SELECT amountCents, reimbursedCents, reimburseMarked FROM txn WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("金额不能被迁移动", 10000L, c.getLong(0))
            assertEquals("已报金额不能被迁移动", 8000L, c.getLong(1))
            assertEquals("老账单不能凭空变成待报销", 0, c.getInt(2))
        }

        db.execSQL("UPDATE txn SET reimburseMarked = 1 WHERE id = 1")
        db.query("SELECT reimburseMarked FROM txn WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("标记能写能读", 1, c.getInt(0))
        }
    }

    /**
     * v2.76.0：投资理财持仓（30 → 31）。
     *
     * 两件事要钉住：
     * 1. `holding` 表建出来、索引在、能写能读；
     * 2. **每个账本补一条「投资理财」类型，且只补一次** —— 已经手动建过同名类型的账本
     *    不能因为升级多出一个重复分组。
     */
    @Test
    fun migrate30To31_createsHoldingTable_andSeedsInvestTypeOnce() {
        helper.createDatabase(TEST_DB, 30).use { db ->
            db.execSQL("INSERT INTO ledger (id, name, isDefault, monthlyBudgetCents, deletedAt) VALUES (1, '日常账', 1, 0, 0)")
            db.execSQL("INSERT INTO ledger (id, name, isDefault, monthlyBudgetCents, deletedAt) VALUES (2, '投资账', 0, 0, 0)")
            // 账本 1 已有预设类型；账本 2 用户自己建过「投资理财」
            db.execSQL("INSERT INTO account_types (id, ledgerId, name, sortOrder) VALUES (1, 1, '网络账户', 0)")
            db.execSQL("INSERT INTO account_types (id, ledgerId, name, sortOrder) VALUES (2, 2, '投资理财', 0)")
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 31, true, *migrations)

        // 新建的表能写：挂一条持仓
        db.execSQL(
            "INSERT INTO holding (id, ledgerId, accountId, name, code, kind, units, costCents, " +
                "netValue, valueCents, note, sortOrder, updatedAt, createdAt) " +
                "VALUES (1, 1, 3, '易方达蓝筹精选', '005827', '基金', 42180.35, 4790000, " +
                "1.2370, 5218020, '', 0, 1727000000000, 1727000000000)"
        )
        db.query("SELECT name, valueCents FROM holding WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("易方达蓝筹精选", c.getString(0))
            assertEquals(5218020L, c.getLong(1))
        }

        // 账本 1：补了一条
        db.query("SELECT COUNT(*) FROM account_types WHERE ledgerId = 1 AND name = '投资理财'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("老账本要补投资理财类型", 1, c.getInt(0))
        }
        // 账本 2：本来就有，不能重复
        db.query("SELECT COUNT(*) FROM account_types WHERE ledgerId = 2 AND name = '投资理财'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("已有同名类型的账本不能重复补", 1, c.getInt(0))
        }
    }

    /**
     * v31 -> v32：只多一张定投计划表，已有数据一条不动。
     *
     * 老用户升级后应该「什么都没变」，所以除了建表能写，还要确认持仓与账单没被清。
     */
    @Test
    fun migrate31To32_createsAutoInvestTable_withoutTouchingExistingData() {
        helper.createDatabase(TEST_DB, 31).use { db ->
            db.execSQL("INSERT INTO ledger (id, name, isDefault, monthlyBudgetCents, deletedAt) VALUES (1, '日常账', 1, 0, 0)")
            db.execSQL(
                "INSERT INTO holding (id, ledgerId, accountId, name, code, kind, units, costCents, " +
                    "netValue, valueCents, note, sortOrder, updatedAt, createdAt) " +
                    "VALUES (1, 1, 3, '易方达蓝筹精选', '005827', '基金', 42180.35, 4790000, " +
                    "1.2370, 5218020, '', 0, 1727000000000, 1727000000000)"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 32, true, *migrations)

        // 新表能写一条定投
        db.execSQL(
            "INSERT INTO auto_invest (id, ledgerId, holdingId, amountCents, period, dayOfPeriod, " +
                "allowOverdraft, enabled, nextAt, lastRunAt, createdAt) " +
                "VALUES (1, 1, 1, 50000, 'MONTHLY', 15, 1, 1, 1766000000000, 0, 1727000000000)"
        )
        db.query("SELECT amountCents, period, enabled FROM auto_invest WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(50000L, c.getLong(0))
            assertEquals("MONTHLY", c.getString(1))
            assertEquals(1, c.getInt(2))
        }

        // 老数据不动
        db.query("SELECT COUNT(*) FROM holding").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("升级不能动已有持仓", 1, c.getInt(0))
        }
        db.query("SELECT name FROM ledger WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("日常账", c.getString(0))
        }
    }

    @Test
    fun migrate32To33_createsHoldingLogTable_withoutTouchingExistingData() {
        helper.createDatabase(TEST_DB, 32).use { db ->
            db.execSQL("INSERT INTO ledger (id, name, isDefault, monthlyBudgetCents, deletedAt) VALUES (1, '日常账', 1, 0, 0)")
            db.execSQL(
                "INSERT INTO holding (id, ledgerId, accountId, name, code, kind, units, costCents, " +
                    "netValue, valueCents, note, sortOrder, updatedAt, createdAt) " +
                    "VALUES (1, 1, 3, '易方达蓝筹精选', '005827', '基金', 42180.35, 4790000, " +
                    "1.2370, 5218020, '', 0, 1727000000000, 1727000000000)"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 33, true, *migrations)

        // 新表能写一条流水
        db.execSQL(
            "INSERT INTO holding_log (id, ledgerId, accountId, holdingId, type, amountCents, " +
                "unitsDelta, netValue, valueAfter, costAfter, gainCents, note, dateMillis, createdAt) " +
                "VALUES (1, 1, 3, 1, 'quote', 0, 0.0, 1.2610, 5319041, 4790000, 0, '净值 1.261', " +
                "1727000000000, 1727000000000)"
        )
        db.query("SELECT type, netValue, valueAfter FROM holding_log WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("quote", c.getString(0))
            assertEquals(1.2610, c.getDouble(1), 0.00001)
            assertEquals(5319041L, c.getLong(2))
        }

        // 老数据不动
        db.query("SELECT COUNT(*) FROM holding").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("升级不能动已有持仓", 1, c.getInt(0))
        }
        db.query("SELECT name FROM ledger WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("日常账", c.getString(0))
        }
    }

    @Test
    fun migrate34To35_addsHoldingGroups_withoutTouchingExistingData() {
        helper.createDatabase(TEST_DB, 34).use { db ->
            db.execSQL("INSERT INTO ledger (id, name, isDefault, monthlyBudgetCents, deletedAt) VALUES (1, '日常账', 1, 0, 0)")
            db.execSQL(
                "INSERT INTO holding (id, ledgerId, accountId, name, code, kind, units, costCents, " +
                    "netValue, valueCents, note, sortOrder, updatedAt, createdAt) " +
                    "VALUES (1, 1, 3, '易方达蓝筹精选', '005827', '基金', 42180.35, 4790000, " +
                    "1.2370, 5218020, '', 0, 1727000000000, 1727000000000)"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 35, true, *migrations)

        // 新表能建组
        db.execSQL("INSERT INTO holding_groups (id, ledgerId, name, sortOrder) VALUES (1, 1, '指数基金', 0)")
        db.query("SELECT name FROM holding_groups WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("指数基金", c.getString(0))
        }

        // 老持仓补了 groupId 默认 0（未分组），金额一分没动
        db.query("SELECT groupId, valueCents, costCents FROM holding WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("老持仓默认未分组", 0L, c.getLong(0))
            assertEquals(5218020L, c.getLong(1))
            assertEquals(4790000L, c.getLong(2))
        }
        db.query("SELECT name FROM ledger WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("日常账", c.getString(0))
        }
    }

    @Test
    fun migrate35To36_addsTemplateSortOrder_withoutTouchingExistingData() {
        helper.createDatabase(TEST_DB, 35).use { db ->
            db.execSQL("INSERT INTO ledger (id, name, isDefault, monthlyBudgetCents, deletedAt) VALUES (1, '日常账', 1, 0, 0)")
            db.execSQL(
                "INSERT INTO bill_template (id, ledgerId, name, type, amountCents, categoryId, accountId, " +
                    "note, merchant, tagIdsCsv, excludeFromStats, excludeFromBudget, refundCents, feeCents, " +
                    "discountCents, pinned, useCount, createdAt) " +
                    "VALUES (1, 1, '咖啡', 'EXPENSE', 1590, 7, 3, '', '', '', 0, 0, 0, 0, 0, 0, 2, 1727000000000)"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 36, true, *migrations)

        // 老模板默认 sortOrder = 0：DAO 排序是 sortOrder → 置顶 → 用得多的 → 新建的，
        // 全是 0 时与 v35 的顺序完全一致，升级后首页顺序不能变
        db.query("SELECT sortOrder, name, amountCents, useCount FROM bill_template WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("老模板默认 0", 0, c.getInt(0))
            assertEquals("咖啡", c.getString(1))
            assertEquals(1590L, c.getLong(2))
            assertEquals(2, c.getInt(3))
        }
        // 新列能写
        db.execSQL("UPDATE bill_template SET sortOrder = 3 WHERE id = 1")
        db.query("SELECT sortOrder FROM bill_template WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(3, c.getInt(0))
        }
    }
}
