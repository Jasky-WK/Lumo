package com.qingjizhang.app.data

/**
 * 周期账单的「最近一次变价」（v3.0.1-beta1 · 08 台账 §5）。
 *
 * ## 为什么不建 `subscription_price_history` 表
 * 厘米用一张独立表记历史（05 §7.4）。我们不需要 ——
 * `Txn.ruleId` 早就把「这笔账是哪条周期规则生成的」记下来了，
 * 所以**历史本来就在流水里**：把某条规则生成的流水按时间排一遍，
 * 相邻两笔金额不一样的地方就是一次变价。
 *
 * 好处有三个：
 * 1. 不新增表 → 不用迁移（DB 仍 v36）→ 不用改 `BackupManager`；
 * 2. 记的是**实际扣了多少**，而不是"规则里改成多少" —— 用户改完规则但没到账时，
 *    这里不会提前说「涨价了」；
 * 3. 删了那笔流水，变价记录跟着消失，不会留下一条指向空气的历史。
 *
 * 代价：规则如果一次都没生成过流水，就查不到历史（此时也没有"变价"可言）。
 */
data class RecurringPriceChange(
    val ruleId: Long,
    /** 变价前的金额（分，实计口径） */
    val oldCents: Long,
    /** 变价后的金额（分，实计口径） */
    val newCents: Long,
    /** 新价格第一次生效的那笔账的时间 */
    val atMillis: Long
) {
    /** 差价，正数 = 变贵了 */
    val deltaCents: Long get() = newCents - oldCents

    val isUp: Boolean get() = deltaCents > 0
}

object RecurringPrice {

    /**
     * 从流水里推最近一次变价；没有变过价、或只有一笔，返回 null。
     *
     * @param txns 该账本的全部流水。**不要求已排序**，这里自己按时间倒序排；
     *             `vm.txns` 的 SQL 本来就是倒序，排一遍是稳定且廉价的。
     */
    fun latest(ruleId: Long, txns: List<Txn>): RecurringPriceChange? {
        if (ruleId <= 0L) return null
        val mine = txns
            .filter { it.ruleId == ruleId && it.deletedAt == 0L }
            .sortedByDescending { it.dateMillis }
        if (mine.size < 2) return null

        val newest = Repository.effectiveCents(mine.first())
        // 从新到旧找第一笔「金额和最新那笔不同」的
        val idx = mine.indexOfFirst { Repository.effectiveCents(it) != newest }
        if (idx <= 0) return null

        val prev = Repository.effectiveCents(mine[idx])
        // 新价格从 idx-1 那笔开始生效
        return RecurringPriceChange(
            ruleId = ruleId,
            oldCents = prev,
            newCents = newest,
            atMillis = mine[idx - 1].dateMillis
        )
    }

    /** 一次算完整本账本，按 ruleId 索引；没有变价的规则不在表里 */
    fun latestByRule(txns: List<Txn>): Map<Long, RecurringPriceChange> {
        val byRule = txns
            .filter { it.ruleId > 0L && it.deletedAt == 0L }
            .groupBy { it.ruleId }
        val out = HashMap<Long, RecurringPriceChange>()
        byRule.forEach { (ruleId, list) ->
            latest(ruleId, list)?.let { out[ruleId] = it }
        }
        return out
    }
}
