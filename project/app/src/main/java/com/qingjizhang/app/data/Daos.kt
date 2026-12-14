package com.qingjizhang.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * 月度预算已用（v2.74.0 提到文件级常量）。
 *
 * Flow 版（首页 / 预算页）和一次性版（[BudgetReminder]）共用同一句 SQL ——
 * 以前只有 Flow 版，提醒那边为了拿一个数字自己去读整本账，两套口径还有细微差别。
 */
private const val SQL_BUDGET_USED =
    "SELECT COALESCE(SUM(MAX(amountCents - refundCents - discountCents + feeCents, 0)), 0) " +
        "FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0 " +
        "AND dateMillis >= :start AND dateMillis < :end " +
        "AND type = 'EXPENSE' AND excludeFromBudget = 0 " +
        "AND accountId NOT IN (:excludedAccountIds)"

@Dao
interface LedgerDao {
    @Query("SELECT * FROM ledger WHERE deletedAt = 0 ORDER BY isDefault DESC, id ASC")
    fun observeAll(): Flow<List<Ledger>>

    @Query("SELECT * FROM ledger WHERE deletedAt = 0 ORDER BY isDefault DESC, id ASC")
    suspend fun all(): List<Ledger>

    @Query("SELECT * FROM ledger WHERE id = :id")
    suspend fun byId(id: Long): Ledger?

    @Query("SELECT COUNT(*) FROM ledger WHERE deletedAt = 0")
    suspend fun count(): Int

    @Insert
    suspend fun insert(ledger: Ledger): Long

    @Update
    suspend fun update(ledger: Ledger)

    @Delete
    suspend fun delete(ledger: Ledger)

    @Query("UPDATE ledger SET monthlyBudgetCents = :cents WHERE id = :id")
    suspend fun setBudget(id: Long, cents: Long)

    // ---------- 回收站（N59：删除账本改软删除） ----------

    /** 回收站里的账本（软删除过的），数据都还在，可还原 */
    @Query("SELECT * FROM ledger WHERE deletedAt > 0 ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<Ledger>>

    @Query("SELECT * FROM ledger WHERE deletedAt > 0 ORDER BY deletedAt DESC")
    suspend fun trash(): List<Ledger>

    @Query("UPDATE ledger SET deletedAt = :at WHERE id = :id")
    suspend fun setDeletedAt(id: Long, at: Long)

    @Query("SELECT * FROM ledger WHERE deletedAt > 0 AND deletedAt < :before")
    suspend fun expiredTrash(before: Long): List<Ledger>

    @Query("DELETE FROM ledger WHERE id = :id")
    suspend fun purgeById(id: Long)
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM account WHERE ledgerId = :ledgerId AND deletedAt = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeByLedger(ledgerId: Long): Flow<List<Account>>

    /** 账户可跨账本使用，所以先全部取出，再按 ledgerIdsCsv 在内存里过滤 */
    @Query("SELECT * FROM account WHERE deletedAt = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<Account>>

    /**
     * P2-2：某个账本可用的账户（含跨账本共用的）。
     * 走 account_ledgers 关系表（IN 子查询），不再把整表读回来在内存里按 CSV 过滤。
     * 关系表由 [AccountLedgerSync] 从 ledgerIdsCsv 幂等同步维护。
     */
    @Query(
        "SELECT * FROM account WHERE deletedAt = 0 AND " +
            "id IN (SELECT accountId FROM account_ledgers WHERE ledgerId = :ledgerId) " +
            "ORDER BY sortOrder ASC, id ASC"
    )
    fun observeForLedger(ledgerId: Long): Flow<List<Account>>

    /** [observeForLedger] 的一次性版本（小组件刷新用） */
    @Query(
        "SELECT * FROM account WHERE deletedAt = 0 AND " +
            "id IN (SELECT accountId FROM account_ledgers WHERE ledgerId = :ledgerId) " +
            "ORDER BY sortOrder ASC, id ASC"
    )
    suspend fun forLedger(ledgerId: Long): List<Account>

    @Query("SELECT * FROM account WHERE deletedAt = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun all(): List<Account>

    @Query("SELECT * FROM account WHERE ledgerId = :ledgerId AND deletedAt = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun byLedger(ledgerId: Long): List<Account>

    @Query("SELECT * FROM account WHERE id = :id")
    suspend fun byId(id: Long): Account?

    @Query("SELECT COUNT(*) FROM account WHERE ledgerId = :ledgerId AND deletedAt = 0")
    suspend fun count(ledgerId: Long): Int

    // ---------- 回收站 ----------

    /** 回收站里的账户（软删除过的） */
    @Query("SELECT * FROM account WHERE deletedAt > 0 ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<Account>>

    @Query("SELECT * FROM account WHERE deletedAt > 0 ORDER BY deletedAt DESC")
    suspend fun trash(): List<Account>

    @Query("UPDATE account SET deletedAt = :at WHERE id = :id")
    suspend fun setDeletedAt(id: Long, at: Long)

    /** 超过保留期的账户：这里只是查出来，具体删除交给 Repository 处理 */
    @Query("SELECT * FROM account WHERE deletedAt > 0 AND deletedAt < :before")
    suspend fun expiredTrash(before: Long): List<Account>

    @Query("DELETE FROM account WHERE id = :id")
    suspend fun purgeById(id: Long)

    @Insert
    suspend fun insert(account: Account): Long

    @Insert
    suspend fun insertAll(accounts: List<Account>)

    @Update
    suspend fun update(account: Account)

    /** 批量更新（账户排序时一次写回顺序，避免逐个提交） */
    @Update
    suspend fun updateAll(accounts: List<Account>)

    @Delete
    suspend fun delete(account: Account)

    @Query("DELETE FROM account WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)

    /**
     * 账户类型改名 / 删除时，把该类型下的账户一次性归到新的类型名。
     * 账户可跨账本共用，所以这里按「ledgerIdsCsv 命中当前账本」来判断，
     * 与 Account.appliesTo 的口径保持一致（csv 为空表示只属于 ledgerId 那个账本）。
     */
    @Query(
        "UPDATE account SET type = :newName WHERE type = :oldName AND (" +
            "(ledgerIdsCsv = '' AND ledgerId = :ledgerId) OR " +
            "(',' || ledgerIdsCsv || ',') LIKE ('%,' || :ledgerId || ',%'))"
    )
    suspend fun renameTypeByLedger(ledgerId: Long, oldName: String, newName: String)
}

@Dao
interface AccountTypeDao {
    @Query("SELECT * FROM account_types WHERE ledgerId = :ledgerId ORDER BY sortOrder ASC, id ASC")
    fun observeByLedger(ledgerId: Long): Flow<List<AccountTypeEntity>>

    @Query("SELECT * FROM account_types WHERE ledgerId = :ledgerId ORDER BY sortOrder ASC, id ASC")
    suspend fun byLedger(ledgerId: Long): List<AccountTypeEntity>

    @Query("SELECT COUNT(*) FROM account_types WHERE ledgerId = :ledgerId")
    suspend fun count(ledgerId: Long): Int

    @Insert
    suspend fun insert(type: AccountTypeEntity): Long

    @Insert
    suspend fun insertAll(types: List<AccountTypeEntity>)

    @Query("UPDATE account_types SET name = :newName WHERE ledgerId = :ledgerId AND name = :oldName")
    suspend fun rename(ledgerId: Long, oldName: String, newName: String)

    /** v2.9.1v1：账户类型排序（逐条改写 sortOrder） */
    @Update
    suspend fun update(type: AccountTypeEntity)

    @Delete
    suspend fun delete(type: AccountTypeEntity)

    @Query("DELETE FROM account_types WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)
}

@Dao
interface TransferKindDao {
    @Query("SELECT * FROM transfer_kinds WHERE ledgerId = :ledgerId ORDER BY sortOrder ASC, id ASC")
    fun observeByLedger(ledgerId: Long): Flow<List<TransferKindEntity>>

    @Query("SELECT * FROM transfer_kinds WHERE ledgerId = :ledgerId ORDER BY sortOrder ASC, id ASC")
    suspend fun byLedger(ledgerId: Long): List<TransferKindEntity>

    @Query("SELECT COUNT(*) FROM transfer_kinds WHERE ledgerId = :ledgerId")
    suspend fun count(ledgerId: Long): Int

    @Insert
    suspend fun insert(kind: TransferKindEntity): Long

    @Insert
    suspend fun insertAll(kinds: List<TransferKindEntity>)

    @Query("UPDATE transfer_kinds SET name = :newName WHERE ledgerId = :ledgerId AND name = :oldName")
    suspend fun rename(ledgerId: Long, oldName: String, newName: String)

    @Delete
    suspend fun delete(kind: TransferKindEntity)

    @Query("DELETE FROM transfer_kinds WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)
}

/**
 * 标签（N38）：按账本自定义标签 + 账单-标签多对多关联。
 * 标签与关联表都按本工程惯例不建外键，删除时由 Repository 负责清理关联行。
 */
@Dao
interface TagDao {
    @Query("SELECT * FROM tags WHERE ledgerId = :ledgerId ORDER BY sortOrder ASC, id ASC")
    fun observeByLedger(ledgerId: Long): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags WHERE ledgerId = :ledgerId ORDER BY sortOrder ASC, id ASC")
    suspend fun byLedger(ledgerId: Long): List<TagEntity>

    @Query("SELECT COUNT(*) FROM tags WHERE ledgerId = :ledgerId")
    suspend fun count(ledgerId: Long): Int

    @Insert
    suspend fun insert(tag: TagEntity): Long

    @Insert
    suspend fun insertAll(tags: List<TagEntity>)

    @Query("UPDATE tags SET name = :newName WHERE ledgerId = :ledgerId AND name = :oldName")
    suspend fun rename(ledgerId: Long, oldName: String, newName: String)

    /** v2.43.0：改标签颜色（只动展示，账单关联与统计都不受影响） */
    @Query("UPDATE tags SET colorIndex = :colorIndex WHERE id = :tagId")
    suspend fun setColor(tagId: Long, colorIndex: Int)

    @Delete
    suspend fun delete(tag: TagEntity)

    @Query("DELETE FROM tags WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)

    // ---------- 账单-标签关联 ----------

    /** 某笔账单已选的标签 id */
    @Query("SELECT tagId FROM txn_tags WHERE txnId = :txnId")
    suspend fun tagIdsOf(txnId: Long): List<Long>

    /** 重写某笔账单的标签前先清空旧关联（与批量插入同一事务） */
    @Query("DELETE FROM txn_tags WHERE txnId = :txnId")
    suspend fun clearTxnTags(txnId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLinks(links: List<TxnTagEntity>)

    @Query("DELETE FROM txn_tags WHERE tagId = :tagId")
    suspend fun deleteLinksByTag(tagId: Long)

    @Query("DELETE FROM txn_tags WHERE tagId IN (SELECT id FROM tags WHERE ledgerId = :ledgerId)")
    suspend fun deleteLinksByLedger(ledgerId: Long)

    /**
     * 当前账本全部账单的「账单 id + 标签名」：列表展示一次性取完，
     * 避免逐行查询（与借贷未结金额 outstandingMap 同一思路）。
     * 已进回收站的账单不参与（列表里也看不到它们）。
     */
    @Query(
        "SELECT tt.txnId AS txnId, t.name AS name FROM txn_tags tt " +
            "INNER JOIN tags t ON t.id = tt.tagId " +
            "INNER JOIN txn x ON x.id = tt.txnId " +
            "WHERE x.ledgerId = :ledgerId AND x.deletedAt = 0 " +
            "ORDER BY t.sortOrder ASC, t.id ASC"
    )
    fun observeTagNamesByLedger(ledgerId: Long): Flow<List<TxnTagName>>

    /**
     * v2.40.0 · §8.1：当前账本「账单 id + 标签 id」，给搜索的标签筛选按 id 匹配用。
     * 与上面那条同源同口径（已进回收站的不算），只是投影成 id 而不是名字 ——
     * 按名字匹配的话，标签一改名，存下来的智能账单就悄悄失效了。
     */
    @Query(
        "SELECT tt.txnId AS txnId, tt.tagId AS tagId FROM txn_tags tt " +
            "INNER JOIN txn x ON x.id = tt.txnId " +
            "WHERE x.ledgerId = :ledgerId AND x.deletedAt = 0"
    )
    fun observeTagIdsByLedger(ledgerId: Long): Flow<List<TxnTagId>>
}

@Dao
interface BudgetDao {
    /** 当前账本的自定义预算（N30）：启用的在前，再按创建顺序 */
    @Query("SELECT * FROM budgets WHERE ledgerId = :ledgerId ORDER BY enabled DESC, createdAt ASC, id ASC")
    fun observeByLedger(ledgerId: Long): Flow<List<Budget>>

    @Query("SELECT * FROM budgets WHERE ledgerId = :ledgerId ORDER BY enabled DESC, createdAt ASC, id ASC")
    suspend fun byLedger(ledgerId: Long): List<Budget>

    @Insert
    suspend fun insert(budget: Budget): Long

    @Update
    suspend fun update(budget: Budget)

    @Query("UPDATE budgets SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Delete
    suspend fun delete(budget: Budget)

    @Query("DELETE FROM budgets WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)

    /**
     * v2.86.1：绑定的分类不存在了 —— **整条预算删掉**。
     *
     * 不能把 `categoryId` 清成 0：0 在这个表里表示「不限分类的时段预算」，
     * 一条分类预算会静悄悄变成另一条预算，用户看到的是一笔根本没设过的额度。
     */
    @Query("DELETE FROM budgets WHERE categoryId IN (:ids)")
    suspend fun dropByCategory(ids: List<Long>)

    /** v2.86.1：分类合并 —— 引用改指到合并目标（预算跟着分类走） */
    @Query("UPDATE budgets SET categoryId = :toId WHERE categoryId IN (:ids)")
    suspend fun remapCategory(ids: List<Long>, toId: Long)
}

/**
 * 应收应付（N44 / N45 修正）。
 *
 * 结清（收款 / 付款）时在同一事务里生成真实账单，并把记录**删除**（修正 3）；
 * 只结清一部分的（分批收款 / 付款）保留本行，用 `settledCents` 累计已收 / 已付金额。
 * SQL 都带 `status = 'PENDING'` 条件，避免对同一条记录重复处理。
 */
@Dao
interface ArApDao {
    @Query(
        "SELECT * FROM receivables WHERE ledgerId = :ledgerId AND status = 'PENDING' " +
            "ORDER BY dateMillis DESC, id DESC"
    )
    fun observeByLedger(ledgerId: Long): Flow<List<ArAp>>

    @Insert
    suspend fun insert(item: ArAp): Long

    /** F53：编辑已有应收 / 应付记录 */
    @Update
    suspend fun update(item: ArAp)

    @Delete
    suspend fun delete(item: ArAp)

    /** 整条结清：直接从应收应付列表移除（修正 3），只在主页账单流保留生成的账单 */
    @Query("DELETE FROM receivables WHERE id = :id AND status = 'PENDING'")
    suspend fun deleteById(id: Long)

    /** 部分结清（分批收款 / 付款）：累计已收 / 已付金额，状态保持待收 / 待付 */
    @Query(
        "UPDATE receivables SET settledCents = settledCents + :cents, settledAt = :at, " +
            "settledTxnId = :txnId WHERE id = :id AND status = 'PENDING'"
    )
    suspend fun settlePartial(id: Long, cents: Long, at: Long, txnId: Long)

    @Query("DELETE FROM receivables WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)

    /** v2.86.1：分类被删 —— 清成「未选分类」（0 在这里就是没绑分类，语义正确） */
    @Query("UPDATE receivables SET categoryId = 0 WHERE categoryId IN (:ids)")
    suspend fun clearCategory(ids: List<Long>)

    /** v2.86.1：分类合并 —— 引用改指到合并目标 */
    @Query("UPDATE receivables SET categoryId = :toId WHERE categoryId IN (:ids)")
    suspend fun remapCategory(ids: List<Long>, toId: Long)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category WHERE ledgerId = :ledgerId ORDER BY type ASC, sortOrder ASC, id ASC")
    fun observeByLedger(ledgerId: Long): Flow<List<Category>>

    @Query("SELECT * FROM category WHERE ledgerId = :ledgerId ORDER BY type ASC, sortOrder ASC, id ASC")
    suspend fun byLedger(ledgerId: Long): List<Category>

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun byId(id: Long): Category?

    @Query("SELECT COUNT(*) FROM category WHERE ledgerId = :ledgerId")
    suspend fun count(ledgerId: Long): Int

    @Query("SELECT * FROM category WHERE ledgerId = :ledgerId AND type = :type AND name = :name AND parentId = :parentId LIMIT 1")
    suspend fun findByName(ledgerId: Long, type: CategoryType, name: String, parentId: Long): Category?

    @Insert
    suspend fun insert(category: Category): Long

    @Insert
    suspend fun insertAll(categories: List<Category>)

    @Update
    suspend fun update(category: Category)

    @Delete
    suspend fun delete(category: Category)

    @Query("DELETE FROM category WHERE parentId = :parentId")
    suspend fun deleteChildren(parentId: Long)

    @Query("UPDATE txn SET categoryId = 0 WHERE categoryId = :categoryId")
    suspend fun detachTransactions(categoryId: Long)

    /** 分类合并（N27）：把 A 分类下的账单批量归入 B 分类，之后 A 才能安全删除 */
    @Query("UPDATE txn SET categoryId = :toId WHERE categoryId = :fromId")
    suspend fun reassignTransactions(fromId: Long, toId: Long)

    @Query("UPDATE category SET sortOrder = :order WHERE id = :id")
    suspend fun setSortOrder(id: Long, order: Int)

    @Query("UPDATE category SET hidden = :hidden WHERE id = :id")
    suspend fun setHidden(id: Long, hidden: Boolean)

    @Query("UPDATE category SET parentId = :toId WHERE parentId = :fromId")
    suspend fun reassignChildren(fromId: Long, toId: Long)

    @Query("DELETE FROM category WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)
}

@Dao
interface TxnDao {
    @Query("SELECT * FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0 ORDER BY dateMillis DESC, id DESC")
    fun observeByLedger(ledgerId: Long): Flow<List<Txn>>

    /** 某条持仓流水生成的账单（v2.79.0）：改 / 删流水时按它找到并重写 */
    @Query("SELECT * FROM txn WHERE holdingLogId = :logId ORDER BY id ASC")
    suspend fun byHoldingLog(logId: Long): List<Txn>

    @Query("DELETE FROM txn WHERE holdingLogId = :logId")
    suspend fun deleteByHoldingLog(logId: Long)

    /**
     * 首页「最近几笔」（v2.49.0 · 性能）。
     *
     * 首页只摆 5 笔，却一直订阅着 [observeByLedger] 那条全量 Flow —— 每记一笔都要把
     * 整本账（几千行）读进内存、再 `take(5)` 丢掉剩下的。改成 SQL `LIMIT` 之后，
     * 冷启首帧与每次保存的重读都只碰 8 行（多取 3 行留给「同一天分组」的边界）。
     */
    @Query(
        "SELECT * FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0 " +
            "ORDER BY dateMillis DESC, id DESC LIMIT :limit"
    )
    fun observeRecent(ledgerId: Long, limit: Int): Flow<List<Txn>>

    /** 「更多明细（共 N 笔）」只要一个数字，不必把行读出来 */
    @Query("SELECT COUNT(*) FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0")
    fun observeCount(ledgerId: Long): Flow<Int>

    @Query("SELECT * FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0 ORDER BY dateMillis DESC, id DESC")
    suspend fun byLedger(ledgerId: Long): List<Txn>

    /**
     * 备注记忆（v2.26.0：SQL 聚合）。
     *
     * 原来是「在已加载的全量账单上 groupBy」，每记一笔都要把整本账扫一遍；几千笔时
     * 每保存一笔都白扫一次，结果还只是几十个备注。改成 GROUP BY 之后由 SQLite 处理，
     * 排序语义与原内存实现完全一致（最近使用 → 使用次数）。
     */
    @Query(
        "SELECT note, MAX(dateMillis) AS lastAt, COUNT(*) AS useCount " +
            "FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0 AND note != '' " +
            "GROUP BY note ORDER BY lastAt DESC, useCount DESC LIMIT :limit"
    )
    fun observeNoteHistory(ledgerId: Long, limit: Int): Flow<List<NoteStat>>

    /**
     * 商家记忆（v2.37.0）：与备注记忆同一套聚合方式，只是列换成 `merchant`。
     * 记一笔里点「商家」胶囊时按它给候选（最近用过的排前面），不用用户每次重打店名。
     */
    @Query(
        "SELECT merchant, MAX(dateMillis) AS lastAt, COUNT(*) AS useCount " +
            "FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0 AND merchant != '' " +
            "GROUP BY merchant ORDER BY lastAt DESC, useCount DESC LIMIT :limit"
    )
    fun observeMerchantHistory(ledgerId: Long, limit: Int): Flow<List<MerchantStat>>

    /** v2.9.0：空库判断（自动备份不该给一笔账都没有的库产生备份） */
    @Query("SELECT COUNT(*) FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0")
    suspend fun countLive(ledgerId: Long): Int

    // ---------- 统计聚合（N60：SQL 下推，账单量大时不再全量读内存重算） ----------

    /**
     * 当月收入 / 支出合计（首页用）。
     * 口径与 Repository.countsInStats / effectiveCents 严格一致：
     * 只算收入 / 支出、排除「不计入收支」、按实计金额（金额−退款−优惠+手续费，下限 0）、
     * 排除「不计入净资产」账户名下的流水。excludedAccountIds 为空时调用方传哨兵 -1
     * （NOT IN (-1) 恒真），避免空集合 IN 的兼容性问题。
     */
    @Query(
        "SELECT " +
            "COALESCE(SUM(CASE WHEN type = 'INCOME' THEN MAX(amountCents - discountCents + feeCents - CASE WHEN :refundAsIncome THEN 0 ELSE refundCents END, 0) " +
            "WHEN :refundAsIncome THEN refundCents ELSE 0 END), 0) AS incomeCents, " +
            "COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN MAX(amountCents - discountCents + feeCents - CASE WHEN :refundAsIncome THEN 0 ELSE refundCents END, 0) ELSE 0 END), 0) AS expenseCents " +
            "FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0 " +
            "AND dateMillis >= :start AND dateMillis < :end " +
            "AND excludeFromStats = 0 AND type IN ('EXPENSE', 'INCOME') " +
            "AND accountId NOT IN (:excludedAccountIds)"
    )
    fun observeMonthIncomeExpense(
        ledgerId: Long,
        start: Long,
        end: Long,
        excludedAccountIds: Set<Long>,
        refundAsIncome: Boolean = false
    ): Flow<MonthSum>

    /**
     * 当月预算已用（月度预算口径）：只算支出、排除「不计入预算」、按实计金额、
     * 排除「不计入净资产」账户名下的流水（口径与 Repository.countsInBudget 一致）。
     */
    @Query(SQL_BUDGET_USED)
    fun observeBudgetUsedCents(
        ledgerId: Long,
        start: Long,
        end: Long,
        excludedAccountIds: Set<Long>
    ): Flow<Long>

    /**
     * 同口径的一次性查询（v2.74.0）。
     *
     * `BudgetReminder.overspentOf` 只要一个「本月已用多少」，不需要订阅 ——
     * 用它替掉原来「`byLedger()` 读整本账再内存 filter」。
     */
    @Query(SQL_BUDGET_USED)
    suspend fun budgetUsedCentsBetween(
        ledgerId: Long,
        start: Long,
        end: Long,
        excludedAccountIds: Set<Long>
    ): Long

    /**
     * 按时间窗取账单（统计页用，N60）。
     * 趋势图最多回看 5 年（逐年）/ 6 个月（逐月）/ 7 天（逐日），窗口由调用方按当前
     * 周期算好；窗口外的账单统计页用不到，不再每次变动都全量重算。
     */
    @Query(
        "SELECT * FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0 " +
            "AND dateMillis >= :start AND dateMillis < :end ORDER BY dateMillis DESC, id DESC"
    )
    fun observeByLedgerBetween(ledgerId: Long, start: Long, end: Long): Flow<List<Txn>>

    /**
     * 按时间窗一次性取账单（v2.73.0：桌面小组件用）。
     *
     * 小组件每次刷新都要「今日收支」和「本月已用」，原来两处都走 [byLedger] 把整本账
     * 读进内存再 filter —— 几千笔时每次刷新都是一次全表扫描。窗口外的行小组件根本用不到。
     */
    @Query(
        "SELECT * FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0 " +
            "AND dateMillis >= :start AND dateMillis < :end ORDER BY dateMillis DESC, id DESC"
    )
    suspend fun byLedgerBetween(ledgerId: Long, start: Long, end: Long): List<Txn>

    /**
     * 支出账单按分类统计次数（v2.73.0：模板小组件挑常用分类）。
     * 归到一级分类的换算留在调用方（二级分类取 parentId），SQL 只做分组计数。
     */
    @Query(
        "SELECT categoryId AS categoryId, COUNT(*) AS useCount FROM txn " +
            "WHERE ledgerId = :ledgerId AND deletedAt = 0 AND type = 'EXPENSE' AND categoryId != 0 " +
            "GROUP BY categoryId"
    )
    suspend fun expenseCategoryUsage(ledgerId: Long): List<CategoryUseCount>

    // ---------- 搜索（N60：文本 / 分类 / 账户 / 类型 / 金额下推 SQL） ----------

    /**
     * 搜索账单：备注 / 对方 LIKE 下推，分类 / 账户按 id，类型按枚举名，
     * q 已由调用方做好 LIKE 转义（% _ \ 都转掉），SQL 里配 ESCAPE '\'。
     */
    @Query(
        "SELECT * FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0 AND (" +
            "note LIKE '%' || :q || '%' ESCAPE '\\' OR " +
            "counterparty LIKE '%' || :q || '%' ESCAPE '\\' OR " +
            "merchant LIKE '%' || :q || '%' ESCAPE '\\' OR " +
            "categoryId IN (:categoryIds) OR " +
            "accountId IN (:accountIds) OR " +
            "transferToAccountId IN (:accountIds) OR " +
            "type IN (:types) OR " +
            "(type = 'LEND_BORROW' AND direction = :direction) OR " +
            "(:amount IS NOT NULL AND instr(printf('%d.%02d', amountCents / 100, amountCents % 100), :amount) > 0)" +
            ") ORDER BY dateMillis DESC, id DESC LIMIT :limit"
    )
    fun observeSearch(
        ledgerId: Long,
        q: String,
        categoryIds: List<Long>,
        accountIds: List<Long>,
        types: List<String>,
        /** 上限。搜「支出」这种词会命中全表，不封顶会把几千行一次性交给 compose */
        limit: Int,
        amount: String? = q,
        direction: String = ""
    ): Flow<List<Txn>>

    @Query("SELECT * FROM txn WHERE id = :id")
    suspend fun byId(id: Long): Txn?

    @Query("SELECT COUNT(*) FROM txn WHERE ledgerId = :ledgerId AND deletedAt = 0")
    suspend fun count(ledgerId: Long): Int

    // ---------- 回收站 ----------

    /** 回收站里的账单（软删除过的） */
    @Query("SELECT * FROM txn WHERE ledgerId = :ledgerId AND deletedAt > 0 ORDER BY deletedAt DESC, dateMillis DESC")
    fun observeTrash(ledgerId: Long): Flow<List<Txn>>

    @Query("UPDATE txn SET deletedAt = :at WHERE id = :id")
    suspend fun setDeletedAt(id: Long, at: Long)

    /** 账户进回收站时，把它名下（含作为转入方）的账单一起标记 */
    @Query("UPDATE txn SET deletedAt = :at WHERE deletedAt = 0 AND (accountId = :accountId OR transferToAccountId = :accountId)")
    suspend fun setDeletedAtByAccount(accountId: Long, at: Long)

    /** N33：把某个账本下的全部账单一次性放进回收站（软删除，30 天内可还原） */
    @Query("UPDATE txn SET deletedAt = :at WHERE ledgerId = :ledgerId AND deletedAt = 0")
    suspend fun setDeletedAtByLedger(ledgerId: Long, at: Long)

    @Query("UPDATE txn SET deletedAt = 0 WHERE id = :id")
    suspend fun clearDeletedAt(id: Long)

    /** 还原账户时，把它名下的账单一起还原（只还原跟着账户一起删的那批） */
    @Query("UPDATE txn SET deletedAt = 0 WHERE deletedAt = :at AND (accountId = :accountId OR transferToAccountId = :accountId)")
    suspend fun clearDeletedAtByAccount(accountId: Long, at: Long)

    /** 超过保留期的账单 */
    @Query("SELECT * FROM txn WHERE deletedAt > 0 AND deletedAt < :before")
    suspend fun expiredTrash(before: Long): List<Txn>

    /** 彻底删除账户时，把已经进回收站的账单一起物理删掉 */
    @Query("DELETE FROM txn WHERE deletedAt > 0 AND (accountId = :accountId OR transferToAccountId = :accountId)")
    suspend fun purgeDeletedByAccount(accountId: Long)

    @Query("DELETE FROM txn WHERE id = :id")
    suspend fun purgeById(id: Long)

    @Insert
    suspend fun insert(txn: Txn): Long

    /** v2.10.0：返回新生成的 id，周期补记要靠它支持「撤销」 */
    @Insert
    suspend fun insertAll(txns: List<Txn>): List<Long>

    /** v2.10.0：撤销周期补记时按 id 硬删（这批账单是本次自动生成的，不该留在回收站） */
    @Query("DELETE FROM txn WHERE id IN (:ids)")
    suspend fun purgeByIds(ids: List<Long>)

    @Update
    suspend fun update(txn: Txn)

    @Delete
    suspend fun delete(txn: Txn)

    @Query("DELETE FROM txn WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)

    // ---------- 批量操作（N28） ----------

    /** 批量进回收站 */
    @Query("UPDATE txn SET deletedAt = :at WHERE id IN (:ids)")
    suspend fun setDeletedAtByIds(ids: List<Long>, at: Long)

    /** 批量还原 */
    @Query("UPDATE txn SET deletedAt = 0 WHERE id IN (:ids)")
    suspend fun clearDeletedAtByIds(ids: List<Long>)

    /** 批量移动账本 */
    @Query("UPDATE txn SET ledgerId = :ledgerId WHERE id IN (:ids)")
    suspend fun setLedgerByIds(ids: List<Long>, ledgerId: Long)

    /** 批量改分类 */
    @Query("UPDATE txn SET categoryId = :categoryId WHERE id IN (:ids)")
    suspend fun setCategoryByIds(ids: List<Long>, categoryId: Long)

    /** 批量改账户 */
    @Query("UPDATE txn SET accountId = :accountId WHERE id IN (:ids)")
    suspend fun setAccountByIds(ids: List<Long>, accountId: Long)

    /** 批量改统计口径 */
    @Query("UPDATE txn SET excludeFromStats = :on WHERE id IN (:ids)")
    suspend fun setExcludeFromStatsByIds(ids: List<Long>, on: Boolean)

    @Query("UPDATE txn SET excludeFromBudget = :on WHERE id IN (:ids)")
    suspend fun setExcludeFromBudgetByIds(ids: List<Long>, on: Boolean)

    /** 批量撤销报销 / 退款（只在金额范围内，和单笔保存同一套口径） */
    @Query("UPDATE txn SET refundCents = :cents WHERE id IN (:ids)")
    suspend fun setRefundByIds(ids: List<Long>, cents: Long)

    /**
     * 报销管理（v2.69.0）：累加「累计已报金额」。
     * delta 可为负（撤销报销单时回滚），用 MAX(..., 0) 兜一手，避免脏数据把可报额度算成负数。
     */
    @Query("UPDATE txn SET reimbursedCents = MAX(reimbursedCents + :delta, 0) WHERE id = :id")
    suspend fun addReimbursedCents(id: Long, delta: Long)

    /**
     * 报销管理（v2.71.0）：待报销标记。
     *
     * 记一笔里那颗胶囊直接调这一条（改完就走，不重写整行）；报销事务里用它
     * 做「报到账就清标记 / 撤销就放回待报销」，两者都不碰金额与统计口径。
     */
    @Query("UPDATE txn SET reimburseMarked = :marked WHERE id = :id")
    suspend fun setReimburseMarked(id: Long, marked: Boolean)

    /** 互转类型改名 / 删除时，把该账本下这个类型的历史账单一起换到新名称（N26） */
    @Query("UPDATE txn SET transferKind = :newName WHERE ledgerId = :ledgerId AND transferKind = :oldName")
    suspend fun renameTransferKindByLedger(ledgerId: Long, oldName: String, newName: String)

    @Query("SELECT * FROM txn WHERE ruleId = :ruleId ORDER BY dateMillis ASC")
    suspend fun byRule(ruleId: Long): List<Txn>

    @Query("DELETE FROM txn WHERE ruleId = :ruleId")
    suspend fun deleteByRule(ruleId: Long)
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM recurring_rule WHERE ledgerId = :ledgerId ORDER BY enabled DESC, id ASC")
    fun observeByLedger(ledgerId: Long): Flow<List<RecurringRule>>

    @Query("SELECT * FROM recurring_rule WHERE enabled = 1")
    suspend fun enabledRules(): List<RecurringRule>

    /**
     * N59：只取「账本还活着」的启用规则——账本软删除后它的周期规则不再补生成账单，
     * 还原账本后照旧继续。
     */
    @Query(
        "SELECT * FROM recurring_rule WHERE enabled = 1 AND " +
            "ledgerId IN (SELECT id FROM ledger WHERE deletedAt = 0)"
    )
    suspend fun enabledRulesOfLiveLedgers(): List<RecurringRule>

    @Query("SELECT * FROM recurring_rule WHERE id = :id")
    suspend fun byId(id: Long): RecurringRule?

    @Query("SELECT COUNT(*) FROM recurring_rule WHERE ledgerId = :ledgerId")
    suspend fun count(ledgerId: Long): Int

    @Insert
    suspend fun insert(rule: RecurringRule): Long

    @Update
    suspend fun update(rule: RecurringRule)

    @Delete
    suspend fun delete(rule: RecurringRule)

    @Query("DELETE FROM recurring_rule WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)

    /** v2.86.1：分类被删 —— 清成「未选分类」，下次补出来的账不会挂着一个不存在的 id */
    @Query("UPDATE recurring_rule SET categoryId = 0 WHERE categoryId IN (:ids)")
    suspend fun clearCategory(ids: List<Long>)

    /** v2.86.1：分类合并 —— 引用改指到合并目标 */
    @Query("UPDATE recurring_rule SET categoryId = :toId WHERE categoryId IN (:ids)")
    suspend fun remapCategory(ids: List<Long>, toId: Long)
}

/**
 * 账单小票 / 凭证照片（N56）。
 *
 * 一笔账单多张照片，按 txnId 取；彻底删除账单时调用方负责连文件一起清
 * （文件在 App 私有目录，见 util/ReceiptStore.kt）。
 */
@Dao
interface ReceiptPhotoDao {
    @Query("SELECT * FROM receipt_photos WHERE txnId = :txnId ORDER BY createdAt ASC, id ASC")
    fun observeByTxn(txnId: Long): Flow<List<ReceiptPhoto>>

    @Query("SELECT * FROM receipt_photos WHERE txnId = :txnId ORDER BY createdAt ASC, id ASC")
    suspend fun byTxn(txnId: Long): List<ReceiptPhoto>

    @Insert
    suspend fun insert(photo: ReceiptPhoto): Long

    @Query("DELETE FROM receipt_photos WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM receipt_photos WHERE txnId = :txnId")
    suspend fun deleteByTxn(txnId: Long)

    /** 删账本用：清掉该账本全部账单名下的照片记录（文件由调用方按账本维度清理） */
    @Query("DELETE FROM receipt_photos WHERE txnId IN (SELECT id FROM txn WHERE ledgerId = :ledgerId)")
    suspend fun deleteByLedger(ledgerId: Long)
}

@Dao
interface TemplateDao {
    /**
     * 面板横条的排序：**置顶 → 用得多的 → 新建的**。
     * 不用 `sortOrder` 手工排序：模板数量本来就少，用户更在意「我常用的」自己浮上来，
     * 手动拖拽在这么小的列表上没有收益。
     */
    @Query(
        "SELECT * FROM bill_template WHERE ledgerId = :ledgerId " +
            "ORDER BY sortOrder ASC, pinned DESC, useCount DESC, createdAt DESC, id DESC"
    )
    fun observeByLedger(ledgerId: Long): Flow<List<BillTemplate>>

    @Query("SELECT * FROM bill_template WHERE ledgerId = :ledgerId ORDER BY sortOrder ASC, pinned DESC, useCount DESC")
    suspend fun byLedger(ledgerId: Long): List<BillTemplate>

    @Query("SELECT * FROM bill_template WHERE id = :id")
    suspend fun byId(id: Long): BillTemplate?

    @Insert
    suspend fun insert(template: BillTemplate): Long

    @Update
    suspend fun update(template: BillTemplate)

    @Delete
    suspend fun delete(template: BillTemplate)

    /** 套用一次就 +1，用于横条排序；不做事务外的读改写，直接 SQL 自增最稳 */
    @Query("UPDATE bill_template SET useCount = useCount + 1 WHERE id = :id")
    suspend fun bumpUseCount(id: Long)

    @Query("DELETE FROM bill_template WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)

    /** v2.86.1：分类被删 —— 清成「未选分类」，模板仍然可用（用户点开再选一次即可） */
    @Query("UPDATE bill_template SET categoryId = 0 WHERE categoryId IN (:ids)")
    suspend fun clearCategory(ids: List<Long>)

    /** v2.86.1：分类合并 —— 引用改指到合并目标 */
    @Query("UPDATE bill_template SET categoryId = :toId WHERE categoryId IN (:ids)")
    suspend fun remapCategory(ids: List<Long>, toId: Long)
}

/**
 * 攒钱计划（v2.64.0）：按账本隔离。
 *
 * 排序：**未完成的在前**，再按 sortOrder、创建顺序 —— 已完成的计划属于「历史成绩」，
 * 不该占着列表顶部。
 */
@Dao
interface SavingPlanDao {
    @Query(
        "SELECT * FROM saving_plan WHERE ledgerId = :ledgerId " +
            "ORDER BY done ASC, sortOrder ASC, createdAt ASC, id ASC"
    )
    fun observeByLedger(ledgerId: Long): Flow<List<SavingPlan>>

    @Query(
        "SELECT * FROM saving_plan WHERE ledgerId = :ledgerId " +
            "ORDER BY done ASC, sortOrder ASC, createdAt ASC, id ASC"
    )
    suspend fun byLedger(ledgerId: Long): List<SavingPlan>

    @Insert
    suspend fun insert(plan: SavingPlan): Long

    @Update
    suspend fun update(plan: SavingPlan)

    @Query("UPDATE saving_plan SET done = :done, doneAtMillis = :atMillis WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean, atMillis: Long)

    @Delete
    suspend fun delete(plan: SavingPlan)

    @Query("DELETE FROM saving_plan WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)
}

/**
 * 报销单（v2.69.0）。
 *
 * 报销单与成员明细都按账本隔离；成员明细不建外键，删除报销单时由 Repository 一并清掉。
 * 列表页显示「N 笔」时用 [observeAllItems] 一次性取完，别逐单查。
 */
@Dao
interface ReimburseDao {
    @Query("SELECT * FROM reimburse WHERE ledgerId = :ledgerId ORDER BY dateMillis DESC, id DESC")
    fun observeByLedger(ledgerId: Long): Flow<List<Reimburse>>

    @Query("SELECT * FROM reimburse WHERE ledgerId = :ledgerId ORDER BY dateMillis DESC, id DESC")
    suspend fun byLedger(ledgerId: Long): List<Reimburse>

    @Query("SELECT * FROM reimburse WHERE ledgerId = :ledgerId ORDER BY dateMillis DESC, id DESC")
    suspend fun allOfLedger(ledgerId: Long): List<Reimburse>

    /** 全部成员明细（含已删报销单的残留也没关系：列表只按 reimburseId 匹配当前单） */
    @Query("SELECT * FROM reimburse_item ORDER BY id ASC")
    fun observeAllItems(): Flow<List<ReimburseItem>>

    @Query("SELECT * FROM reimburse_item WHERE reimburseId = :reimburseId ORDER BY id ASC")
    suspend fun itemsOf(reimburseId: Long): List<ReimburseItem>

    @Insert
    suspend fun insert(reimburse: Reimburse): Long

    @Insert
    suspend fun insertItems(items: List<ReimburseItem>)

    @Query("DELETE FROM reimburse WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM reimburse_item WHERE reimburseId = :reimburseId")
    suspend fun deleteItems(reimburseId: Long)

    @Query("DELETE FROM reimburse WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)

    @Query("DELETE FROM reimburse_item WHERE reimburseId IN (SELECT id FROM reimburse WHERE ledgerId = :ledgerId)")
    suspend fun deleteItemsByLedger(ledgerId: Long)

    /**
     * 某笔账单历史上被报过的总额。
     * 正常路径直接读 `txn.reimbursedCents`，这个只在「对账 / 修数据」时用来重算。
     */
    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM reimburse_item WHERE txnId = :txnId")
    suspend fun reportedOf(txnId: Long): Long
}

/**
 * 投资理财持仓（v2.76.0）。
 *
 * 只挂在「投资理财」类型的账户下。账户余额由这些行的 `valueCents` 合计得出，
 * 所以新增 / 修改 / 删除持仓都会直接影响账户余额与净资产，**不需要再写调整流水**。
 */
@Dao
interface HoldingDao {
    @Query("SELECT * FROM holding WHERE ledgerId = :ledgerId ORDER BY sortOrder ASC, id ASC")
    fun observeByLedger(ledgerId: Long): Flow<List<Holding>>

    @Query("SELECT * FROM holding WHERE accountId = :accountId ORDER BY sortOrder ASC, id ASC")
    fun observeByAccount(accountId: Long): Flow<List<Holding>>

    @Query("SELECT * FROM holding WHERE accountId = :accountId ORDER BY sortOrder ASC, id ASC")
    suspend fun byAccount(accountId: Long): List<Holding>

    @Query("SELECT * FROM holding WHERE ledgerId = :ledgerId")
    suspend fun byLedger(ledgerId: Long): List<Holding>

    @Query("SELECT * FROM holding WHERE id = :id")
    suspend fun byId(id: Long): Holding?

    @Insert
    suspend fun insert(holding: Holding): Long

    @Update
    suspend fun update(holding: Holding)

    @Query("DELETE FROM holding WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** 删账户 / 删账本时连带清理，避免留下没有归属的持仓 */
    @Query("DELETE FROM holding WHERE accountId = :accountId")
    suspend fun deleteByAccount(accountId: Long)

    @Query("DELETE FROM holding WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)

    /** 下一个排序位（新增时排在最后） */
    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM holding WHERE accountId = :accountId")
    suspend fun nextSort(accountId: Long): Int

    /** 删分组时把组内持仓退回「未分组」（v2.79.0） */
    @Query("UPDATE holding SET groupId = 0 WHERE groupId = :groupId")
    suspend fun clearGroup(groupId: Long)
}

/** 基金分组（v2.79.0 / DB v35）：和 [AccountTypeDao] 同构，纯展示用 */
@Dao
interface HoldingGroupDao {
    @Query("SELECT * FROM holding_groups WHERE ledgerId = :ledgerId ORDER BY sortOrder ASC, id ASC")
    fun observeByLedger(ledgerId: Long): Flow<List<HoldingGroup>>

    @Query("SELECT * FROM holding_groups WHERE ledgerId = :ledgerId ORDER BY sortOrder ASC, id ASC")
    suspend fun byLedger(ledgerId: Long): List<HoldingGroup>

    @Insert
    suspend fun insert(group: HoldingGroup): Long

    @Update
    suspend fun update(group: HoldingGroup)

    @Query("DELETE FROM holding_groups WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM holding_groups WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)
}

/** 定投计划（v2.77.0）。到期补跑走 [due]，按 nextAt 升序，先到期的先扣。 */
@Dao
interface AutoInvestDao {
    @Query("SELECT * FROM auto_invest WHERE ledgerId = :ledgerId ORDER BY id ASC")
    fun observeByLedger(ledgerId: Long): Flow<List<AutoInvest>>

    @Query("SELECT * FROM auto_invest WHERE holdingId = :holdingId ORDER BY id ASC")
    fun observeByHolding(holdingId: Long): Flow<List<AutoInvest>>

    @Query("SELECT * FROM auto_invest WHERE holdingId = :holdingId ORDER BY id ASC")
    suspend fun byHolding(holdingId: Long): List<AutoInvest>

    /** 全部账本里到期且启用的计划（补跑用，跨账本一起处理） */
    @Query("SELECT * FROM auto_invest WHERE enabled = 1 AND nextAt <= :now ORDER BY nextAt ASC")
    suspend fun due(now: Long): List<AutoInvest>

    @Query("SELECT * FROM auto_invest WHERE id = :id")
    suspend fun byId(id: Long): AutoInvest?

    @Insert
    suspend fun insert(plan: AutoInvest): Long

    @Update
    suspend fun update(plan: AutoInvest)

    @Query("DELETE FROM auto_invest WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM auto_invest WHERE holdingId = :holdingId")
    suspend fun deleteByHolding(holdingId: Long)

    @Query("DELETE FROM auto_invest WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)
}

/** 持仓（子账户）操作流水（v2.78.0 / DB v33） */
@Dao
interface HoldingLogDao {
    @Query("SELECT * FROM holding_log WHERE ledgerId = :ledgerId ORDER BY dateMillis DESC, id DESC")
    fun observeByLedger(ledgerId: Long): Flow<List<HoldingLog>>

    @Query("SELECT * FROM holding_log WHERE holdingId = :holdingId ORDER BY dateMillis DESC, id DESC")
    suspend fun byHolding(holdingId: Long): List<HoldingLog>

    /** 重放要按发生顺序来（升序），和展示用的倒序相反 */
    @Query("SELECT * FROM holding_log WHERE holdingId = :holdingId ORDER BY dateMillis ASC, id ASC")
    suspend fun byHoldingAsc(holdingId: Long): List<HoldingLog>

    @Query("SELECT * FROM holding_log WHERE id = :id")
    suspend fun byId(id: Long): HoldingLog?

    @Update
    suspend fun update(log: HoldingLog)

    @Query("DELETE FROM holding_log WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM holding_log WHERE holdingId = :holdingId ORDER BY dateMillis DESC, id DESC LIMIT 1")
    suspend fun lastOf(holdingId: Long): HoldingLog?

    @Insert
    suspend fun insert(log: HoldingLog): Long

    @Query("DELETE FROM holding_log WHERE holdingId = :holdingId")
    suspend fun deleteByHolding(holdingId: Long)

    @Query("DELETE FROM holding_log WHERE accountId = :accountId")
    suspend fun deleteByAccount(accountId: Long)

    @Query("DELETE FROM holding_log WHERE ledgerId = :ledgerId")
    suspend fun deleteByLedger(ledgerId: Long)
}
