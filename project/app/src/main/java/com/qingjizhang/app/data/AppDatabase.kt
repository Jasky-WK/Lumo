package com.qingjizhang.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Ledger::class, Account::class, Category::class, Txn::class, RecurringRule::class,
        AccountTypeEntity::class, TransferKindEntity::class, Budget::class,
        TagEntity::class, TxnTagEntity::class, ArAp::class, ReceiptPhoto::class,
        AccountLedger::class, BillTemplate::class, SavingPlan::class,
        Reimburse::class, ReimburseItem::class, Holding::class, AutoInvest::class,
        HoldingLog::class, HoldingGroup::class
    ],
    version = 36,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun txnDao(): TxnDao
    abstract fun ruleDao(): RuleDao
    abstract fun accountTypeDao(): AccountTypeDao
    abstract fun transferKindDao(): TransferKindDao
    abstract fun budgetDao(): BudgetDao
    abstract fun tagDao(): TagDao
    abstract fun arApDao(): ArApDao
    abstract fun receiptPhotoDao(): ReceiptPhotoDao
    abstract fun templateDao(): TemplateDao
    abstract fun savingPlanDao(): SavingPlanDao
    abstract fun reimburseDao(): ReimburseDao
    abstract fun holdingDao(): HoldingDao
    abstract fun autoInvestDao(): AutoInvestDao
    abstract fun holdingLogDao(): HoldingLogDao
    abstract fun holdingGroupDao(): HoldingGroupDao
    companion object {
        const val DB_NAME = "bookkeeping.db"

        /** v1 -> v2：账户支持多账本、计入净资产开关、隐藏、备注 */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE account ADD COLUMN ledgerIdsCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE account ADD COLUMN countInNetWorth INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE account ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE account ADD COLUMN note TEXT NOT NULL DEFAULT ''")
                // 已有账户默认只适用于自己所属的那个账本
                db.execSQL("UPDATE account SET ledgerIdsCsv = CAST(ledgerId AS TEXT)")
            }
        }

        /**
         * v2 -> v3：借贷改为「资金账户 ↔ 借贷账户」双账户记账。
         * 老数据里一条借贷只落在 accountId 上（没有去向），这里给它补上借贷账户，
         * 使「借出 = 资金账户流出 + 借贷账户应收」「借入 = 资金账户流入 + 借贷账户负债」成立。
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE txn SET transferToAccountId = COALESCE((" +
                        "SELECT a.id FROM account a WHERE a.type = 'LEND' AND (" +
                        "(a.ledgerIdsCsv = '' AND a.ledgerId = txn.ledgerId) OR " +
                        "(',' || a.ledgerIdsCsv || ',') LIKE ('%,' || txn.ledgerId || ',%')" +
                        ") ORDER BY a.id LIMIT 1), 0) " +
                        "WHERE type = 'LEND_BORROW' AND transferToAccountId = 0"
                )
            }
        }

        /** v3 -> v4：账单支持「不计入收支 / 不计入预算」，账单与账户支持软删除（回收站） */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE txn ADD COLUMN excludeFromStats INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE txn ADD COLUMN excludeFromBudget INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE txn ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE account ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v4 -> v5：分类支持预设图标，账单支持「报销 / 退款金额」 */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE category ADD COLUMN iconKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE txn ADD COLUMN refundCents INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v5 -> v6：借贷支持「收回 / 还出」还款流水（记录这笔还款针对哪笔借贷） */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE txn ADD COLUMN settledTxnId INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * v6 -> v7：账户类型支持自定义（N19）。
         * - 新增 account_types 表（按账本一份类型列表）；
         * - 给已有账本播种 5 个预设类型，保证老用户升级后账户页仍能按类型分组；
         * - 账户的 type 列保持不变（仍是 TEXT），只是语义从「枚举名」改成「类型名」，
         *   用 CASE 回填老数据，账户与金额都不动。
         */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS account_types (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "ledgerId INTEGER NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "sortOrder INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO account_types (ledgerId, name, sortOrder) " +
                        "SELECT l.id, t.name, t.sortOrder FROM ledger l CROSS JOIN (" +
                        "SELECT '网络账户' AS name, 0 AS sortOrder " +
                        "UNION ALL SELECT '银行卡', 1 " +
                        "UNION ALL SELECT '现金与储值', 2 " +
                        "UNION ALL SELECT '借贷', 3 " +
                        "UNION ALL SELECT '其他', 4) t"
                )
                db.execSQL(
                    "UPDATE account SET type = CASE type " +
                        "WHEN 'ALIPAY' THEN '网络账户' " +
                        "WHEN 'WECHAT' THEN '网络账户' " +
                        "WHEN 'BANK_CARD' THEN '银行卡' " +
                        "WHEN 'CREDIT_CARD' THEN '银行卡' " +
                        "WHEN 'CASH' THEN '现金与储值' " +
                        "WHEN 'STORED_VALUE' THEN '现金与储值' " +
                        "WHEN 'LEND' THEN '借贷' " +
                        "WHEN 'OTHER' THEN '其他' " +
                        "ELSE type END"
                )
            }
        }

        /**
         * v7 -> v8：互转支持子类型（N26）、分类支持隐藏（N27）。
         * - 新增 transfer_kinds 表（按账本一份胶囊列表），给已有账本播种 4 个预设；
         * - txn 增加 transferKind 列，老账单默认「互转」，语义不变、金额不动；
         * - category 增加 hidden 列，默认 false（全部可见）。
         * 纯新增列/表，无重建表、无数据丢失。
         */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE txn ADD COLUMN transferKind TEXT NOT NULL DEFAULT '互转'")
                db.execSQL("ALTER TABLE category ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS transfer_kinds (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "ledgerId INTEGER NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "sortOrder INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO transfer_kinds (ledgerId, name, sortOrder) " +
                        "SELECT l.id, t.name, t.sortOrder FROM ledger l CROSS JOIN (" +
                        "SELECT '互转' AS name, 0 AS sortOrder " +
                        "UNION ALL SELECT '还款', 1 " +
                        "UNION ALL SELECT '理财买入', 2 " +
                        "UNION ALL SELECT '理财赎回', 3) t"
                )
            }
        }

        /**
         * v8 -> v9：自定义预算（N30）。
         * 只新增 budgets 表（自定义事项 + 自定义时间段的预算定义），
         * 不重建任何已有表、不改动任何历史数据，升级安装不丢数据。
         * 列结构与 Room 由 [Budget] 实体生成的建表语句严格对齐（无 DEFAULT，布尔存 INTEGER）。
         */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS budgets (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "ledgerId INTEGER NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "startMillis INTEGER NOT NULL, " +
                        "endMillis INTEGER NOT NULL, " +
                        "amountCents INTEGER NOT NULL, " +
                        "direction INTEGER NOT NULL, " +
                        "categoryId INTEGER NOT NULL, " +
                        "accountId INTEGER NOT NULL, " +
                        "keyword TEXT NOT NULL, " +
                        "enabled INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL)"
                )
            }
        }

        /**
         * v9 -> v10：标签（N38）。
         * 只新增 tags（按账本的标签列表）与 txn_tags（账单-标签多对多关联）两张表，
         * 不重建任何已有表、不改动任何历史数据，升级安装不丢数据（禁止清库升级）。
         * 列结构与 Room 由 [TagEntity] / [TxnTagEntity] 生成的建表语句严格对齐：
         * 无 DEFAULT、布尔不存在、关联表用复合主键 PRIMARY KEY(txnId, tagId)。
         */
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS tags (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "ledgerId INTEGER NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "sortOrder INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS txn_tags (" +
                        "txnId INTEGER NOT NULL, " +
                        "tagId INTEGER NOT NULL, " +
                        "PRIMARY KEY(txnId, tagId))"
                )
            }
        }

        /**
         * v10 -> v11：手续费 / 优惠（N40）+ 临时预算规划（N41，v13 已随功能下线删除）。
         * - txn 增加 feeCents / discountCents 两列，老账单默认 0（口径不变、金额不动）；
         * - 新增 temp_budgets 表（该表在 MIGRATION_12_13 里被删除）。
         * 纯新增列 / 表，不重建任何已有表、不改动任何历史数据（禁止清库升级）。
         * 列结构与 Room 由 [Txn] 生成的建表语句严格对齐。
         */
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE txn ADD COLUMN feeCents INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE txn ADD COLUMN discountCents INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS temp_budgets (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "ledgerId INTEGER NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "amountCents INTEGER NOT NULL, " +
                        "plannedAtMillis INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL)"
                )
            }
        }

        /**
         * v11 -> v12：应收应付（N44）。
         * 只新增 receivables 一张表，不重建任何已有表、不改动任何历史数据（禁止清库升级）。
         * 列结构与 Room 由 [ArAp] 实体生成的建表语句严格对齐：
         * 无 DEFAULT；两个枚举（direction / status）按 Room 的约定存 TEXT（枚举名）。
         */
        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS receivables (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "ledgerId INTEGER NOT NULL, " +
                        "direction TEXT NOT NULL, " +
                        "status TEXT NOT NULL, " +
                        "amountCents INTEGER NOT NULL, " +
                        "categoryId INTEGER NOT NULL, " +
                        "accountId INTEGER NOT NULL, " +
                        "counterparty TEXT NOT NULL, " +
                        "note TEXT NOT NULL, " +
                        "dateMillis INTEGER NOT NULL, " +
                        "settledAt INTEGER NOT NULL, " +
                        "settledTxnId INTEGER NOT NULL, " +
                        "settledCents INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL)"
                )
            }
        }

        /**
         * v12 -> v13：临时预算规划功能下线（N41 被应收应付完全替代）。
         * 只删除该功能自有的 temp_budgets 表，**不触碰任何其它表与历史账单数据**（禁止清库升级）。
         * receivables 表结构不变，因此这里不重建它。
         */
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS temp_budgets")
            }
        }

        /**
         * v13 -> v14：信用卡还款日与提醒（N52）。
         * account 增加两列，老账户默认 0 / 关闭（等于功能未设置，行为不变）；
         * 纯新增列，不重建任何已有表、不动历史数据（禁止清库升级）。
         */
        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE account ADD COLUMN creditDueDay INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE account ADD COLUMN creditRemind INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * v14 -> v15：账单小票 / 凭证照片（N56）。
         * 只新增 receipt_photos 一张表，不重建任何已有表、不改动任何历史数据（禁止清库升级）。
         * 照片文件本身在 App 私有目录（files/receipts/<txnId>/），库里只存路径。
         * 列结构与 Room 由 [ReceiptPhoto] 实体生成的建表语句严格对齐（无 DEFAULT）。
         */
        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS receipt_photos (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "txnId INTEGER NOT NULL, " +
                        "filePath TEXT NOT NULL, " +
                        "createdAt INTEGER NOT NULL)"
                )
            }
        }

        /**
         * v15 -> v16：账本软删除（N59）+ 查询索引（N60）。
         * - ledger 增加 deletedAt 列：删除账本改为进回收站（30 天可还原），
         *   账本下的账单 / 账户 / 分类原样保留；彻底删除才级联清空；
         * - 新建 4 个索引（CREATE INDEX 不重建表、不动数据）：
         *   txn(ledgerId, dateMillis) / txn(ledgerId, deletedAt) / txn(ruleId) /
         *   account(ledgerId, deletedAt) / receipt_photos(txnId)。
         *   索引名必须与 Room 按实体注解生成的完全一致（index_<表>_<列...>），
         *   否则升级后 schema 校验会失败——这一点由迁移测试兜底。
         */
        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ledger ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_txn_ledgerId_dateMillis ON txn(ledgerId, dateMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_txn_ledgerId_deletedAt ON txn(ledgerId, deletedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_txn_ruleId ON txn(ruleId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_account_ledgerId_deletedAt ON account(ledgerId, deletedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_receipt_photos_txnId ON receipt_photos(txnId)")
            }
        }

        /**
         * v16 -> v17：账户 ↔ 账本关系表（P2-2）。
         * 新增 account_ledgers 表，并把老数据里的 ledgerIdsCsv 回填进去
         * （空 CSV → 只关联自己的 ledgerId；非空 → 递归拆串，过滤空段与非正数）。
         * account.ledgerIdsCsv 列**保留不动**（备份兼容 + 回填源），不清库、不动历史数据。
         */
        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS account_ledgers (" +
                        "accountId INTEGER NOT NULL, " +
                        "ledgerId INTEGER NOT NULL, " +
                        "PRIMARY KEY(accountId, ledgerId))"
                )
                AccountLedgerSync.sync(db)
            }
        }

        /**
         * v18：账户加卡面样式。
         *
         * 只加一列、给默认值 0（自动分配），老账户全部落到「自动」，
         * 用户进详情页看到的是按类型推出来的卡面，不会突然全变成同一张。
         */
        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE account ADD COLUMN cardStyle INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * v19：账户加自定义卡面色。默认 0（= 走预设样式），老账户不受影响。
         */
        private val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE account ADD COLUMN cardColorArgb INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v20：账户加卡号（可空，只用于卡面展示） */
        private val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE account ADD COLUMN cardNumber TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v21：账户加卡面图片路径（相对路径，空 = 用渐变样式） */
        private val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE account ADD COLUMN cardImagePath TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v22：账户加卡面纹理（-1 = 跟随样式自动） */
        private val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE account ADD COLUMN cardTexture INTEGER NOT NULL DEFAULT -1")
            }
        }

        /**
         * v23：账单加商家 `merchant`（N61，v2.37.0）。
         *
         * 只加一列、默认空串 —— 老账单全部落到「没填商家」，金额与统计口径一律不动。
         * 不重建表、不清库（禁止清库升级）。这一列只做维度统计与搜索命中，
         * 不参与 `effectiveCents` / `countsInStats` 的任何判断。
         */
        private val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE txn ADD COLUMN merchant TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * v24：信用卡额度 / 账单日（§4.2）+ 预算周期化 / 结转 / 层级（§8.2）。
         *
         * 五列全部带默认值，纯增量：
         * - 老账户 `creditLimitCents = 0`、`creditStatementDay = 0`（都表示「没设」），
         *   卡面不会凭空多出「可用额度」这种假数字；
         * - 老预算 `recurKind = 0`（不循环）、`carryOver = false`、`parentId = 0`（顶层），
         *   行为与升级前完全一致。
         *
         * 不重建表、不清库。
         */
        private val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE account ADD COLUMN creditLimitCents INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE account ADD COLUMN creditStatementDay INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE budgets ADD COLUMN recurKind INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE budgets ADD COLUMN carryOver INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE budgets ADD COLUMN parentId INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v24 -> v25：新增记账模板表（纯新增，不动任何既有表） */
        private val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bill_template` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`ledgerId` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`amountCents` INTEGER NOT NULL, " +
                        "`categoryId` INTEGER NOT NULL, " +
                        "`accountId` INTEGER NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`merchant` TEXT NOT NULL, " +
                        "`tagIdsCsv` TEXT NOT NULL, " +
                        "`pinned` INTEGER NOT NULL, " +
                        "`useCount` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bill_template_ledgerId` ON `bill_template` (`ledgerId`)")
            }
        }

        /**
         * v25 -> v26：标签颜色（§3.3）+ 互转实际到账金额（§3.3 跨行手续费）。
         *
         * 两列都带默认值，纯增量、不重建表：
         * - `tags.colorIndex = 0` 就是升级前统一的青色，老标签不会突然变色；
         * - `txn.toAmountCents = 0` 表示「到账 = 转出」，与升级前完全一致，
         *   所有历史互转的余额不会被迁移改动。
         */
        private val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tags ADD COLUMN colorIndex INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE txn ADD COLUMN toAmountCents INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * v26 -> v27：模板记住口径开关与退款 / 手续费 / 优惠（v2.50.0）。
         *
         * 五列全部带默认值，纯增量：
         * - 老模板 `excludeFromStats / excludeFromBudget = false`、三项金额 `= 0`，
         *   套用时行为与升级前**完全一致**（不会凭空把房租变成「不计入收支」）；
         * - 不重建表、不清库。模板本来就只是「上一次怎么记」，升级不该改写它。
         */
        private val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bill_template ADD COLUMN excludeFromStats INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE bill_template ADD COLUMN excludeFromBudget INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE bill_template ADD COLUMN refundCents INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE bill_template ADD COLUMN feeCents INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE bill_template ADD COLUMN discountCents INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        /**
         * 库是否已就绪（S1：启动优化）。
         * 实例创建出来（含升级后的完整迁移链跑完）才为 true；启动屏靠它决定要不要继续展示。
         */
        val isReady: Boolean get() = instance != null

        /**
         * v27 -> v28：攒钱计划（v2.64.0，纯新增表）。
         *
         * 只建表、不动任何已有数据。老库升级后攒钱计划列表为空，
         * 首页那张卡回到「规划第一笔」的状态 —— 与从没建过计划等价。
         */
        private val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS saving_plan (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "ledgerId INTEGER NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "targetCents INTEGER NOT NULL, " +
                        "startMillis INTEGER NOT NULL, " +
                        "endMillis INTEGER NOT NULL, " +
                        "targetDateMillis INTEGER NOT NULL, " +
                        "categoryIdsCsv TEXT NOT NULL, " +
                        "toAccountIdsCsv TEXT NOT NULL, " +
                        "includeIncome INTEGER NOT NULL, " +
                        "includeTransfer INTEGER NOT NULL, " +
                        "note TEXT NOT NULL, " +
                        "done INTEGER NOT NULL, " +
                        "doneAtMillis INTEGER NOT NULL, " +
                        "sortOrder INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_saving_plan_ledgerId ON saving_plan (ledgerId)")
            }
        }

        /**
         * v28 -> v29：报销管理（v2.69.0）。
         *
         * 只建两张表 + 给 txn 加一列「累计已报金额」，不动任何已有数据。
         * 老库升级后待报销列表就是「全部历史支出」，与从没报过销等价。
         *
         * 「报销款」这个收入分类**不在这里播种**：第一次真正报销时由
         * `Repository.ensureReimburseCategory` 现建。给从不报销的人凭空多一个分类，
         * 比省一次查询更讨嫌。
         */
        private val MIGRATION_28_29 = object : Migration(28, 29) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE txn ADD COLUMN reimbursedCents INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS reimburse (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "ledgerId INTEGER NOT NULL, " +
                        "title TEXT NOT NULL, " +
                        "accountId INTEGER NOT NULL, " +
                        "amountCents INTEGER NOT NULL, " +
                        "dateMillis INTEGER NOT NULL, " +
                        "txnId INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_reimburse_ledgerId_dateMillis " +
                        "ON reimburse (ledgerId, dateMillis)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS reimburse_item (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "reimburseId INTEGER NOT NULL, " +
                        "txnId INTEGER NOT NULL, " +
                        "amountCents INTEGER NOT NULL, " +
                        "sourceCents INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_reimburse_item_reimburseId " +
                        "ON reimburse_item (reimburseId)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_reimburse_item_txnId " +
                        "ON reimburse_item (txnId)"
                )
            }
        }

        /**
         * v2.71.0：`txn.reimburseMarked`（记一笔里那颗「待报销」胶囊）。
         *
         * 纯增量：老账单恒 0（从没打过标记）。**不要**把 `reimbursedCents > 0` 反推成
         * 已标记 —— 那是「已经报过」的结果，标记是「还没报、先攒着」的意图，语义相反。
         */
        private val MIGRATION_29_30 = object : Migration(29, 30) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE txn ADD COLUMN reimburseMarked INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * v30 -> v31：投资理财账户的持仓表，并给已有账本补上「投资理财」账户类型。
         *
         * 类型补在 sortOrder = 99（最后），不抢现有分组的位置 —— 用户要放前面，
         * 去账户页用自己的账户排序调即可（用户明确要求「不锁定在顶部」）。
         * 已经手动建过同名类型的账本跳过，不会因为升级多出一个重复分组。
         */
        private val MIGRATION_30_31 = object : Migration(30, 31) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `holding` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`ledgerId` INTEGER NOT NULL, " +
                        "`accountId` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`code` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`units` REAL NOT NULL, " +
                        "`costCents` INTEGER NOT NULL, " +
                        "`netValue` REAL NOT NULL, " +
                        "`valueCents` INTEGER NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_holding_accountId` ON `holding` (`accountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_holding_ledgerId` ON `holding` (`ledgerId`)")
                db.execSQL(
                    "INSERT INTO account_types (ledgerId, name, sortOrder) " +
                        "SELECT id, '投资理财', 99 FROM ledger " +
                        "WHERE NOT EXISTS (SELECT 1 FROM account_types t " +
                        "WHERE t.ledgerId = ledger.id AND t.name = '投资理财')"
                )
            }
        }

        /**
         * v31 -> v32：定投计划表（v2.77.0）。
         *
         * 只建表 + 两个索引，不动已有数据：老用户的持仓、账本、账单一条都不碰。
         * 定投计划是纯新增功能，升级后默认没有任何计划。
         */
        private val MIGRATION_31_32 = object : Migration(31, 32) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `auto_invest` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`ledgerId` INTEGER NOT NULL, " +
                        "`holdingId` INTEGER NOT NULL, " +
                        "`amountCents` INTEGER NOT NULL, " +
                        "`period` TEXT NOT NULL, " +
                        "`dayOfPeriod` INTEGER NOT NULL, " +
                        "`allowOverdraft` INTEGER NOT NULL, " +
                        "`enabled` INTEGER NOT NULL, " +
                        "`nextAt` INTEGER NOT NULL, " +
                        "`lastRunAt` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_auto_invest_holdingId` ON `auto_invest` (`holdingId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_auto_invest_ledgerId` ON `auto_invest` (`ledgerId`)")
            }
        }

        /** v32 -> v33：持仓（子账户）操作流水 */
        private val MIGRATION_32_33 = object : Migration(32, 33) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `holding_log` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`ledgerId` INTEGER NOT NULL, " +
                        "`accountId` INTEGER NOT NULL, " +
                        "`holdingId` INTEGER NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`amountCents` INTEGER NOT NULL, " +
                        "`unitsDelta` REAL NOT NULL, " +
                        "`netValue` REAL NOT NULL, " +
                        "`valueAfter` INTEGER NOT NULL, " +
                        "`costAfter` INTEGER NOT NULL, " +
                        "`gainCents` INTEGER NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`dateMillis` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_holding_log_holdingId` ON `holding_log` (`holdingId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_holding_log_ledgerId` ON `holding_log` (`ledgerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_holding_log_accountId` ON `holding_log` (`accountId`)")
            }
        }

        /** v33 -> v34：流水可改（重放锚点）+ 账单反查持仓流水 */
        private val MIGRATION_33_34 = object : Migration(33, 34) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `txn` ADD COLUMN `holdingLogId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `holding_log` ADD COLUMN `unitsAfter` REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `holding_log` ADD COLUMN `toAccountId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `holding_log` ADD COLUMN `allOut` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v34 -> v35：基金分组（和账户分类同构），持仓挂 groupId */
        private val MIGRATION_34_35 = object : Migration(34, 35) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `holding_groups` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`ledgerId` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_holding_groups_ledgerId` ON `holding_groups` (`ledgerId`)")
                db.execSQL("ALTER TABLE `holding` ADD COLUMN `groupId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `holding_log` ADD COLUMN `costOverride` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * v35 -> v36：随手记（= 记账模板）加手动顺序 `sortOrder`。
         *
         * 默认 0，老用户一条 SQL 都不用补：DAO 的排序是 `sortOrder ASC, pinned DESC,
         * useCount DESC, createdAt DESC`，全是 0 时与 v35 的顺序完全一致。
         */
        private val MIGRATION_35_36 = object : Migration(35, 36) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `bill_template` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * 全部迁移（N60：迁移测试用）。
         * 与下面 [get] 里 addMigrations 的顺序、内容保持一致——测试靠它把库从旧版本
         * 一级级升到最新，任何一条手写 SQL 出错都会在测试里炸出来。
         */
        val allMigrations: List<Migration> = listOf(
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
            MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11,
            MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15,
            MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21,
            MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27,
            MIGRATION_27_28, MIGRATION_28_29, MIGRATION_29_30, MIGRATION_30_31, MIGRATION_31_32, MIGRATION_32_33, MIGRATION_33_34, MIGRATION_34_35,
            MIGRATION_35_36
        )

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                ).addMigrations(
                    MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
                    MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11,
                    MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15,
                    MIGRATION_15_16, MIGRATION_16_17,
                    MIGRATION_17_18,
                    MIGRATION_18_19,
                    MIGRATION_19_20,
                    MIGRATION_20_21,
                    MIGRATION_21_22,
                    MIGRATION_22_23,
                    MIGRATION_23_24,
                    MIGRATION_24_25,
                    MIGRATION_25_26,
                    MIGRATION_26_27,
                    MIGRATION_27_28,
                    MIGRATION_28_29,
                    MIGRATION_29_30,
                    MIGRATION_30_31,
                    MIGRATION_31_32,
                    MIGRATION_32_33,
                    MIGRATION_33_34,
                    MIGRATION_34_35,
                    MIGRATION_35_36
                ).build()
                    .also { instance = it }
            }

        /** 恢复备份时需要关闭并重开数据库 */
        fun closeInstance() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
        }
    }
}
