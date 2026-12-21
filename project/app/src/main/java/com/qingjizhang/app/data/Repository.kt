package com.qingjizhang.app.data

import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.core.LedgerRules
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

/** 账户余额不冗余存储，统一用「初始余额 + 流水净影响」实时算出来。 */
data class AccountBalance(
    val account: Account,
    val balanceCents: Long
)

/** 某个账户某个月的流水汇总（账户详情页用） */
data class AccountMonth(
    val monthKey: String,
    val incomeCents: Long,
    val expenseCents: Long,
    /** 该月余额净变化（含互转与借贷，所以一定与月末余额对得上） */
    val netCents: Long,
    val endBalanceCents: Long,
    val txns: List<Txn>
)

class Repository(private val db: AppDatabase) {

    val ledgers: Flow<List<Ledger>> = db.ledgerDao().observeAll()

    fun accounts(ledgerId: Long): Flow<List<Account>> = db.accountDao().observeByLedger(ledgerId)

    fun categories(ledgerId: Long): Flow<List<Category>> = db.categoryDao().observeByLedger(ledgerId)

    /** 当前账本的账户类型（自定义分组，N19） */
    fun accountTypes(ledgerId: Long): Flow<List<AccountTypeEntity>> =
        db.accountTypeDao().observeByLedger(ledgerId)

    /** 当前账本的全部投资理财持仓（v2.76.0）：只表示「钱分配给了哪些产品」，不参与余额 */
    fun holdings(ledgerId: Long): Flow<List<Holding>> = db.holdingDao().observeByLedger(ledgerId)

    fun txns(ledgerId: Long): Flow<List<Txn>> = db.txnDao().observeByLedger(ledgerId)

    fun rules(ledgerId: Long): Flow<List<RecurringRule>> = db.ruleDao().observeByLedger(ledgerId)

    /** 当前账本的自定义预算（N30） */
    fun budgets(ledgerId: Long): Flow<List<Budget>> = db.budgetDao().observeByLedger(ledgerId)

    /** 当前账本的自定义标签（N38） */
    fun tags(ledgerId: Long): Flow<List<TagEntity>> = db.tagDao().observeByLedger(ledgerId)

    /** 当前账本的应收应付（N44）：不计入余额、不进主页账单流 */
    fun arAps(ledgerId: Long): Flow<List<ArAp>> = db.arApDao().observeByLedger(ledgerId)

    /**
     * 当前账本所有账单的标签名（N38）：列表展示一次性取完，避免逐行查询。
     * 一个账单有多个标签时会有多行，调用方按 txnId 分组即可。
     */
    fun txnTagNames(ledgerId: Long): Flow<List<TxnTagName>> = db.tagDao().observeTagNamesByLedger(ledgerId)

    fun ledgerBundle(ledgerId: Long): Flow<Pair<List<Account>, List<Category>>> =
        combine(accounts(ledgerId), categories(ledgerId)) { a, c -> a to c }

    // ---------- 写入 ----------

    suspend fun addTxn(txn: Txn): Long = db.txnDao().insert(txn)

    /**
     * v2.86.1：新增账单 + 写标签关联，**同一个事务**。
     *
     * 以前是 `addTxn` 之后单独 `setTxnTags` 两次独立提交：中间进程被杀 / 磁盘写失败，
     * 就会留下一笔「没有标签」的账（用户以为标签没保存，再点一次「保存」就成了两笔）。
     * 标签关联需要账单的自增 id，所以只能先插再写，但两次写必须在一个事务里。
     */
    suspend fun addTxnWithTags(txn: Txn, tagIds: List<Long>): Long = db.withTransaction {
        val id = db.txnDao().insert(txn)
        val tags = tagIds.distinct().filter { it > 0L }
        if (tags.isNotEmpty()) db.tagDao().insertLinks(tags.map { TxnTagEntity(id, it) })
        id
    }

    /** v2.86.1：修改账单 + 重写标签关联，同一事务（理由同 [addTxnWithTags]） */
    suspend fun updateTxnWithTags(txn: Txn, tagIds: List<Long>) = db.withTransaction {
        val old = db.txnDao().byId(txn.id)
        val safe = if (old != null && txn.reimbursedCents == 0L && old.reimbursedCents != 0L) {
            txn.copy(reimbursedCents = old.reimbursedCents)
        } else txn
        db.txnDao().update(safe)
        db.tagDao().clearTxnTags(txn.id)
        val tags = tagIds.distinct().filter { it > 0L }
        if (tags.isNotEmpty()) db.tagDao().insertLinks(tags.map { TxnTagEntity(txn.id, it) })
    }

    /** N55：批量写入多笔账单（借贷批量收回用），同一事务内完成，避免只写进去一半 */
    suspend fun addTxns(list: List<Txn>) {
        if (list.isEmpty()) return
        db.withTransaction { list.forEach { db.txnDao().insert(it) } }
    }

    /**
     * 保存对已有账单的修改。
     *
     * v2.71.0：`reimbursedCents` 是**报销系统维护的结果字段**，记一笔面板不负责它 ——
     * 面板构造 `Txn` 时那个字段是默认值 0，直接 update 会把「已报 ¥80」抹平，
     * 于是同一笔账还能再报一次（v2.69 埋下的隐性重复报销）。
     * 这里用库里那一行兜一手：调用方没带值（= 0）而库里有值，就保留库里的。
     * 只有真正想把已报金额清零（撤销报销单）时才显式走报销事务，不走这里。
     */
    suspend fun updateTxn(txn: Txn) {
        val old = db.txnDao().byId(txn.id)
        val safe = if (old != null && txn.reimbursedCents == 0L && old.reimbursedCents != 0L) {
            txn.copy(reimbursedCents = old.reimbursedCents)
        } else txn
        db.txnDao().update(safe)
    }

    suspend fun deleteTxn(txn: Txn) = db.txnDao().delete(txn)

    suspend fun txnById(id: Long) = db.txnDao().byId(id)

    suspend fun addAccount(account: Account): Long = db.withTransaction {
        val id = db.accountDao().insert(account)
        AccountLedgerSync.sync(db.openHelper.writableDatabase)
        id
    }

    // ---------- 投资理财持仓（v2.76.0） ----------

    suspend fun holdingsOf(ledgerId: Long): List<Holding> = db.holdingDao().byLedger(ledgerId)

    suspend fun holdingsOfAccount(accountId: Long): List<Holding> = db.holdingDao().byAccount(accountId)

    suspend fun addHolding(holding: Holding): Long = db.withTransaction {
        val order = db.holdingDao().nextSort(holding.accountId)
        val id = db.holdingDao().insert(holding.copy(sortOrder = order))
        val saved = holding.copy(id = id, sortOrder = order)
        // v2.78.0：建仓也留一条子账户流水
        insertLog(
            holding = saved,
            type = HoldingLog.TYPE_CREATE,
            amountCents = saved.costCents,
            unitsDelta = saved.units,
            unitsAfter = saved.units,
            valueAfter = saved.valueCents,
            costAfter = saved.costCents,
            note = "建仓 " + saved.name,
            dateMillis = if (saved.updatedAt > 0L) saved.updatedAt else System.currentTimeMillis()
        )
        id
    }

    /**
     * 编辑持仓资料（v2.79.0）。
     *
     * 名称 / 代码 / 品种 / 备注随便改，不影响账。但如果**金额相关**（份额 / 净值 / 成本 / 市值）
     * 被改了，必须补一条「更新净值」流水 —— 否则下一条流水触发重放时会把这次手改覆盖掉，
     * 用户会觉得「改完又变回去了」。
     */
    suspend fun updateHolding(holding: Holding) = db.withTransaction {
        val old = db.holdingDao().byId(holding.id)
        val now = System.currentTimeMillis()
        db.holdingDao().update(holding.copy(updatedAt = now))
        val moneyChanged = old == null ||
            old.units != holding.units || old.netValue != holding.netValue ||
            old.costCents != holding.costCents || old.valueCents != holding.valueCents
        if (moneyChanged && old != null) {
            insertLog(
                holding = holding,
                type = HoldingLog.TYPE_QUOTE,
                unitsDelta = holding.units - old.units,
                unitsAfter = holding.units,
                netValue = holding.netValue,
                valueAfter = holding.valueCents,
                costAfter = holding.costCents,
                // 手动改了成本：这条流水就成了新的成本基准，重放时不能被更早的快照改回去
                costOverride = old.costCents != holding.costCents,
                note = "编辑持仓",
                dateMillis = now
            )
        }
    }

    /** 删除持仓：定投计划、子账户流水、流水生成的账单一起清掉，不留孤儿 */
    suspend fun deleteHolding(id: Long) = db.withTransaction {
        val logs = db.holdingLogDao().byHolding(id)
        logs.forEach { db.txnDao().deleteByHoldingLog(it.id) }
        db.autoInvestDao().deleteByHolding(id)
        db.holdingLogDao().deleteByHolding(id)
        db.holdingDao().deleteById(id)
    }

    /**
     * 更新净值 / 份额 / 市值（v2.78.0 从 VM 直写改成走这里）。
     *
     * 只改持仓自己的数字，账户余额一分不动；同时在子账户流水里留一条「更新净值」，
     * 右侧显示更新后的市值 —— 用户点进子账户就能看到这只产品一路怎么变过来的。
     */
    suspend fun updateHoldingQuote(
        holding: Holding,
        units: Double,
        netValue: Double,
        valueCents: Long,
        dateMillis: Long = System.currentTimeMillis()
    ) = db.withTransaction {
        val now = System.currentTimeMillis()
        db.holdingDao().update(
            holding.copy(units = units, netValue = netValue, valueCents = valueCents, updatedAt = now)
        )
        insertLog(
            holding = holding,
            type = HoldingLog.TYPE_QUOTE,
            unitsDelta = units - holding.units,
            unitsAfter = units,
            netValue = netValue,
            valueAfter = valueCents,
            note = "净值 " + netValue,
            dateMillis = dateMillis
        )
    }

    // ---------------- 基金分组（v2.79.0，DB v35） ----------------

    /**
     * 新建基金分组，排在当前账本末尾。
     *
     * 和账户分类（[addAccountType]）同构：每个账本一份，用户自己建、自己改名、自己排。
     * 纯展示用，**不影响任何金额口径**。
     */
    suspend fun addHoldingGroup(ledgerId: Long, name: String): Long {
        val order = db.holdingGroupDao().byLedger(ledgerId).size
        return db.holdingGroupDao().insert(
            HoldingGroup(ledgerId = ledgerId, name = name, sortOrder = order)
        )
    }

    suspend fun renameHoldingGroup(group: HoldingGroup, newName: String) =
        db.holdingGroupDao().update(group.copy(name = newName))

    /**
     * 删分组：组内持仓**退回未分组**，绝不连带删持仓。
     * 用户删的是「篮子」，不是篮子里的东西。
     */
    suspend fun deleteHoldingGroup(group: HoldingGroup) = db.withTransaction {
        db.holdingDao().clearGroup(group.id)
        db.holdingGroupDao().deleteById(group.id)
        Unit
    }

    /** 按传入顺序重写 sortOrder（分组数量很少，逐条 update 足够） */
    suspend fun reorderHoldingGroups(ordered: List<HoldingGroup>) {
        ordered.forEachIndexed { i, g -> db.holdingGroupDao().update(g.copy(sortOrder = i)) }
    }

    /** 把一只持仓挪到某个分组（0 = 未分组）。只改归属，不动任何金额 */
    suspend fun setHoldingGroup(holding: Holding, groupId: Long) =
        db.holdingDao().update(holding.copy(groupId = groupId, updatedAt = System.currentTimeMillis()))

    // ---------------- 流水：写 / 改 / 删（v2.79.0） ----------------

    /**
     * 写一条子账户流水 + 它生成的账单（统一入口）。
     *
     * 先插 log 拿到 id，再按类型写 txn（带 `holdingLogId`）—— 这样改 / 删流水时
     * 能精确找到「这条流水产生的账单」，不用靠 note 猜。
     */
    private suspend fun insertLog(
        holding: Holding,
        type: String,
        amountCents: Long = 0L,
        unitsDelta: Double = 0.0,
        unitsAfter: Double = holding.units,
        netValue: Double = holding.netValue,
        valueAfter: Long = holding.valueCents,
        costAfter: Long = holding.costCents,
        gainCents: Long = 0L,
        note: String = "",
        dateMillis: Long,
        toAccountId: Long = 0L,
        allOut: Boolean = false,
        costOverride: Boolean = false
    ): Long {
        val log = HoldingLog(
            ledgerId = holding.ledgerId,
            accountId = holding.accountId,
            holdingId = holding.id,
            type = type,
            amountCents = amountCents,
            unitsDelta = unitsDelta,
            netValue = netValue,
            valueAfter = valueAfter,
            costAfter = costAfter,
            gainCents = gainCents,
            unitsAfter = unitsAfter,
            toAccountId = toAccountId,
            allOut = allOut,
            costOverride = costOverride,
            note = note,
            dateMillis = dateMillis
        )
        val id = db.holdingLogDao().insert(log)
        writeLogTxn(holding, log.copy(id = id))
        return id
    }

    /** 按一条流水生成对应账单；改流水时先删旧的再调它重写 */
    private suspend fun writeLogTxn(holding: Holding, log: HoldingLog) {
        val now = System.currentTimeMillis()
        when (log.type) {
            HoldingLog.TYPE_ADD, HoldingLog.TYPE_AUTO -> {
                db.txnDao().insert(
                    Txn(
                        ledgerId = holding.ledgerId,
                        accountId = holding.accountId,
                        categoryId = ensureInvestBuyCategory(holding.ledgerId),
                        type = TxnType.EXPENSE,
                        amountCents = log.amountCents,
                        note = (if (log.type == HoldingLog.TYPE_AUTO) "定投 " else "加仓 ") + holding.name,
                        dateMillis = log.dateMillis,
                        createdAt = now,
                        excludeFromStats = true,
                        holdingLogId = log.id
                    )
                )
            }
            HoldingLog.TYPE_DIVIDEND -> {
                db.txnDao().insert(
                    Txn(
                        ledgerId = holding.ledgerId,
                        accountId = holding.accountId,
                        categoryId = ensureInvestIncomeCategory(holding.ledgerId),
                        type = TxnType.INCOME,
                        amountCents = log.amountCents,
                        note = "分红 · " + holding.name,
                        dateMillis = log.dateMillis,
                        createdAt = now,
                        holdingLogId = log.id
                    )
                )
            }
            HoldingLog.TYPE_SELL -> {
                // 到账 = 本金回流 + 落袋差额
                val soldCost = log.amountCents - log.gainCents
                if (soldCost > 0L) {
                    db.txnDao().insert(
                        Txn(
                            ledgerId = holding.ledgerId,
                            accountId = holding.accountId,
                            categoryId = ensureInvestIncomeCategory(holding.ledgerId),
                            type = TxnType.INCOME,
                            amountCents = soldCost,
                            note = "卖出 " + holding.name + " · 本金",
                            dateMillis = log.dateMillis,
                            createdAt = now,
                            excludeFromStats = true,
                            holdingLogId = log.id
                        )
                    )
                }
                if (log.gainCents > 0L) {
                    db.txnDao().insert(
                        Txn(
                            ledgerId = holding.ledgerId,
                            accountId = holding.accountId,
                            categoryId = ensureInvestIncomeCategory(holding.ledgerId),
                            type = TxnType.INCOME,
                            amountCents = log.gainCents,
                            note = "卖出 " + holding.name + " · 收益",
                            dateMillis = log.dateMillis,
                            createdAt = now,
                            holdingLogId = log.id
                        )
                    )
                } else if (log.gainCents < 0L) {
                    db.txnDao().insert(
                        Txn(
                            ledgerId = holding.ledgerId,
                            accountId = holding.accountId,
                            categoryId = ensureInvestLossCategory(holding.ledgerId),
                            type = TxnType.EXPENSE,
                            amountCents = -log.gainCents,
                            note = "卖出 " + holding.name + " · 亏损",
                            dateMillis = log.dateMillis,
                            createdAt = now,
                            excludeFromStats = true,
                            holdingLogId = log.id
                        )
                    )
                }
                val keep = log.toAccountId == 0L || log.toAccountId == holding.accountId
                if (!keep) {
                    db.txnDao().insert(
                        Txn(
                            ledgerId = holding.ledgerId,
                            accountId = holding.accountId,
                            transferToAccountId = log.toAccountId,
                            type = TxnType.TRANSFER,
                            amountCents = log.amountCents,
                            note = "卖出 " + holding.name + " 转出",
                            dateMillis = log.dateMillis,
                            createdAt = now,
                            holdingLogId = log.id
                        )
                    )
                }
            }
            // 建仓 / 改净值 / 红利再投不动钱，不写账单
            else -> Unit
        }
    }

    /**
     * 改一条流水（v2.79.0）—— 和改账单一样，改完账面要跟着对。
     *
     * 步骤：删掉这条流水生成的账单 → 用新数值更新流水 → 按新数值重新生成账单
     * → 从建仓开始**重放整只子账户**（份额 / 成本 / 市值全部重算）。
     *
     * 为什么要重放：加仓按净值折份额、卖出按当时市值等比缩水，中间某条改了金额，
     * 后面的份额就不对了。重放保证「持仓数字 = 所有流水依次执行的结果」。
     *
     * @param unitsAfter 只有「建仓 / 更新净值」会改份额，其余类型传原值即可
     */
    suspend fun updateHoldingLog(
        log: HoldingLog,
        amountCents: Long = log.amountCents,
        netValue: Double = log.netValue,
        unitsAfter: Double = log.unitsAfter,
        valueCents: Long = log.valueAfter,
        costCents: Long = log.costAfter,
        dateMillis: Long = log.dateMillis,
        note: String = log.note
    ): Boolean {
        if (amountCents < 0L || valueCents < 0L || costCents < 0L) return false
        val holding = db.holdingDao().byId(log.holdingId) ?: return false
        return db.withTransaction {
            db.txnDao().deleteByHoldingLog(log.id)
            val isCreate = log.type == HoldingLog.TYPE_CREATE
            val costChanged = costCents != log.costAfter
            val updated = log.copy(
                // 建仓的「金额」就是成本，改成本时一起对齐，别留个旧数字在流水上
                amountCents = if (isCreate) costCents else amountCents,
                netValue = netValue,
                unitsAfter = unitsAfter,
                valueAfter = valueCents,
                costAfter = costCents,
                // 建仓那条的成本就是起点；其余类型只有用户手改成本才打覆盖标记
                costOverride = log.costOverride || costChanged,
                // 建仓的「份额变化」等于它自己那一份，重放会跳过它，得在这里对齐
                unitsDelta = if (isCreate) unitsAfter else log.unitsDelta,
                dateMillis = dateMillis,
                note = note
            )
            db.holdingLogDao().update(updated)
            writeLogTxn(holding, updated)
            replayHolding(log.holdingId)
            true
        }
    }

    /**
     * 删一条流水（v2.79.0）：连带删掉它写的账单，再把整只子账户重放一遍。
     *
     * 建仓那条不让删 —— 删了这只产品就没有起点了，想清空请直接删子账户。
     */
    suspend fun deleteHoldingLog(log: HoldingLog): Boolean {
        if (log.type == HoldingLog.TYPE_CREATE) return false
        return db.withTransaction {
            db.txnDao().deleteByHoldingLog(log.id)
            db.holdingLogDao().deleteById(log.id)
            replayHolding(log.holdingId)
            true
        }
    }

    /**
     * 从建仓开始重放一只子账户的所有流水，把份额 / 成本 / 市值重算到最新状态。
     *
     * 顺带修正每条流水的「操作后快照」（unitsAfter / valueAfter / costAfter / gainCents），
     * 以及卖出那条的账单金额（本金与收益会随成本变化），保证列表和账面始终一致。
     */
    private suspend fun replayHolding(holdingId: Long) {
        val holding = db.holdingDao().byId(holdingId) ?: return
        val logs = db.holdingLogDao().byHoldingAsc(holdingId)
        val create = logs.firstOrNull { it.type == HoldingLog.TYPE_CREATE } ?: return
        var units = create.unitsAfter
        var cost = create.costAfter
        var value = create.valueAfter
        var nav = create.netValue
        val now = System.currentTimeMillis()
        for (log in logs) {
            if (log.id == create.id) continue
            when (log.type) {
                HoldingLog.TYPE_QUOTE -> {
                    units = log.unitsAfter
                    // 成本是推出来的（建仓 + 加仓 − 卖出部分），只有手改过成本的那条才覆盖，
                    // 否则改早期流水的金额会被后来的净值快照把成本改回旧值
                    if (log.costOverride) cost = log.costAfter
                    value = log.valueAfter
                    if (log.netValue > 0.0) nav = log.netValue
                }
                HoldingLog.TYPE_ADD, HoldingLog.TYPE_AUTO, HoldingLog.TYPE_REINVEST -> {
                    val navUsed = if (log.netValue > 0.0) log.netValue else nav
                    val delta = AutoInvestLogic.unitsOf(log.amountCents, navUsed)
                    units += delta
                    if (log.type != HoldingLog.TYPE_REINVEST) {
                        cost += log.amountCents
                        value += log.amountCents
                    }
                    if (log.netValue > 0.0) nav = log.netValue
                    if (delta != log.unitsDelta || units != log.unitsAfter ||
                        value != log.valueAfter || cost != log.costAfter
                    ) {
                        db.holdingLogDao().update(
                            log.copy(unitsDelta = delta, unitsAfter = units, valueAfter = value, costAfter = cost)
                        )
                    }
                }
                HoldingLog.TYPE_SELL -> {
                    val p = if (value <= 0L) 1.0
                    else (log.amountCents.toDouble() / value).coerceAtMost(1.0)
                    val full = log.allOut || p >= 1.0
                    val soldCost = if (full) cost else Math.round(cost * p)
                    val soldUnits = if (full) units else units * p
                    val gain = log.amountCents - soldCost
                    units -= soldUnits
                    cost -= soldCost
                    value = if (full) 0L else Math.round(value * (1.0 - p))
                    val fixed = log.copy(
                        unitsDelta = -soldUnits,
                        unitsAfter = units,
                        valueAfter = value,
                        costAfter = cost,
                        gainCents = gain
                    )
                    db.holdingLogDao().update(fixed)
                    // 卖出的账单金额跟着成本走，变了就重写
                    if (gain != log.gainCents) {
                        db.txnDao().deleteByHoldingLog(log.id)
                        writeLogTxn(holding, fixed)
                    }
                }
                // 现金分红不动市值与成本
                else -> Unit
            }
        }
        db.holdingDao().update(
            holding.copy(
                units = units,
                costCents = cost,
                valueCents = value,
                netValue = nav,
                updatedAt = now
            )
        )
    }

    suspend fun updateAccount(account: Account) = db.withTransaction {
        db.accountDao().update(account)
        AccountLedgerSync.sync(db.openHelper.writableDatabase)
    }

    /** 批量更新账户（账户排序用） */
    suspend fun updateAccounts(accounts: List<Account>) = db.withTransaction {
        db.accountDao().updateAll(accounts)
        AccountLedgerSync.sync(db.openHelper.writableDatabase)
    }

    /**
     * P2-2：把 account.ledgerIdsCsv 幂等同步进 account_ledgers 关系表。
     * 账户的新建 / 修改都会改 CSV，写完顺手同步一次，查询立刻走新表。
     */
    private suspend fun syncAccountLedgers() {
        AccountLedgerSync.sync(db.openHelper.writableDatabase)
    }

    /**
     * 删除账户：账户与它名下的账单一起进回收站（30 天内可还原），不再直接物理删除。
     */
    suspend fun deleteAccount(account: Account) {
        val at = System.currentTimeMillis()
        db.txnDao().setDeletedAtByAccount(account.id, at)
        db.accountDao().setDeletedAt(account.id, at)
    }

    /**
     * N35：删除账户但保留它名下的账单。
     *
     * 只把账户本身做软删除（进回收站），账单**原样保留**、`accountId` 一个都不改：
     * - 账单仍出现在流水 / 报表 / 统计里，收支合计不受影响；
     * - 该账户从账户页与净资产里消失，保留的账单因为账户没了也就不再计入任何账户余额；
     * - 界面拿不到账户对象时用「已删除账户」占位（见 AppViewModel.accountName）。
     * 之所以不把 accountId 置 0：置 0 会让账单变成「无账户」，按账户过滤的报表会把它
     * 归到「未分类 / 未知账户」，历史归属彻底丢失；保留原 id 至少能还原、能追溯。
     */
    suspend fun deleteAccountKeepTxns(account: Account) {
        db.accountDao().setDeletedAt(account.id, System.currentTimeMillis())
    }

    // ---------- 回收站 ----------

    fun trashTxns(ledgerId: Long): Flow<List<Txn>> = db.txnDao().observeTrash(ledgerId)

    val trashAccounts: Flow<List<Account>> = db.accountDao().observeTrash()

    /** 回收站记录默认保留 30 天 */
    val trashRetentionDays = 30

    suspend fun trashTxn(txn: Txn, at: Long = System.currentTimeMillis()) {
        db.txnDao().setDeletedAt(txn.id, at)
    }

    suspend fun restoreTxn(txn: Txn) {
        db.txnDao().clearDeletedAt(txn.id)
    }

    /** v2.40.0 · §8.7：撤销批量删除（把刚进回收站的那批拉回来） */
    suspend fun restoreTxnsByIds(ids: List<Long>) {
        if (ids.isEmpty()) return
        db.txnDao().clearDeletedAtByIds(ids)
    }

    suspend fun restoreAccount(account: Account) {
        db.accountDao().setDeletedAt(account.id, 0L)
        // 只还原当初跟着这个账户一起进回收站的那批账单
        db.txnDao().clearDeletedAtByAccount(account.id, account.deletedAt)
    }

    /** 彻底删除一笔账单（N38：连同它的标签关联行一起清掉） */
    suspend fun purgeTxn(txn: Txn) {
        db.tagDao().clearTxnTags(txn.id)
        db.receiptPhotoDao().deleteByTxn(txn.id)
        db.txnDao().purgeById(txn.id)
    }

    /** 彻底删除账户：它名下已进回收站的账单一起物理删除 */
    suspend fun purgeAccount(account: Account) {
        db.txnDao().purgeDeletedByAccount(account.id)
        // v2.76.0：持仓跟着账户走，不留孤儿行
        // v2.77.0：定投计划挂在持仓上，先删计划再删持仓
        db.holdingDao().byAccount(account.id).forEach { db.autoInvestDao().deleteByHolding(it.id) }
        db.holdingLogDao().deleteByAccount(account.id)
        db.holdingDao().deleteByAccount(account.id)
        db.accountDao().purgeById(account.id)
    }

    /** 清空回收站 */
    suspend fun purgeAllTrash(ledgerId: Long) {
        db.txnDao().expiredTrash(Long.MAX_VALUE).forEach { db.txnDao().purgeById(it.id) }
        db.accountDao().expiredTrash(Long.MAX_VALUE).forEach { acct ->
            db.txnDao().purgeDeletedByAccount(acct.id)
            db.accountDao().purgeById(acct.id)
        }
        // N59：回收站里的账本级联彻底删除（它名下的数据一起清）
        db.ledgerDao().trash().forEach { l -> purgeLedger(l) }
    }

    /** 清理超过保留期的回收站记录（打开 App 时调用） */
    suspend fun purgeExpiredTrash(now: Long = System.currentTimeMillis()) {
        val before = now - trashRetentionDays * 24L * 60 * 60 * 1000
        db.txnDao().expiredTrash(before).forEach { db.txnDao().purgeById(it.id) }
        db.accountDao().expiredTrash(before).forEach { acct ->
            db.txnDao().purgeDeletedByAccount(acct.id)
            db.accountDao().purgeById(acct.id)
        }
        // N59：过期账本级联彻底删除
        db.ledgerDao().expiredTrash(before).forEach { l -> purgeLedger(l) }
    }

    suspend fun addCategory(category: Category): Long = db.categoryDao().insert(category)

    /**
     * v2.15.25：「无」二级占位分类。
     *
     * 起因：原来记一笔可以不选二级（categoryId 直接落在一级分类上），
     * 报表、下钻、按分类的预算都按 categoryId 精确匹配，这种「半截账」在明细里
     * 既不像一级也不像二级。改成每个一级分类都挂一个叫「无」的二级：
     * 不想细分就选它，账始终有一条完整的分类路径。
     *
     * - 只补缺失的，不动已有分类；**不改历史账单**（老的一级直挂账照旧可查）
     * - 用户把这个「无」删掉也允许，下次打开 App / 记一笔时会自动补回来
     * - sortOrder 用 -1，让它排在同级第一颗
     */
    suspend fun ensurePlaceholderChildren(ledgerId: Long) {
        val all = db.categoryDao().byLedger(ledgerId)
        val parents = all.filter { it.parentId == 0L }
        parents.forEach { p ->
            val exists = all.any { it.parentId == p.id && it.name == PLACEHOLDER_CHILD }
            if (!exists) {
                db.categoryDao().insert(
                    Category(
                        ledgerId = ledgerId,
                        name = PLACEHOLDER_CHILD,
                        type = p.type,
                        isPreset = true,
                        sortOrder = -1,
                        parentId = p.id,
                        iconKey = ""
                    )
                )
            }
        }
    }

    suspend fun updateCategory(category: Category) = db.categoryDao().update(category)

    /**
     * 删除分类。
     *
     * v2.86.1：以前这里只 `deleteChildren` + `detachTransactions(自己)`，二级分类虽然被删了，
     * 但它们名下的账单 `categoryId` 还指着已经不存在的那一行 —— 账单在列表里显示「未分类」，
     * 统计里归进 0 号桶，用户点分类却找不到它们（[CategoryTree] 只好把悬空 id 当未分类兜底）。
     * 现在：
     *
     * 1. **二级分类的账单一起解绑**（一级连二级整棵删，账单落到「未分类」，不丢笔数）；
     * 2. 删的是占位「无」时，账单**归到它的一级分类**而不是未分类 —— 「无」语义就是
     *    「这个大类没细分」，把账变未分类等于凭空丢了分类归属（见 [CategoryTree.subId]）；
     * 3. 预算 / 模板 / 周期规则 / 应收应付 / 攒钱计划里指向被删分类的引用一起收拾，
     *    否则会出现「预算永远 0 已用」「周期规则补出来的账没有分类」这类悬空引用。
     */
    suspend fun deleteCategory(category: Category) = db.withTransaction {
        val kids = db.categoryDao().byLedger(category.ledgerId).filter { it.parentId == category.id }
        val removed = kids.map { it.id }.toSet() + category.id

        when {
            // 一级分类：它的二级全都会被删，账单统一解绑（含「无」占位）
            category.parentId == 0L -> {
                (kids.map { it.id } + category.id).forEach { db.categoryDao().detachTransactions(it) }
            }
            // 占位「无」：账归属一级分类，不是未分类
            category.name == PLACEHOLDER_CHILD -> {
                db.categoryDao().reassignTransactions(category.id, category.parentId)
            }
            else -> db.categoryDao().detachTransactions(category.id)
        }

        db.categoryDao().deleteChildren(category.id)
        db.categoryDao().delete(category)
        dropCategoryRefs(category.ledgerId, removed)
    }

    /**
     * v2.86.1：分类被**删除**后清理其它表上的引用。
     *
     * 预算直接删行（清成 0 会变成「不限分类的时段预算」，等于凭空多一条额度）；
     * 模板 / 周期规则 / 应收应付清成 0（0 = 未选，语义正确）；攒钱计划的数据源是多选 CSV，
     * 只把消失的 id 摘掉。
     */
    private suspend fun dropCategoryRefs(ledgerId: Long, removed: Set<Long>) {
        if (removed.isEmpty()) return
        val ids = removed.toList()
        db.budgetDao().dropByCategory(ids)
        db.templateDao().clearCategory(ids)
        db.ruleDao().clearCategory(ids)
        db.arApDao().clearCategory(ids)
        // 攒钱计划：选了被删分类的计划，把那个 id 从 CSV 里摘掉（空集合 = 所有收入分类，语义不变）
        db.savingPlanDao().byLedger(ledgerId).forEach { plan ->
            val kept = SavingLogic.csvIds(plan.categoryIdsCsv) - removed
            val csv = SavingLogic.toCsv(kept)
            if (csv != plan.categoryIdsCsv) db.savingPlanDao().update(plan.copy(categoryIdsCsv = csv))
        }
    }

    /** v2.86.1：分类被**合并**后，把指向它的引用改指到 [toId] */
    private suspend fun remapCategoryRefs(ledgerId: Long, from: Long, toId: Long) {
        val ids = listOf(from)
        db.budgetDao().remapCategory(ids, toId)
        db.templateDao().remapCategory(ids, toId)
        db.ruleDao().remapCategory(ids, toId)
        db.arApDao().remapCategory(ids, toId)
        db.savingPlanDao().byLedger(ledgerId).forEach { plan ->
            val picked = SavingLogic.csvIds(plan.categoryIdsCsv)
            if (from !in picked) return@forEach
            val csv = SavingLogic.toCsv(picked - from + toId)
            db.savingPlanDao().update(plan.copy(categoryIdsCsv = csv))
        }
    }

    // ---------- 分类管理（N27：排序 / 隐藏 / 合并） ----------

    /** 排序：把某个分类的展示顺序写回数据库（sortOrder 越小越靠前） */
    suspend fun setCategorySortOrder(id: Long, order: Int) = db.categoryDao().setSortOrder(id, order)

    /** 隐藏 / 取消隐藏：隐藏的分类不出现在记一笔等选择入口，历史账单保留 */
    suspend fun setCategoryHidden(id: Long, hidden: Boolean) = db.categoryDao().setHidden(id, hidden)

    /**
     * 分类合并（N27）：把 A 分类下的账单全部归入 B 分类，随后删除 A。
     * - A 是二级分类：账单改挂 B，直接删 A（B 可以是同级或一级分类）。
     * - A 是一级分类：账单改挂 B，A 下面的二级分类「整体挂到 B 下」，再删 A。
     *   选择「整体挂到 B 下」而不是「逐个并入 B」，是为了保留用户已经分好的二级结构：
     *   A 的二级分类语义属于 A，直接换父级即可；若逐个并入 B，会与 B 下同名二级分类混在一起，
     *   相当于凭空丢掉一层分类信息。
     */
    suspend fun mergeCategory(from: Category, to: Category) = db.withTransaction {
        db.categoryDao().reassignTransactions(from.id, to.id)
        if (from.parentId == 0L) {
            db.categoryDao().reassignChildren(from.id, to.id)
        }
        db.categoryDao().delete(from)
        // v2.86.1：预算 / 模板 / 周期规则 / 应收应付 / 攒钱计划指向 from 的一起改到 to。
        // from 的二级分类是整体挂过去的（id 没变），它们的引用**不能动**，否则
        // 「餐饮 → 咖啡」的预算会被改成绑「餐饮」这个大类，已用金额当场变大。
        remapCategoryRefs(from.ledgerId, from.id, to.id)
    }

    // ---------- 一级 / 二级互转（v2.86.0） ----------

    /**
     * 二级分类升格为一级分类：只改 `parentId` 与排序，**不动任何账单**。
     *
     * 排到同类型一级分类的末尾；`iconKey` 清空，让它走「按名字自动匹配 → 按顺序分配预设图标」
     * 那套（二级分类本来就没有独立图标，留着旧 key 会显示成一堆 `Label`）。
     */
    suspend fun promoteCategory(category: Category) {
        val all = db.categoryDao().byLedger(category.ledgerId)
        val order = (all.filter { it.type == category.type && it.parentId == 0L }
            .maxOfOrNull { it.sortOrder } ?: -1) + 1
        db.categoryDao().update(category.copy(parentId = 0L, sortOrder = order, iconKey = ""))
    }

    /**
     * 一级分类降格为二级分类（挂到 [parent] 下）。
     *
     * ⚠️ 不允许出现三级分类，所以它原来的二级分类**必须就地消化**：
     * 先把每个子分类的账单改挂到它自己（语义不变 —— 都还是「这个分类没细分」），
     * 再删掉这些子分类，最后把它挂到目标父级下。返回被并入的子分类个数，
     * 供提示文案写清「丢了多少细分」。
     *
     * 单事务：账单改挂、子分类删除、父级变更要么全成，要么全不成。
     */
    suspend fun demoteCategory(from: Category, parent: Category): Int {
        val all = db.categoryDao().byLedger(from.ledgerId)
        val kids = all.filter { it.parentId == from.id }
        val order = (all.filter { it.parentId == parent.id }.maxOfOrNull { it.sortOrder } ?: -1) + 1
        db.withTransaction {
            kids.forEach { db.categoryDao().reassignTransactions(it.id, from.id) }
            kids.forEach { db.categoryDao().delete(it) }
            db.categoryDao().update(from.copy(parentId = parent.id, sortOrder = order))
            // v2.86.1：被并入的那些二级分类已经不存在了，它们身上的
            // 预算 / 模板 / 周期规则 / 应收应付 / 攒钱引用一起清掉（账单已改挂到 from，不受影响）
            dropCategoryRefs(from.ledgerId, kids.map { it.id }.toSet())
        }
        return kids.size
    }

    suspend fun setBudget(ledgerId: Long, cents: Long) = db.ledgerDao().setBudget(ledgerId, cents)

    // ---------- 自定义预算（N30：自定义事项 + 自定义时间段） ----------

    suspend fun addBudget(budget: Budget): Long = db.budgetDao().insert(budget)

    suspend fun updateBudget(budget: Budget) = db.budgetDao().update(budget)

    /** 暂停 / 启用：只改开关，定义与历史统计都保留 */
    suspend fun setBudgetEnabled(id: Long, enabled: Boolean) = db.budgetDao().setEnabled(id, enabled)
    // ---------------- 攒钱计划（v2.64.0） ----------------

    suspend fun addSavingPlan(plan: SavingPlan): Long = db.savingPlanDao().insert(plan)

    suspend fun updateSavingPlan(plan: SavingPlan) = db.savingPlanDao().update(plan)

    /** 勾选 / 取消「已完成」：只改这两个字段，规则与历史都不动 */
    suspend fun setSavingDone(plan: SavingPlan, done: Boolean) =
        db.savingPlanDao().setDone(plan.id, done, if (done) System.currentTimeMillis() else 0L)

    suspend fun deleteSavingPlan(plan: SavingPlan) = db.savingPlanDao().delete(plan)

    // ---------------- 报销管理（v2.69.0） ----------------

    fun reimbursements(ledgerId: Long): Flow<List<Reimburse>> =
        db.reimburseDao().observeByLedger(ledgerId)

    /** 全部报销成员明细：列表页显示「N 笔」时一次性取完，别逐单查 */
    fun reimburseItems(): Flow<List<ReimburseItem>> = db.reimburseDao().observeAllItems()

    suspend fun reimburseItemsOf(reimburseId: Long): List<ReimburseItem> =
        db.reimburseDao().itemsOf(reimburseId)

    /**
     * 「报销款」收入分类：**懒创建**。
     *
     * 不在迁移里给每个账本播种 —— 从不报销的人不该平白多一个分类。
     * 第一次真正生成报销收入时建一个一级分类 + 一个「无」二级占位，
     * 结构与预设分类保持一致（这样记一笔里能正常选到它）。
     * 用户删掉它也没关系，下次报销会重新建。
     */
    suspend fun ensureReimburseCategory(ledgerId: Long): Long =
        ensureCategory(ledgerId, CategoryType.INCOME, REIMBURSE_CATEGORY, "reimburse")

    /**
     * 一级分类懒创建（v2.76.2 从报销款那套抽出来）。
     *
     * 建一个一级分类 + 一个「无」二级占位，结构与预设分类一致（记一笔里能正常选到）。
     * 按 `(账本, 类型, 名称)` 查重，用户删掉也没关系，下次用到会重建。
     */
    suspend fun ensureCategory(
        ledgerId: Long,
        type: CategoryType,
        name: String,
        iconKey: String
    ): Long = db.withTransaction {
        db.categoryDao().findByName(ledgerId, type, name, 0L)?.id
            ?: run {
                val order = db.categoryDao().byLedger(ledgerId)
                    .filter { it.parentId == 0L && it.type == type }
                    .maxOfOrNull { it.sortOrder }?.plus(1) ?: 0
                val id = db.categoryDao().insert(
                    Category(
                        ledgerId = ledgerId,
                        name = name,
                        type = type,
                        isPreset = false,
                        sortOrder = order,
                        parentId = 0L,
                        iconKey = iconKey
                    )
                )
                db.categoryDao().insert(
                    Category(
                        ledgerId = ledgerId,
                        name = PLACEHOLDER_CHILD,
                        type = type,
                        isPreset = false,
                        sortOrder = -1,
                        parentId = id
                    )
                )
                id
            }
    }

    /** 「投资收益」收入分类（分红、卖出落袋收益用，懒创建） */
    suspend fun ensureInvestIncomeCategory(ledgerId: Long): Long =
        ensureCategory(ledgerId, CategoryType.INCOME, INVEST_INCOME_CATEGORY, "invest")

    /** 「投资亏损」支出分类（亏损卖出用，懒创建；账单本身 `excludeFromStats`） */
    suspend fun ensureInvestLossCategory(ledgerId: Long): Long =
        ensureCategory(ledgerId, CategoryType.EXPENSE, INVEST_LOSS_CATEGORY, "invest")

    /**
     * 卖出持仓（v2.78.0 重做金额口径）。
     *
     * 卖出只是「份额变回现金」，**总资产一分不该少**。所以拆成两笔到账构成：
     * 1. **本金回流**（`soldCost`，`excludeFromStats`）——钱换了形态，不是新赚的收入；
     * 2. **落袋差额**（`gain = 到账 − 本金`）——赚了记「投资收益」并计入收支，亏了记
     *    「投资亏损」但不计收支。①+② 合计正好等于到账金额。
     *
     * 钱去哪儿由 [toAccountId] 决定：传 `0` 或本账户 id = **留在基金账户里当现金**
     * （最常见：卖掉后再买别的产品），否则从基金账户互转到目标账户（互转不进收支）。
     *
     * 持仓按 `到账 / 市值` 等比缩水，全卖直接删行；子账户流水留一条「卖出」。
     *
     * ⚠️ v2.77.0 只记了差额 + 一笔互转，导致卖出后净资产凭空少掉「成本」那一截，本版修正。
     */
    suspend fun sellHolding(
        holding: Holding,
        proceedsCents: Long,
        toAccountId: Long,
        allOut: Boolean,
        dateMillis: Long
    ): Boolean {
        if (proceedsCents <= 0L) return false
        val now = System.currentTimeMillis()
        return db.withTransaction {
            val p = if (holding.valueCents <= 0L) 1.0
            else (proceedsCents.toDouble() / holding.valueCents).coerceAtMost(1.0)
            val full = allOut || p >= 1.0
            val soldCost = if (full) holding.costCents else Math.round(holding.costCents * p)
            val gain = proceedsCents - soldCost
            val soldUnits = if (full) holding.units else holding.units * p
            val newValue = if (full) 0L else Math.round(holding.valueCents * (1.0 - p))
            val newCost = holding.costCents - soldCost
            val newUnits = holding.units - soldUnits

            if (full) {
                db.holdingDao().deleteById(holding.id)
            } else {
                db.holdingDao().update(
                    holding.copy(units = newUnits, costCents = newCost, valueCents = newValue, updatedAt = now)
                )
            }

            insertLog(
                holding = holding,
                type = HoldingLog.TYPE_SELL,
                amountCents = proceedsCents,
                unitsDelta = -soldUnits,
                unitsAfter = newUnits,
                valueAfter = newValue,
                costAfter = newCost,
                gainCents = gain,
                note = if (toAccountId == 0L || toAccountId == holding.accountId) "留在账户" else "转到目标账户",
                dateMillis = dateMillis,
                toAccountId = toAccountId,
                allOut = full
            )
            true
        }
    }

    suspend fun recordHoldingDividend(
        holding: Holding,
        amountCents: Long,
        reinvest: Boolean,
        dateMillis: Long
    ): Boolean {
        if (amountCents <= 0L) return false
        if (reinvest && holding.netValue <= 0.0) return false
        val now = System.currentTimeMillis()
        return db.withTransaction {
            if (reinvest) {
                val addUnits = amountCents / 100.0 / holding.netValue
                val updated = holding.copy(units = holding.units + addUnits, updatedAt = now)
                db.holdingDao().update(updated)
                insertLog(
                    holding = updated,
                    type = HoldingLog.TYPE_REINVEST,
                    amountCents = amountCents,
                    unitsDelta = addUnits,
                    unitsAfter = updated.units,
                    note = "红利再投",
                    dateMillis = dateMillis
                )
            } else {
                insertLog(
                    holding = holding,
                    type = HoldingLog.TYPE_DIVIDEND,
                    amountCents = amountCents,
                    note = "现金分红",
                    dateMillis = dateMillis
                )
            }
            true
        }
    }

    /** 「投资买入」支出分类（加仓 / 定投扣款用，懒创建） */
    suspend fun ensureInvestBuyCategory(ledgerId: Long): Long =
        ensureCategory(ledgerId, CategoryType.EXPENSE, INVEST_BUY_CATEGORY, "invest")

    /**
     * 加仓（v2.77.0）：从账户余额里扣钱，按净值折成份额加到持仓上。
     *
     * 一个事务做两件事：
     * 1. **记一笔「投资买入」支出**（`excludeFromStats = true`）—— 钱真的从账户里出去了，
     *    余额必须跟着减少，否则账实不符；但这笔不是消费，不进支出曲线、预算和报表。
     * 2. **持仓加份额与成本**：`units += 金额 / 净值`、`costCents += 金额`、`valueCents += 金额`。
     *    按买入价计入市值，所以加仓本身不产生浮盈浮亏。
     *
     * **允许透支**：这里不校验余额，扣完余额可能是负的（用户明确要求）。
     * 未分配额度也会因此变成负数，页面按「透支」展示，不拦。
     */
    suspend fun addPosition(
        holding: Holding,
        amountCents: Long,
        netValue: Double,
        dateMillis: Long
    ): Boolean {
        if (amountCents <= 0L) return false
        val now = System.currentTimeMillis()
        return db.withTransaction {
            val nav = if (netValue > 0.0) netValue else holding.netValue
            val addUnits = AutoInvestLogic.unitsOf(amountCents, nav)
            val updated = holding.copy(
                units = holding.units + addUnits,
                costCents = holding.costCents + amountCents,
                valueCents = holding.valueCents + amountCents,
                netValue = nav,
                updatedAt = now
            )
            db.holdingDao().update(updated)
            insertLog(
                holding = updated,
                type = HoldingLog.TYPE_ADD,
                amountCents = amountCents,
                unitsDelta = addUnits,
                unitsAfter = updated.units,
                netValue = nav,
                valueAfter = updated.valueCents,
                costAfter = updated.costCents,
                note = "按净值 " + nav + " 加仓",
                dateMillis = dateMillis
            )
            true
        }
    }

    // ---------------- 定投（v2.77.0） ----------------

    fun autoInvests(ledgerId: Long): Flow<List<AutoInvest>> = db.autoInvestDao().observeByLedger(ledgerId)

    suspend fun autoInvestsOfHolding(holdingId: Long): List<AutoInvest> =
        db.autoInvestDao().byHolding(holdingId)

    /**
     * 新建定投。第一次扣款从**下一个周期**开始（今天正好是扣款日也顺延），
     * 避免刚点开启就立刻扣一笔。
     */
    suspend fun createAutoInvest(
        ledgerId: Long,
        holdingId: Long,
        amountCents: Long,
        period: String,
        dayOfPeriod: Int,
        allowOverdraft: Boolean
    ): Long {
        if (amountCents <= 0L || holdingId == 0L) return 0L
        val next = AutoInvestLogic.firstAtMillis(period, dayOfPeriod, LocalDate.now())
        return db.autoInvestDao().insert(
            AutoInvest(
                ledgerId = ledgerId,
                holdingId = holdingId,
                amountCents = amountCents,
                period = period,
                dayOfPeriod = dayOfPeriod,
                allowOverdraft = allowOverdraft,
                enabled = true,
                nextAt = next
            )
        )
    }

    /** 改金额 / 周期 / 日 / 透支开关；改完从下一个周期重新算，已扣的历史不动 */
    suspend fun updateAutoInvest(
        plan: AutoInvest,
        amountCents: Long,
        period: String,
        dayOfPeriod: Int,
        allowOverdraft: Boolean
    ) {
        if (amountCents <= 0L) return
        db.autoInvestDao().update(
            plan.copy(
                amountCents = amountCents,
                period = period,
                dayOfPeriod = dayOfPeriod,
                allowOverdraft = allowOverdraft,
                nextAt = AutoInvestLogic.firstAtMillis(period, dayOfPeriod, LocalDate.now())
            )
        )
    }

    suspend fun setAutoInvestEnabled(plan: AutoInvest, enabled: Boolean) {
        db.autoInvestDao().update(plan.copy(enabled = enabled))
    }

    suspend fun deleteAutoInvest(id: Long) = db.autoInvestDao().deleteById(id)

    /**
     * 把到期的定投补跑（v2.77.0）。
     *
     * App 打开时调一次：纯本地记账不做后台服务，关掉 App 那几天漏的期数在这里一次补齐，
     * 每期按**当时的持仓净值**折算份额（净值只由用户自己更新，所以就是最近一次填的值）。
     *
     * @return 实际扣了几期
     */
    suspend fun runDueAutoInvest(now: Long = System.currentTimeMillis()): Int {
        val due = db.autoInvestDao().due(now)
        if (due.isEmpty()) return 0
        var ran = 0
        return db.withTransaction {
            val balCache = HashMap<Long, Long>()
            suspend fun balanceOf(accountId: Long, ledgerId: Long): Long =
                balCache.getOrPut(accountId) {
                    balancesOf(db.accountDao().byLedger(ledgerId), db.txnDao().byLedger(ledgerId))
                        .firstOrNull { it.account.id == accountId }?.balanceCents ?: 0L
                }

            for (raw in due) {
                var plan = raw
                // 持仓被删了，计划没有意义，直接停用
                val found = db.holdingDao().byId(plan.holdingId) ?: run {
                    db.autoInvestDao().update(plan.copy(enabled = false))
                    continue
                }
                // 用独立变量：while 里要持续持有最新的份额 / 成本
                var holding: Holding = found
                var guard = 0
                while (plan.nextAt <= now && guard < AUTO_INVEST_MAX_CATCH_UP) {
                    val amount = plan.amountCents
                    val balance = if (plan.allowOverdraft) Long.MAX_VALUE
                    else balanceOf(holding.accountId, holding.ledgerId)
                    if (amount > 0L && (plan.allowOverdraft || balance >= amount)) {
                        val addUnits = AutoInvestLogic.unitsOf(amount, holding.netValue)
                        holding = holding.copy(
                            units = holding.units + addUnits,
                            costCents = holding.costCents + amount,
                            valueCents = holding.valueCents + amount,
                            updatedAt = now
                        )
                        db.holdingDao().update(holding)
                        // v2.78.0：每期扣款在子账户流水里留一条（账单由 insertLog 顺手写）
                        insertLog(
                            holding = holding,
                            type = HoldingLog.TYPE_AUTO,
                            amountCents = amount,
                            unitsDelta = addUnits,
                            unitsAfter = holding.units,
                            valueAfter = holding.valueCents,
                            costAfter = holding.costCents,
                            note = "定投扣款",
                            dateMillis = plan.nextAt
                        )
                        if (!plan.allowOverdraft) {
                            balCache[holding.accountId] = balance - amount
                        }
                        ran++
                    }
                    plan = plan.copy(
                        lastRunAt = plan.nextAt,
                        nextAt = AutoInvestLogic.atMorning(
                            AutoInvestLogic.advance(
                                AutoInvestLogic.millisToDate(plan.nextAt),
                                plan.period,
                                plan.dayOfPeriod
                            )
                        )
                    )
                    guard++
                }
                // 补满上限还没追上今天：直接把下次扣款推到未来，别每次都跑满 24 期
                if (plan.nextAt <= now) {
                    val today = AutoInvestLogic.millisToDate(now)
                    var d = AutoInvestLogic.millisToDate(plan.nextAt)
                    while (!d.isAfter(today)) d = AutoInvestLogic.advance(d, plan.period, plan.dayOfPeriod)
                    plan = plan.copy(nextAt = AutoInvestLogic.atMorning(d))
                }
                db.autoInvestDao().update(plan)
            }
            ran
        }
    }

    /**
     * 创建报销单：**在同一事务里**写收入流水 + 报销单 + 成员明细 + 累加各账单已报金额。
     *
     * @param items 账单 id to 本次报销金额（分）。界面已经校验过，这里再按剩余额度封顶一次，
     *              避免编辑过账单金额后把额度报成负数。
     * @return 报销单 id；没有可报金额 / 收款账户无效时返回 0
     */
    suspend fun createReimbursement(
        ledgerId: Long,
        title: String,
        accountId: Long,
        dateMillis: Long,
        items: List<Pair<Long, Long>>
    ): Long {
        if (items.isEmpty() || accountId == 0L) return 0L
        return db.withTransaction {
            val rows = items.mapNotNull { (txnId, cents) ->
                val t = db.txnDao().byId(txnId) ?: return@mapNotNull null
                val room = reimburseableCents(t)
                val amount = cents.coerceIn(0L, room)
                if (amount <= 0L) null else Triple(t, amount, room)
            }
            if (rows.isEmpty()) return@withTransaction 0L

            val total = rows.sumOf { it.second }
            val categoryId = ensureReimburseCategory(ledgerId)
            val incomeId = db.txnDao().insert(
                Txn(
                    ledgerId = ledgerId,
                    accountId = accountId,
                    categoryId = categoryId,
                    type = TxnType.INCOME,
                    amountCents = total,
                    note = title.ifBlank { "报销到账" },
                    dateMillis = dateMillis
                )
            )
            val reimburseId = db.reimburseDao().insert(
                Reimburse(
                    ledgerId = ledgerId,
                    title = title,
                    accountId = accountId,
                    amountCents = total,
                    dateMillis = dateMillis,
                    txnId = incomeId
                )
            )
            db.reimburseDao().insertItems(
                rows.map { (t, amount, room) ->
                    ReimburseItem(
                        reimburseId = reimburseId,
                        txnId = t.id,
                        amountCents = amount,
                        sourceCents = room
                    )
                }
            )
            rows.forEach {
                db.txnDao().addReimbursedCents(it.first.id, it.second)
                // v2.71.0：报过就摘掉「待报销」标记 —— 攒着要报的东西已经交上去了，
                // 还留着那颗绿标只会让人以为没报
                db.txnDao().setReimburseMarked(it.first.id, false)
            }
            reimburseId
        }
    }

    /**
     * 撤销报销单：删单 + 删明细 + 回滚每条账单的已报金额 + **硬删**那笔收入流水。
     *
     * 收入流水是报销单自动生成的，进回收站只会让人困惑（「我没删过收入啊」），
     * 所以直接物理删除；原始支出账单从头到尾没被动过，也不受任何影响。
     */
    suspend fun deleteReimbursement(reimburse: Reimburse) {
        db.withTransaction {
            db.reimburseDao().itemsOf(reimburse.id).forEach { item ->
                db.txnDao().addReimbursedCents(item.txnId, -item.amountCents)
                // 撤销 = 「这笔还没报成」，放回待报销，用户不用再去记一笔里按一次
                db.txnDao().setReimburseMarked(item.txnId, true)
            }
            db.reimburseDao().deleteItems(reimburse.id)
            db.reimburseDao().deleteById(reimburse.id)
            if (reimburse.txnId != 0L) db.txnDao().purgeById(reimburse.txnId)
        }
    }

    /** 删除预算定义：只删这一条预算，历史账单与收支统计完全不受影响 */
    suspend fun deleteBudget(budget: Budget) = db.budgetDao().delete(budget)

    // ---------- 应收应付（N44 / N45 修正：不计入余额、不进主页账单流） ----------

    suspend fun addArAp(item: ArAp): Long = db.arApDao().insert(item)

    /** F53：编辑已有应收 / 应付记录（金额 / 分类 / 账户 / 备注 / 类型等） */
    suspend fun updateArAp(item: ArAp) = db.arApDao().update(item)

    suspend fun deleteArAp(item: ArAp) = db.arApDao().delete(item)

    /**
     * 结算（收款 / 付款）——N45 / 修正 2 / 修正 3。
     *
     * 在**同一个事务**里完成两件事：生成真实账单（进入主页账单流并计入余额）、处理原记录。
     * - [merge] = true：多笔合并成一笔账单，账单金额 = [actualCents]，按记录时间先后分摊到各条；
     * - [merge] = false：每笔各自生成一笔账单，金额 = 该笔剩余金额；
     * - 完全结清的记录直接**删除**（修正 3：列表不再显示，只在主页账单流保留账单）；
     * - 只结清一部分的保留本行并累计 [ArAp.settledCents]（分批收款 / 付款），
     *   剩余金额下次可再结算，不会被重复生成账单。
     */
    suspend fun settleArAps(
        ledgerId: Long,
        items: List<ArAp>,
        accountId: Long,
        actualCents: Long,
        at: Long,
        reason: String,
        merge: Boolean
    ) {
        if (items.isEmpty() || accountId == 0L || actualCents <= 0L) return
        db.withTransaction {
            val sorted = items.sortedWith(compareBy({ it.dateMillis }, { it.id }))
            val receivable = sorted.first().direction == ArApDirection.RECEIVABLE
            val type = if (receivable) TxnType.INCOME else TxnType.EXPENSE
            val verb = if (receivable) "收款" else "付款"
            val head = if (receivable) "应收" else "应付"
            val counterparty = sorted.mapNotNull { it.counterparty.ifBlank { null } }
                .distinct().joinToString("、")
            val remainingTotal = sorted.sumOf { (it.amountCents - it.settledCents).coerceAtLeast(0L) }

            // F49：结算生成的账单**继承原应收应付记录的分类**，不再一律落到「其他」。
            // 只要分类还在（未被删除）就照搬，不按方向过滤——「餐饮」的应收款结算后账单分类仍是「餐饮」；
            // 分类确实已删掉时才退回该方向的默认分类（原先的行为）。
            val cats = db.categoryDao().byLedger(ledgerId)
            fun ownCategory(id: Long): Long =
                cats.firstOrNull { it.id == id }?.id ?: 0L
            val fallbackCategory = defaultCategoryFor(ledgerId, type)
            // 合并多笔时：只有所有记录的分类一致才整体沿用，否则退回默认分类
            val sharedCategory = sorted.map { ownCategory(it.categoryId) }
                .distinct()
                .singleOrNull()
                ?.takeIf { it != 0L }
                ?: fallbackCategory

            if (merge) {
                val note = buildString {
                    append(verb)
                    if (sorted.size > 1) append("（合并 ").append(sorted.size).append(" 笔）")
                    if (actualCents != remainingTotal) {
                        val d = actualCents - remainingTotal
                        append("，实").append(verb).append(" ").append(Money.withSymbol(actualCents))
                            .append("（与").append(head).append("差额 ")
                            .append(if (d > 0) "+" else "-")
                            .append(Money.text(if (d < 0) -d else d)).append("）")
                    }
                    if (reason.isNotBlank()) append("：").append(reason.trim())
                }
                val txnId = db.txnDao().insert(
                    Txn(
                        ledgerId = ledgerId, accountId = accountId, categoryId = sharedCategory,
                        type = type, amountCents = actualCents, counterparty = counterparty,
                        note = note, dateMillis = at, createdAt = at
                    )
                )
                var left = actualCents
                for (item in sorted) {
                    if (left <= 0L) break
                    val remain = (item.amountCents - item.settledCents).coerceAtLeast(0L)
                    when {
                        remain <= 0L -> db.arApDao().deleteById(item.id)
                        left >= remain -> {
                            db.arApDao().deleteById(item.id)
                            left -= remain
                        }
                        else -> {
                            db.arApDao().settlePartial(item.id, left, at, txnId)
                            left = 0L
                        }
                    }
                }
            } else {
                for (item in sorted) {
                    val remain = (item.amountCents - item.settledCents).coerceAtLeast(0L)
                    db.txnDao().insert(
                        Txn(
                            ledgerId = ledgerId, accountId = accountId,
                            // F49：不合并时每笔账单各用自己原来的分类
                            categoryId = ownCategory(item.categoryId).takeIf { it != 0L }
                                ?: fallbackCategory,
                            type = type, amountCents = remain, counterparty = item.counterparty,
                            note = verb + item.note.let { if (it.isBlank()) "" else "：" + it },
                            dateMillis = at, createdAt = at
                        )
                    )
                    db.arApDao().deleteById(item.id)
                }
            }
        }
    }

    /**
     * N50 销账：放弃剩余未收 / 未付的金额（不再收 / 不再付这笔差额）。
     * 与「结算完成即删除」共用同一条清理链路——记录直接从应收应付列表移除，
     * **不生成任何账单**，因此主页账单与余额都不受影响；应收应付总额（剩余口径）随之扣减。
     */
    suspend fun writeOffArAps(items: List<ArAp>) {
        if (items.isEmpty()) return
        db.withTransaction { items.forEach { db.arApDao().deleteById(it.id) } }
    }

    /**
     * 合并收款 / 付款生成的账单用一个「像样」的分类：
     * 优先该类型下名字含「收款」/「付款」的分类，其次含「其他」的，再否则用该类型第一个一级分类。
     * 找不到就返回 0（未分类），不会凭空新建分类。
     */
    suspend fun defaultCategoryFor(ledgerId: Long, type: TxnType): Long {
        val want = if (type == TxnType.INCOME) "收款" else "付款"
        val cats = db.categoryDao().byLedger(ledgerId)
            .filter { it.parentId == 0L && it.type == toCategoryType(type) }
        return cats.firstOrNull { it.name.contains(want) }?.id
            ?: cats.firstOrNull { it.name.contains("其他") }?.id
            ?: cats.firstOrNull()?.id
            ?: 0L
    }

    private fun toCategoryType(type: TxnType): CategoryType =
        if (type == TxnType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE

    // ---------- 账户类型（N19：按账本自定义分组） ----------

    /** 新建自定义类型：排在该账本类型列表末尾 */
    suspend fun addAccountType(ledgerId: Long, name: String): Long {
        val order = db.accountTypeDao().byLedger(ledgerId).size
        return db.accountTypeDao().insert(
            AccountTypeEntity(ledgerId = ledgerId, name = name, sortOrder = order)
        )
    }

    /**
     * 重命名类型：先把该账本下这个类型名下的账户改成新名字，再改类型名，
     * 所以账户数据本身不受影响，「改名后账户自动归入新名称」。
     */
    suspend fun renameAccountType(type: AccountTypeEntity, newName: String) {
        db.accountDao().renameTypeByLedger(type.ledgerId, type.name, newName)
        db.accountTypeDao().rename(type.ledgerId, type.name, newName)
    }

    /**
     * v2.9.1v1：账户类型排序。
     *
     * 按传入顺序把 sortOrder 重写成 0..n-1。类型数量很少（预设 5 个 + 用户新建），
     * 逐条 update 足够；账户页与账户排序页的分组顺序都读这份 sortOrder，所以改完立即生效，
     * 组内账户的相对顺序不受影响（账户自己有 account.sortOrder）。
     */
    suspend fun reorderAccountTypes(ordered: List<AccountTypeEntity>) {
        ordered.forEachIndexed { i, t -> db.accountTypeDao().update(t.copy(sortOrder = i)) }
    }

    /**
     * 删除类型：先把该类型下的账户一次性迁到 [migrateToName]，再删类型，
     * 禁止静默丢账户（调用方必须先让用户选好迁移目标）。
     */
    suspend fun deleteAccountType(type: AccountTypeEntity, migrateToName: String) {
        db.accountDao().renameTypeByLedger(type.ledgerId, type.name, migrateToName)
        db.accountTypeDao().delete(type)
    }

    /** 兜底：账本一个类型都没有时补上预设类型（老库升级后 / 从旧备份恢复） */
    suspend fun seedAccountTypesIfEmpty(ledgerId: Long) {
        if (db.accountTypeDao().count(ledgerId) == 0) {
            db.accountTypeDao().insertAll(Seed.presetAccountTypes(ledgerId))
        }
    }

    // ---------------- 互转类型（N26：按账本自定义互转胶囊） ----------------

    /** 新建自定义互转类型，排在当前账本列表末尾 */
    suspend fun addTransferKind(ledgerId: Long, name: String): Long {
        val order = db.transferKindDao().byLedger(ledgerId).size
        return db.transferKindDao().insert(
            TransferKindEntity(ledgerId = ledgerId, name = name, sortOrder = order)
        )
    }

    /**
     * 重命名互转类型：先把该账本下这个类型的历史账单改成新名字，再改类型名，
     * 所以已有流水不会丢标记（老账单不会被「遗弃」在类型列表之外）。
     */
    suspend fun renameTransferKind(kind: TransferKindEntity, newName: String) {
        db.txnDao().renameTransferKindByLedger(kind.ledgerId, kind.name, newName)
        db.transferKindDao().rename(kind.ledgerId, kind.name, newName)
    }

    /**
     * 删除互转类型：先把该类型下的历史账单整体迁到 [migrateToName] 再删类型，
     * 禁止静默丢标记（调用方必须先让用户选好迁移目标）。
     */
    suspend fun deleteTransferKind(kind: TransferKindEntity, migrateToName: String) {
        db.txnDao().renameTransferKindByLedger(kind.ledgerId, kind.name, migrateToName)
        db.transferKindDao().delete(kind)
    }

    /** 兜底：账本一个互转类型都没有时补上预设 */
    suspend fun seedTransferKindsIfEmpty(ledgerId: Long) {
        if (db.transferKindDao().count(ledgerId) == 0) {
            db.transferKindDao().insertAll(Seed.presetTransferKinds(ledgerId))
        }
    }

    // ---------------- 标签（N38：按账本自定义标签 + 账单多标签） ----------------

    /** 新建标签：排在当前账本标签列表末尾，返回新标签 id */
    suspend fun addTag(ledgerId: Long, name: String, colorIndex: Int = 0): Long {
        val order = db.tagDao().byLedger(ledgerId).size
        return db.tagDao().insert(
            TagEntity(ledgerId = ledgerId, name = name, sortOrder = order, colorIndex = colorIndex)
        )
    }

    /** 重命名标签：只改标签名，账单与它已打的标签关联都不受影响 */
    suspend fun renameTag(tag: TagEntity, newName: String) =
        db.tagDao().rename(tag.ledgerId, tag.name, newName)

    /** v2.43.0：改标签颜色（下标，见 ui/CatStyle.kt 的 TagPalette）。越界由 DAO 前的调用方夹好 */
    suspend fun setTagColor(tagId: Long, colorIndex: Int) =
        db.tagDao().setColor(tagId, colorIndex)

    /**
     * 删除标签：先清掉所有账单与它的关联行，再删标签本身。
     * 已用过它的账单只是少一个标签，账单、金额与统计完全不受影响。
     */
    suspend fun deleteTag(tag: TagEntity) {
        db.tagDao().deleteLinksByTag(tag.id)
        db.tagDao().delete(tag)
    }

    /**
     * 给账单写标签（N38）：事务内先清空旧关联再批量插入，保证「多标签」一次写对。
     * 已去重；空列表表示清空这笔账单的全部标签。
     */
    suspend fun setTxnTags(txnId: Long, tagIds: List<Long>) {
        if (txnId <= 0L) return
        db.withTransaction {
            db.tagDao().clearTxnTags(txnId)
            val ids = tagIds.distinct()
            if (ids.isNotEmpty()) {
                db.tagDao().insertLinks(ids.map { TxnTagEntity(txnId, it) })
            }
        }
    }

    /** 某笔账单已选的标签 id（编辑账单时回显） */
    suspend fun tagIdsOf(txnId: Long): List<Long> = db.tagDao().tagIdsOf(txnId)

    /**
     * 批量覆盖标签（v2.40.0 · §8.7）：整批账单的标签集合统一换成 [tagIds]。
     * 一个事务里全部写完，中途失败不会只改了一半。
     */
    suspend fun setTagsForTxns(txnIds: List<Long>, tagIds: List<Long>) {
        val ids = txnIds.filter { it > 0L }
        if (ids.isEmpty()) return
        db.withTransaction {
            ids.forEach { txnId ->
                db.tagDao().clearTxnTags(txnId)
                val tags = tagIds.distinct()
                if (tags.isNotEmpty()) db.tagDao().insertLinks(tags.map { TxnTagEntity(txnId, it) })
            }
        }
    }

    // ---------- 小票照片（N56） ----------

    /** 某笔账单的小票照片（按拍摄顺序） */
    fun receiptPhotos(txnId: Long): Flow<List<ReceiptPhoto>> =
        db.receiptPhotoDao().observeByTxn(txnId)

    /** 记一张小票：文件已由 util/ReceiptStore 落盘，这里只写路径 */
    suspend fun addReceiptPhoto(txnId: Long, filePath: String): Long =
        db.receiptPhotoDao().insert(ReceiptPhoto(txnId = txnId, filePath = filePath))

    /** 删一张小票：只删库记录，文件由调用方删（失败不影响记录删除） */
    suspend fun deleteReceiptPhoto(photo: ReceiptPhoto) =
        db.receiptPhotoDao().deleteById(photo.id)

    /** 清掉某笔账单的全部小票记录（彻底删除账单时调用） */
    suspend fun clearReceiptPhotos(txnId: Long) =
        db.receiptPhotoDao().deleteByTxn(txnId)

    suspend fun addLedger(name: String): Long =
        db.ledgerDao().insert(Ledger(name = name, isDefault = false, monthlyBudgetCents = 0L))

    suspend fun renameLedger(ledger: Ledger, name: String) =
        db.ledgerDao().update(ledger.copy(name = name))

    /**
     * N59：删除账本改**软删除**——账本本身进回收站（30 天内可还原），
     * 它下面的账单 / 账户 / 分类 / 周期规则全部原样保留，还原账本时一切照旧。
     * 彻底删除（回收站里操作）才级联清空，见 [purgeLedger]。
     */
    suspend fun deleteLedger(ledger: Ledger) {
        db.ledgerDao().setDeletedAt(ledger.id, System.currentTimeMillis())
    }

    /** N59：还原账本（连同它名下的全部数据） */
    suspend fun restoreLedger(ledger: Ledger) {
        db.ledgerDao().setDeletedAt(ledger.id, 0L)
    }

    /** N59：彻底删除账本（回收站里操作）：级联清空该账本的所有数据 */
    suspend fun purgeLedger(ledger: Ledger) {
        db.txnDao().deleteByLedger(ledger.id)
        db.accountDao().deleteByLedger(ledger.id)
        db.categoryDao().deleteByLedger(ledger.id)
        db.ruleDao().deleteByLedger(ledger.id)
        db.accountTypeDao().deleteByLedger(ledger.id)
        db.budgetDao().deleteByLedger(ledger.id)
        // N38：先清关联行再删标签，避免留下悬空的 txn_tags
        db.tagDao().deleteLinksByLedger(ledger.id)
        db.tagDao().deleteByLedger(ledger.id)
        db.arApDao().deleteByLedger(ledger.id)
        // v2.42.0：记账模板也是账本私有数据，彻底删除账本时一起清
        db.templateDao().deleteByLedger(ledger.id)
        // N56：小票照片记录跟着账本一起清（文件由调用方按目录清理）
        db.receiptPhotoDao().deleteByLedger(ledger.id)
        // v2.64.0 / v2.69.0：攒钱计划与报销单也是账本私有数据
        db.savingPlanDao().deleteByLedger(ledger.id)
        db.reimburseDao().deleteItemsByLedger(ledger.id)
        db.reimburseDao().deleteByLedger(ledger.id)
        // v2.76.0：投资理财持仓跟着账本一起清（v2.77.0 定投计划一起）
        db.autoInvestDao().deleteByLedger(ledger.id)
        db.holdingLogDao().deleteByLedger(ledger.id)
        db.holdingDao().deleteByLedger(ledger.id)
        db.holdingGroupDao().deleteByLedger(ledger.id)
        db.ledgerDao().purgeById(ledger.id)
        // P2-2：账户没了，关系表里的行交给同步清掉（悬空行无害，但顺手清干净）
        syncAccountLedgers()
    }

    suspend fun clearTransactions(ledgerId: Long) = db.txnDao().deleteByLedger(ledgerId)

    // ---------------- 记账模板（v2.42.0 · §8.6） ----------------

    fun observeTemplates(ledgerId: Long): Flow<List<BillTemplate>> = db.templateDao().observeByLedger(ledgerId)

    suspend fun templates(ledgerId: Long): List<BillTemplate> = db.templateDao().byLedger(ledgerId)

    suspend fun addTemplate(template: BillTemplate): Long = db.templateDao().insert(template)

    suspend fun updateTemplate(template: BillTemplate) = db.templateDao().update(template)

    suspend fun deleteTemplate(template: BillTemplate) = db.templateDao().delete(template)

    /**
     * 套用一次：使用次数 +1（横条排序用）。**故意不在这里写账单** ——
     * 模板只是把字段填进面板，用户还要确认金额、可能改分类，落库仍然走正常保存路径。
     */
    suspend fun bumpTemplateUse(id: Long) = db.templateDao().bumpUseCount(id)

    /**
     * v2.97.0：随手记拖拽后落库手动顺序（同一事务）。
     *
     * [ordered] 是**用户看到的顺序**，第 i 条写 `sortOrder = i`。只改顺序这一列，
     * 名字 / 金额 / 分类一律不动 —— 拖拽期间别的字段可能已经被改过，不能拿快照覆盖回去。
     */
    suspend fun reorderTemplates(ordered: List<BillTemplate>) = db.withTransaction {
        ordered.forEachIndexed { index, t ->
            db.templateDao().update(t.copy(sortOrder = index))
        }
    }

    /** 新建随手记时的顺序值：排在当前所有条目之后（空账本给 0） */
    suspend fun nextTemplateSortOrder(ledgerId: Long): Int =
        (db.templateDao().byLedger(ledgerId).maxOfOrNull { it.sortOrder } ?: -1) + 1

    // ---------- 批量账单操作（N28） ----------

    /** 批量进回收站（与单笔删除同一套语义，保留期由回收站统一处理） */
    suspend fun trashTxnsByIds(ids: List<Long>, at: Long = System.currentTimeMillis()) =
        db.txnDao().setDeletedAtByIds(ids, at)

    /** N33：把某个账本下的全部账单一次性放进回收站（软删除，30 天内可还原） */
    suspend fun trashAllTxns(ledgerId: Long, at: Long = System.currentTimeMillis()) =
        db.txnDao().setDeletedAtByLedger(ledgerId, at)

    /** 批量移动账本 */
    suspend fun moveTxnsToLedger(ids: List<Long>, ledgerId: Long) =
        db.txnDao().setLedgerByIds(ids, ledgerId)

    /** 批量修改分类 */
    suspend fun setTxnsCategory(ids: List<Long>, categoryId: Long) =
        db.txnDao().setCategoryByIds(ids, categoryId)

    /** 批量修改账户 */
    suspend fun setTxnsAccount(ids: List<Long>, accountId: Long) =
        db.txnDao().setAccountByIds(ids, accountId)

    /** 批量设置统计口径 */
    suspend fun setTxnsExcludeFromStats(ids: List<Long>, on: Boolean) =
        db.txnDao().setExcludeFromStatsByIds(ids, on)

    suspend fun setTxnsExcludeFromBudget(ids: List<Long>, on: Boolean) =
        db.txnDao().setExcludeFromBudgetByIds(ids, on)

    /** 批量设置报销 / 退款额（同一批退款额相同的一次写回；金额上限由调用方逐笔 coerce） */
    suspend fun setTxnsRefund(ids: List<Long>, cents: Long) =
        db.txnDao().setRefundByIds(ids, cents)

    // ---------- 周期规则 ----------

    suspend fun addRule(rule: RecurringRule): Long = db.ruleDao().insert(rule)

    suspend fun updateRule(rule: RecurringRule) = db.ruleDao().update(rule)

    suspend fun deleteRule(rule: RecurringRule) {
        db.txnDao().deleteByRule(rule.id)
        db.ruleDao().delete(rule)
    }

    suspend fun ruleById(id: Long) = db.ruleDao().byId(id)

    // ---------- 统计 ----------

    /** 账户余额 = 初始余额 + 流水净影响 */
    fun balancesOf(accounts: List<Account>, txns: List<Txn>): List<AccountBalance> {
        val delta = accountDeltas(txns)
        return accounts.map { AccountBalance(it, it.initialBalanceCents + (delta[it.id] ?: 0L)) }
    }

    /**
     * 单个账户的余额。
     *
     * v2.76.1：**投资理财账户也走这一条**。v2.76.0 曾经让持仓市值覆盖余额，
     * 结果是「从银行卡转进来的钱在余额里消失了」—— 转账账单生成了、钱却不在账上，
     * 用户以为丢钱。现在余额只认「初始余额 + 流水」，持仓只是这笔钱分给了哪些产品，
     * 未分配额度见 [InvestLogic.unallocatedCents]。
     */
    /** 单个账户的余额（[Account.initialBalanceCents] + 流水净影响） */
    fun balanceOf(account: Account, txns: List<Txn>): Long =
        account.initialBalanceCents + (accountDeltas(txns)[account.id] ?: 0L)
    /** 某笔流水对某个账户的影响（正负） */
    private fun deltaFor(accountId: Long, t: Txn): Long = when (t.type) {
        TxnType.EXPENSE -> if (t.accountId == accountId) -effectiveCents(t) else 0L
        TxnType.INCOME -> if (t.accountId == accountId) effectiveCents(t) else 0L
        TxnType.TRANSFER ->
            (if (t.accountId == accountId) -t.amountCents else 0L) +
                (if (t.transferToAccountId == accountId) transferInCents(t) else 0L)
        TxnType.LEND_BORROW -> {
            val (from, to) = lendEndpoints(t)
            (if (from == accountId) -t.amountCents else 0L) + (if (to == accountId) t.amountCents else 0L)
        }
    }

    /** 这个账户相关的所有流水（含作为转入方的互转） */
    fun txnsOfAccount(accountId: Long, txns: List<Txn>): List<Txn> =
        txns.filter { it.accountId == accountId || it.transferToAccountId == accountId }
            .sortedByDescending { it.dateMillis }

    /**
     * 账户的逐月流水：先按月汇总（收入 / 支出 / 净变化 / 月末余额），再带上该月每一笔明细。
     * 返回结果是按月份倒序（最新的在前）。
     */
    fun accountMonths(account: Account, txns: List<Txn>, monthKeyOf: (Long) -> String): List<AccountMonth> {
        val mine = txnsOfAccount(account.id, txns)
        if (mine.isEmpty()) return emptyList()

        val groups = mine.groupBy { monthKeyOf(it.dateMillis) }.toSortedMap()
        var running = account.initialBalanceCents
        val result = mutableListOf<AccountMonth>()

        // 先算出第一个月之前的余额（该账户在更早月份的影响）
        val before = txns.filter { monthKeyOf(it.dateMillis) < groups.firstKey() }
            .sumOf { deltaFor(account.id, it) }
        running += before

        groups.forEach { (key, list) ->
            val income = list.filter { it.type == TxnType.INCOME && it.accountId == account.id }
                .sumOf { effectiveCents(it) }
            val expense = list.filter { it.type == TxnType.EXPENSE && it.accountId == account.id }
                .sumOf { effectiveCents(it) }
            val net = list.sumOf { deltaFor(account.id, it) }
            running += net
            result += AccountMonth(
                monthKey = key,
                incomeCents = income,
                expenseCents = expense,
                netCents = net,
                endBalanceCents = running,
                txns = list.sortedByDescending { it.dateMillis }
            )
        }
        return result.reversed()
    }

    companion object {
        /** v2.15.25：「无」二级占位分类的名字（用户可删可改名，重建时仍用这个名字） */
        const val PLACEHOLDER_CHILD = "无"

        /** v2.69.0：报销收入用的分类名（懒创建，见 [ensureReimburseCategory]） */
        const val REIMBURSE_CATEGORY = "报销款"

        /** v2.76.2：投资理财的收益 / 亏损分类名（懒创建，见 [ensureInvestIncomeCategory]） */
        const val INVEST_INCOME_CATEGORY = "投资收益"
        const val INVEST_LOSS_CATEGORY = "投资亏损"

        /** v2.77.0：加仓 / 定投的扣款分类名（支出，但账单标 excludeFromStats） */
        const val INVEST_BUY_CATEGORY = "投资买入"

        /** v2.77.0：定投一次最多补几期（停机很久时不至于循环上千次） */
        const val AUTO_INVEST_MAX_CATCH_UP = 24

        /**
         * 可报额度（v2.69.0）：`实计金额 − 累计已报`，不小于 0。
         * 只有支出能报销；收入 / 互转 / 借贷恒为 0。
         *
         * 与 [effectiveCents] 的关系：用户在记一笔里填过「报销 / 退款」的那部分已被扣掉，
         * 所以自动不会再出现在可报额度里，不会重复报销。
         */
        fun reimburseableCents(t: Txn): Long =
            if (t.type == TxnType.EXPENSE) {
                (effectiveCents(t) - t.reimbursedCents).coerceAtLeast(0L)
            } else 0L

        /**
         * 一笔借贷的两端：返回 (转出账户 id, 转入账户 id)。
         * 借出 = 资金账户 → 借贷账户（借贷账户记应收）；借入 = 借贷账户 → 资金账户（借贷账户记负债）。
         */
        fun lendEndpoints(t: Txn): Pair<Long, Long> =
            if (t.direction == Direction.LEND) t.accountId to t.transferToAccountId
            else t.transferToAccountId to t.accountId

        /**
         * v2.43.0：互转「实际到账金额」。`toAmountCents = 0`（老账单 / 没填）时等于转出金额。
         *
         * 只有 [accountDeltas] 与 [deltaFor] 用它；**`effectiveCents` 不用**——
         * 互转本来就不进收支，把差额算成支出会让「总资产变化」与两个账户的净变化对不上。
         */
        fun transferInCents(t: Txn): Long =
            if (t.toAmountCents > 0L) t.toAmountCents else t.amountCents

        /** 每笔流水对各个账户余额的净影响 */
        fun accountDeltas(txns: List<Txn>): Map<Long, Long> {
            val delta = mutableMapOf<Long, Long>()
            txns.forEach { t ->
                when (t.type) {
                    TxnType.EXPENSE -> delta[t.accountId] =
                        (delta[t.accountId] ?: 0L) - effectiveCents(t)
                    TxnType.INCOME -> delta[t.accountId] =
                        (delta[t.accountId] ?: 0L) + effectiveCents(t)
                    TxnType.TRANSFER -> {
                        delta[t.accountId] = (delta[t.accountId] ?: 0L) - t.amountCents
                        delta[t.transferToAccountId] =
                            (delta[t.transferToAccountId] ?: 0L) + transferInCents(t)
                    }
                    TxnType.LEND_BORROW -> {
                        val (from, to) = lendEndpoints(t)
                        if (from != 0L) delta[from] = (delta[from] ?: 0L) - t.amountCents
                        if (to != 0L) delta[to] = (delta[to] ?: 0L) + t.amountCents
                    }
                }
            }
            return delta
        }

        /**
         * N31：余额调整的账单方向。
         * 差额 = 新余额 − 旧余额：正数说明余额变多 → 收入方向；负数说明余额变少 → 支出方向；
         * 差额为 0 表示没有变化，不需要生成账单，返回 null。
         */
        fun balanceAdjustType(diffCents: Long): TxnType? = when {
            diffCents > 0L -> TxnType.INCOME
            diffCents < 0L -> TxnType.EXPENSE
            else -> null
        }

        /** 这笔流水是否计入「收入 / 支出」统计（互转与借贷不计） */
        fun affectsIncomeExpense(t: Txn): Boolean =
            LedgerRules.affectsIncomeExpense(t.type == TxnType.EXPENSE, t.type == TxnType.INCOME)

        /** 会计口径：计入收入 / 支出统计的账单（互转与借贷本来就不计，「不计入收支」的也排除） */
        fun countsInStats(t: Txn): Boolean =
            LedgerRules.countsInStats(t.type == TxnType.EXPENSE, t.type == TxnType.INCOME, t.excludeFromStats)

        /** 是否计入当月预算：只统计支出，且没有勾「不计入预算」 */
        fun countsInBudget(t: Txn): Boolean =
            LedgerRules.countsInBudget(t.type == TxnType.EXPENSE, t.excludeFromBudget)

        // ---------------- 自定义预算（N30） ----------------

        /**
         * 自定义预算的口径：支出口径沿用现有月度预算的 [countsInBudget]；
         * 收入口径与之对称（收入且没有勾「不计入预算」）。
         * 互转与借贷本来就不进入预算统计，天然被排除。
         */
        fun countsInBudget(t: Txn, direction: Int): Boolean =
            if (direction == BudgetDirection.INCOME) {
                t.type == TxnType.INCOME && !t.excludeFromBudget
            } else {
                countsInBudget(t)
            }

        /**
         * 账单日期是否落在预算的**当前这一期**（v2.41.0：区间改由 [BudgetPeriod] 现算，
         * 所以循环预算不需要「每天都写一遍库」也能一直往下走）。
         *
         * 不循环的预算行为与升级前完全一致：`[start, end]` 含首尾两天。
         */
        fun inBudgetRange(
            budget: Budget,
            dateMillis: Long,
            today: LocalDate = LocalDate.now()
        ): Boolean {
            val (s, e) = BudgetPeriod.rangeOf(budget, today)
            return dateMillis in s until e
        }

        /** 关键词是否命中（忽略大小写，匹配备注或对方）；关键词为空表示不限 */
        fun matchesBudgetKeyword(keyword: String, t: Txn): Boolean =
            keyword.isBlank() ||
                t.note.contains(keyword, ignoreCase = true) ||
                t.counterparty.contains(keyword, ignoreCase = true)

        /** 预算当前状态：0 未开始，1 进行中，2 已结束（循环预算恒为进行中，见 [BudgetPeriod]） */
        fun budgetPhase(budget: Budget, today: LocalDate): Int = BudgetPeriod.phaseOf(budget, today)

        /**
         * 分类 -> 上级分类（只收二级；一级不在表里）。
         *
         * 预算绑分类时要靠它把「一级分类」展开成「一级 + 它下面所有二级」——
         * v2.63 只按精确 id 匹配，而分类预算只能挂一级、实际账单多记在二级上，
         * 结果预算拿到的已用永远是 0。
         */
        fun categoryParents(categories: List<Category>): Map<Long, Long> =
            categories.filter { it.parentId != 0L }.associate { it.id to it.parentId }

        /**
         * 一笔账单是否算进这个预算：区间 + 绑定条件（分类 / 账户 / 关键词）+ 口径 + N20 账户范围。
         * 与月度预算的已用口径一致：不计入收支 / 不计入预算的账单不算，
         * 「不计入净资产」账户的流水也不算（[inStatsAccountScope]）。
         *
         * 分类绑定：绑**一级分类**时包含它下面的所有二级分类（用户说的「餐饮」就是整个餐饮）；
         * 绑二级分类时只匹配它自己。账户绑定仍是精确 id。
         */
        fun matchesBudget(
            budget: Budget,
            t: Txn,
            excludedAccountIds: Set<Long> = emptySet(),
            today: LocalDate = LocalDate.now(),
            categoryParents: Map<Long, Long> = emptyMap()
        ): Boolean =
            matchesBudgetFilters(budget, t, excludedAccountIds, categoryParents) &&
                inBudgetRange(budget, t.dateMillis, today)

        /**
         * 绑定条件（**不含**日期区间）。
         *
         * 拆出来是因为「结转要算上一期」也需要同一套条件、只是换区间
         * （见 `BudgetPeriod.carryOverCents`）。以前那里照抄了一份，两边改一处忘一处
         * 就会出现「本期已用是 A 口径、结转按 B 口径」的错账。
         */
        fun matchesBudgetFilters(
            budget: Budget,
            t: Txn,
            excludedAccountIds: Set<Long> = emptySet(),
            categoryParents: Map<Long, Long> = emptyMap()
        ): Boolean =
            countsInBudget(t, budget.direction) &&
                (
                    budget.categoryId == 0L ||
                        t.categoryId == budget.categoryId ||
                        categoryParents[t.categoryId] == budget.categoryId
                    ) &&
                (budget.accountId == 0L || t.accountId == budget.accountId) &&
                matchesBudgetKeyword(budget.keyword, t) &&
                inStatsAccountScope(t, excludedAccountIds)

        /** 预算区间内的已用金额（分）：匹配账单的实计金额之和（报销 / 退款后口径） */
        fun budgetUsedCents(
            budget: Budget,
            txns: List<Txn>,
            excludedAccountIds: Set<Long> = emptySet(),
            today: LocalDate = LocalDate.now(),
            categoryParents: Map<Long, Long> = emptyMap()
        ): Long = txns.filter { matchesBudget(budget, it, excludedAccountIds, today, categoryParents) }
            .sumOf { effectiveCents(it) }

        // ---------------- 不计入净资产的账户（N20） ----------------

        /**
         * 「不计入净资产」的账户 id 集合（N20）。
         * 这些账户的余额、流水、账单列表照常展示与编辑，只是不参与任何统计口径。
         */
        fun statsExcludedAccountIds(accounts: List<Account>): Set<Long> =
            accounts.filter { !it.countInNetWorth }.mapTo(mutableSetOf()) { it.id }

        /**
         * 统计口径的账户范围（N20）：一笔流水的主账户或对方账户
         * （互转的转入账户、借贷的资金 / 借贷账户）命中被排除账户时，整笔不参与统计。
         * 只过滤统计聚合，余额与流水列表不受影响。
         */
        fun inStatsAccountScope(t: Txn, excludedIds: Set<Long>): Boolean {
            if (excludedIds.isEmpty()) return true
            if (t.accountId in excludedIds) return false
            return when (t.type) {
                TxnType.TRANSFER, TxnType.LEND_BORROW -> t.transferToAccountId !in excludedIds
                else -> true
            }
        }

        /**
         * 实计金额（N40 起包含手续费与优惠）：
         * `amountCents - refundCents - discountCents + feeCents`（不小于 0）。
         * 支出与收入的账户余额变动、收支统计、预算都按它算；互转与借贷不走这套口径
         * （手续费 / 优惠只针对收支账单）。
         */
        fun effectiveCents(t: Txn): Long = LedgerRules.effectiveCents(
            affectsIncomeExpense(t),
            t.amountCents, t.refundCents, t.discountCents, t.feeCents
        )

        /** 有报销 / 退款时，列表与详情用它做提示 */
        fun hasRefund(t: Txn): Boolean = LedgerRules.hasRefund(t.refundCents)

        /** 有手续费 / 优惠（N40）时，列表与详情用它做提示 */
        fun hasFeeOrDiscount(t: Txn): Boolean =
            LedgerRules.hasFeeOrDiscount(t.feeCents, t.discountCents)

        // ---------------- 标签（N38） ----------------

        /** 标签名规范化：去掉首尾空白，便于判重与存储 */
        fun normalizedTagName(raw: String): String = raw.trim()

        /**
         * 列表副标题里的标签文案（N38）：多个标签用空格分隔、每个前缀 `#`，
         * 最多显示 [max] 个，超出显示「等 N 个」；没有标签返回空串。
         */
        fun tagTrail(tags: List<String>, max: Int = 3): String {
            if (tags.isEmpty()) return ""
            val shown = tags.take(max).joinToString(" ") { "#" + it }
            return if (tags.size > max) "$shown 等 ${tags.size} 个" else shown
        }

        // ---------------- 借贷还款（N7） ----------------

        /** 这笔借贷是不是「收回 / 还出」的还款流水 */
        fun isSettlement(t: Txn): Boolean = t.type == TxnType.LEND_BORROW && t.settledTxnId > 0L

        /** 某笔借贷已经收回 / 已还的金额（分） */
        fun settledCentsOf(txns: List<Txn>, lendTxnId: Long): Long =
            txns.filter { isSettlement(it) && it.settledTxnId == lendTxnId }.sumOf { it.amountCents }

        /** 某笔借贷还没结清的金额（分），最低 0 */
        fun outstandingCents(txns: List<Txn>, t: Txn): Long =
            if (t.type != TxnType.LEND_BORROW || isSettlement(t)) 0L
            else (t.amountCents - settledCentsOf(txns, t.id)).coerceAtLeast(0L)

        /**
         * 一次性算出所有借贷的未结金额（借贷 id -> 未结分数）。
         * 列表里逐行算会退化成 O(n²)，所以列表页统一用这个。
         */
        fun outstandingMap(txns: List<Txn>): Map<Long, Long> {
            val settled = HashMap<Long, Long>()
            txns.forEach { t ->
                if (isSettlement(t)) {
                    settled[t.settledTxnId] = (settled[t.settledTxnId] ?: 0L) + t.amountCents
                }
            }
            val result = HashMap<Long, Long>()
            txns.forEach { t ->
                if (t.type == TxnType.LEND_BORROW && !isSettlement(t)) {
                    result[t.id] = (t.amountCents - (settled[t.id] ?: 0L)).coerceAtLeast(0L)
                }
            }
            return result
        }

        /** 某笔借贷的还款流水（按时间倒序） */
        fun settlementsOf(txns: List<Txn>, lendTxnId: Long): List<Txn> =
            txns.filter { isSettlement(it) && it.settledTxnId == lendTxnId }
                .sortedByDescending { it.dateMillis }

        /**
         * 借贷汇总：待收回 / 待归还（还款流水本身不重复计入）。
         * 借出的应收 = 借出金额 − 已收回；借入的应付 = 借入金额 − 已还出。
         */
        fun lendTotals(txns: List<Txn>): Pair<Long, Long> {
            var receivable = 0L
            var payable = 0L
            txns.forEach { t ->
                if (t.type != TxnType.LEND_BORROW) return@forEach
                if (isSettlement(t)) {
                    // 还款流水的 direction 与原借贷相反：LEND 表示「还出」，BORROW 表示「收回」
                    if (t.direction == Direction.LEND) payable -= t.amountCents
                    else receivable -= t.amountCents
                } else if (t.direction == Direction.LEND) {
                    receivable += t.amountCents
                } else {
                    payable += t.amountCents
                }
            }
            return receivable.coerceAtLeast(0L) to payable.coerceAtLeast(0L)
        }

        /** 金额符号：支出为负、收入为正、互转与借贷为 0（按实计金额） */
        fun signedAmount(t: Txn): Long = when (t.type) {
            TxnType.EXPENSE -> -effectiveCents(t)
            TxnType.INCOME -> effectiveCents(t)
            TxnType.TRANSFER -> 0L
            TxnType.LEND_BORROW -> if (t.direction == Direction.LEND) -t.amountCents else t.amountCents
        }
    }
}
