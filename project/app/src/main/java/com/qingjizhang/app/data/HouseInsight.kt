package com.qingjizhang.app.data

import com.qingjizhang.core.LedgerRules
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 家庭记账的「洞察」（v2.15.0）。
 *
 * 这三件事都不需要 AI，全是统计 + 规则，但能解决真问题：
 * - [recurringCandidates]：发现「每月 15 号房租 800」这种规律，提示用户设成周期记账
 * - [monthCompare]：本月与上月分类级对比，找出变化最大的两项
 * - [forecast]：按当前节奏预测月末支出，提前预警超支
 *
 * 设计原则和 SuggestionEngine 一致：**宁可不提示，也不要猜错**。
 * 所有判断都给出可解释的理由，样本不足直接返回空。
 */
object HouseInsight {

    // ---------------- 周期识别 ----------------

    data class RecurringCandidate(
        val categoryId: Long,
        val accountId: Long,
        /** 取中位数，避免某次涨价把建议金额带偏 */
        val amountCents: Long,
        val dayOfMonth: Int,
        /** 出现过几次（≥ [MIN_OCCURRENCES]） */
        val count: Int,
        /** 最近一次发生时间 */
        val lastMillis: Long,
        /** 代表性备注，用于 UI 展示 */
        val note: String
    )

    const val MIN_OCCURRENCES = 3
    /** 相邻两次间隔的容忍范围（天） */
    private const val MIN_GAP_DAYS = 25
    private const val MAX_GAP_DAYS = 35
    /** 日期的日数允许浮动（周末顺延、提前一两天） */
    private const val DAY_TOLERANCE = 4
    /** 金额浮动容忍（同一笔订阅涨价几块钱不影响识别） */
    private const val AMOUNT_TOLERANCE = 0.08

    /**
     * 找出「像固定支出」的重复账单。
     *
     * @param txns 当前账本的账单（调用方已按账本过滤）
     * @param existingSignatures 已有周期规则的指纹（`categoryId:accountId:amountBucket`），
     *        已经设过的不再建议
     */
    fun recurringCandidates(
        txns: List<Txn>,
        existingSignatures: Set<String> = emptySet(),
        limit: Int = 3
    ): List<RecurringCandidate> {
        val zone = ZoneId.systemDefault()
        val expenses = txns.filter {
            it.deletedAt == 0L && it.type == TxnType.EXPENSE &&
                it.categoryId > 0L && it.amountCents > 0L
        }
        if (expenses.size < MIN_OCCURRENCES) return emptyList()

        // 先按「分类 + 账户」粗分组，再组内按金额相近细分
        return expenses.groupBy { it.categoryId to it.accountId }
            .flatMap { (key, list) ->
                amountClusters(list).mapNotNull { cluster ->
                    val candidate = evaluateCluster(key.first, key.second, cluster, zone) ?: return@mapNotNull null
                    val signature = signatureOf(candidate)
                    if (signature in existingSignatures) null else candidate
                }
            }
            .sortedByDescending { it.count }
            .take(limit)
    }

    /** 按金额把一组账单聚成若干簇（相差 8% 以内算同一笔固定支出） */
    private fun amountClusters(list: List<Txn>): List<List<Txn>> {
        val sorted = list.sortedBy { it.amountCents }
        val clusters = mutableListOf<MutableList<Txn>>()
        for (t in sorted) {
            val last = clusters.lastOrNull()
            val base = last?.firstOrNull()?.amountCents ?: 0L
            if (last != null && base > 0 && Math.abs(t.amountCents - base) <= (base * AMOUNT_TOLERANCE).toLong()) {
                last.add(t)
            } else {
                clusters.add(mutableListOf(t))
            }
        }
        return clusters.filter { it.size >= MIN_OCCURRENCES }
    }

    /** 判断一个金额簇是否符合「每月一次」的规律 */
    private fun evaluateCluster(
        categoryId: Long,
        accountId: Long,
        cluster: List<Txn>,
        zone: ZoneId
    ): RecurringCandidate? {
        if (cluster.size < MIN_OCCURRENCES) return null
        val sorted = cluster.sortedBy { it.dateMillis }
        val dates = sorted.map { Instant.ofEpochMilli(it.dateMillis).atZone(zone).toLocalDate() }

        // 必须在不同月份（同一天记 3 笔不算周期）
        if (dates.map { it.year * 12 + it.monthValue }.distinct().size < MIN_OCCURRENCES) return null

        // 相邻间隔要在 25~35 天之间
        for (i in 1 until dates.size) {
            val gap = dates[i].toEpochDay() - dates[i - 1].toEpochDay()
            if (gap !in MIN_GAP_DAYS.toLong()..MAX_GAP_DAYS.toLong()) return null
        }

        // 日期日数要接近（允许 ±4 天）
        val days = dates.map { it.dayOfMonth }
        val medianDay = days.sorted()[days.size / 2]
        if (days.any { Math.abs(it - medianDay) > DAY_TOLERANCE }) return null

        val amounts = sorted.map { it.amountCents }.sorted()
        val medianAmount = amounts[amounts.size / 2]

        return RecurringCandidate(
            categoryId = categoryId,
            accountId = accountId,
            amountCents = medianAmount,
            dayOfMonth = medianDay,
            count = cluster.size,
            lastMillis = sorted.last().dateMillis,
            note = sorted.last().note.ifBlank { "" }
        )
    }

    /** 用于和已有周期规则比对：分类 + 账户 + 金额桶 */
    fun signatureOf(c: RecurringCandidate): String =
        "${c.categoryId}:${c.accountId}:${c.amountCents / 100_00}"

    /** 已有周期规则的指纹（金额按 100 元一桶，允许小幅涨跌） */
    fun signatureOfRule(rule: RecurringRule): String =
        "${rule.categoryId}:${rule.accountId}:${rule.amountCents / 100_00}"

    // ---------------- 月度对比 ----------------

    data class CategoryChange(
        val categoryId: Long,
        val currentCents: Long,
        val previousCents: Long,
        val deltaCents: Long,
        /** 变化百分比；上月为 0 时返回 -1，表示「新增」 */
        val percent: Int
    ) {
        val isNew: Boolean get() = percent < 0
        val up: Boolean get() = deltaCents > 0
    }

    /**
     * 本月 vs 上月，按分类找变化最大的几项（只看支出）。
     *
     * 过滤掉噪声：变化金额太小或变化比例太小的都不提示，否则天天弹「多了 3 块钱」。
     */
    fun monthCompare(
        current: List<Txn>,
        previous: List<Txn>,
        limit: Int = 2
    ): List<CategoryChange> {
        val cur = sumByCategory(current)
        val prev = sumByCategory(previous)
        if (cur.isEmpty() && prev.isEmpty()) return emptyList()

        val changes = (cur.keys + prev.keys).mapNotNull { id ->
            val c = cur[id] ?: 0L
            val p = prev[id] ?: 0L
            if (c == p) return@mapNotNull null
            val delta = c - p
            // 噪声过滤：变化不足 20 元、或变化不足上月的 15%，都不值得提
            if (Math.abs(delta) < 20_00L) return@mapNotNull null
            if (p > 0 && Math.abs(delta).toDouble() / p < 0.15) return@mapNotNull null
            val percent = if (p <= 0) -1 else Math.round(delta * 100.0 / p).toInt()
            CategoryChange(id, c, p, delta, percent)
        }
        return changes.sortedByDescending { Math.abs(it.deltaCents) }.take(limit)
    }

    private fun sumByCategory(txns: List<Txn>): Map<Long, Long> =
        txns.asSequence()
            .filter { it.deletedAt == 0L && it.type == TxnType.EXPENSE && it.categoryId > 0L }
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { effectiveCents(it) } }

    /** 与统计口径一致，统一委托到 `:core` 的 LedgerRules（含互转 / 借贷按原额分支） */
    private fun effectiveCents(t: Txn): Long = LedgerRules.effectiveCents(
        t.type == TxnType.EXPENSE || t.type == TxnType.INCOME,
        t.amountCents, t.refundCents, t.discountCents, t.feeCents
    )

    // ---------------- 预算预测 ----------------

    data class Forecast(
        /** 按当前节奏推算的月末总支出 */
        val projectedCents: Long,
        /** 预计超支金额（> 0 才值得提示） */
        val overspendCents: Long,
        val daysLeft: Int
    )

    /**
     * 按「已花 / 已过天数」线性外推月末支出，只在预计明显超支时返回。
     *
     * 前两天样本太少不预测；预计超支不足 50 元也不提示（避免月初一惊一乍）。
     */
    fun forecast(
        spentCents: Long,
        budgetCents: Long,
        dayOfMonth: Int,
        daysInMonth: Int
    ): Forecast? {
        if (budgetCents <= 0L) return null
        if (dayOfMonth < 5 || dayOfMonth > daysInMonth) return null
        if (spentCents <= 0L) return null
        val projected = spentCents * daysInMonth / dayOfMonth
        val overspend = projected - budgetCents
        if (overspend < 50_00L) return null
        return Forecast(projected, overspend, daysInMonth - dayOfMonth)
    }

    /** 便捷：今天是一月中的第几天 / 这个月共几天 */
    fun today(now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Pair<Int, Int> {
        val d: LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return d.dayOfMonth to d.lengthOfMonth()
    }
}
