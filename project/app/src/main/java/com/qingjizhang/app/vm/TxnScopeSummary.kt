package com.qingjizhang.app.vm

import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryTree
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.matchesSpec

/** 明细页「细分小计」的一行 */
internal data class ScopeSubRow(
    /** 桶 id：一级分类 id / 二级分类 id / 0 = 未分类 */
    val id: Long,
    val name: String,
    val cents: Long,
    val count: Int,
    /** 一级分类下没细分的部分（含占位「无」），界面标「未细分」 */
    val unrefined: Boolean
)

/**
 * 一个下钻条件（[TxnListSpec]）下的汇总结果。
 *
 * [rows] 是**最终要展示的账单**，[incomeCents] / [expenseCents] / [count] 是卡片上的数字，
 * [subRows] 是一级分类下钻时的二级小计。三者同源 —— 不会再出现
 * 「卡片写 12 笔、列表只有 9 行」「小计加起来和大卡片差几百块」。
 */
internal data class ScopeSummary(
    val rows: List<Txn> = emptyList(),
    val incomeCents: Long = 0L,
    val expenseCents: Long = 0L,
    val count: Int = 0,
    val subRows: List<ScopeSubRow> = emptyList()
) {
    val balanceCents: Long get() = incomeCents - expenseCents
}

/**
 * 下钻面板与整页明细的**唯一汇总入口**（v2.86.0）。
 *
 * 以前这两处各算一遍：
 * - 面板：`txns.filter(matchesSpec)`，不过「不计入净资产」账户的口径，金额用 `effectiveCents`
 * - 整页：多过滤一层账户口径，二级小计又用 `amountCents`（原始金额，不扣退款 / 优惠）
 *
 * 于是「面板合计正确、点进整页大卡片不对」，二级小计还和卡片加不起来。
 * 现在两边都走这里：同一批账单、同一套金额口径（[StatsCaliber]），和排行那一行
 * （`StatsBundle.expenseCats` / `expenseSubCats`）也必然相等。
 *
 * ### 口径规则
 * 1. **统计维度下钻**（分类 / 标签 / 账户 / 商家）只保留「计入收支」且不在
 *    「不计入净资产」账户里的账单 —— 与排行完全同源；
 * 2. 「全部账单」「某天账单」不过这一层（它们是流水，不是统计），只是金额仍然
 *    只累加计入统计的部分，笔数按列表实际行数；
 * 3. 二级小计只在「点一级分类」时给（点二级本身只有一行，没意义），
 *    金额走 [StatsCaliber]，并且把「未细分」并成一行（见 [CategoryTree]）。
 */
internal fun buildScopeSummary(
    txns: List<Txn>,
    spec: TxnListSpec,
    catById: Map<Long, Category>,
    tagMap: Map<Long, List<String>>,
    excludedAccountIds: Set<Long> = emptySet(),
    caliber: StatsCaliber = StatsCaliber(),
    /** 0 全部 / 1 支出 / 2 收入 / 3 互转；默认跟 spec */
    filter: Int = spec.filter
): ScopeSummary {
    val matched = txns.filter { matchesSpec(it, spec, catById, tagMap) }

    // 统计维度下钻：与 StatsBundle 同一套筛选，否则和排行那一行对不上
    // v2.86.1：「未分类 / 未细分」下钻的 categoryId 是 0 / 一级 id、名字可能为空，
    // 只按「有没有 id / 名字」判断会漏掉它们（未分类那批账单里有不计收支的，笔数就比排行行多）
    val drill = spec.categoryId != 0L || spec.categoryName.isNotEmpty() ||
        spec.categoryScope != TxnCategoryScope.TREE ||
        spec.tagName.isNotEmpty() || spec.merchantName.isNotEmpty() || spec.accountId != 0L
    val pooled = if (drill) {
        matched.filter {
            Repository.countsInStats(it) && Repository.inStatsAccountScope(it, excludedAccountIds)
        }
    } else matched

    val rows = if (spec.lendOnly) pooled else pooled.filter {
        when (filter) {
            1 -> it.type == TxnType.EXPENSE
            2 -> it.type == TxnType.INCOME
            3 -> it.type == TxnType.TRANSFER
            else -> true
        }
    }

    // 金额只算计入统计的（「全部账单」页里那些「不计收支」的账单照常列出，但不进数字）
    var income = 0L
    var expense = 0L
    rows.forEach { t ->
        if (!Repository.countsInStats(t)) return@forEach
        if (!Repository.inStatsAccountScope(t, excludedAccountIds)) return@forEach
        when (t.type) {
            TxnType.INCOME -> income += caliber.cents(t)
            TxnType.EXPENSE -> {
                expense += caliber.cents(t)
                // 「退款计入收入」：退款不进支出，改加到收入（与 StatsBundle 同一处理）
                if (caliber.refundAsIncome) income += t.refundCents
            }
            else -> Unit
        }
    }

    // 二级小计只在「点一级分类看整棵树」时给；「未细分」那一行本身就是一个桶，再列小计没有意义
    val showSub = CategoryTree.isTopLevel(catById, spec.categoryId) &&
        spec.categoryScope == TxnCategoryScope.TREE && filter != 2
    val subRows = if (!showSub) emptyList() else {
        rows.filter { it.type == TxnType.EXPENSE }
            .groupBy { CategoryTree.subId(catById, it.categoryId) }
            .map { (id, ts) ->
                ScopeSubRow(
                    id = id,
                    name = CategoryTree.name(catById, id),
                    cents = ts.sumOf { caliber.cents(it) },
                    count = ts.size,
                    unrefined = CategoryTree.isUnrefined(catById, id)
                )
            }
            .sortedByDescending { it.cents }
    }

    return ScopeSummary(
        rows = rows,
        incomeCents = income,
        expenseCents = expense,
        count = rows.size,
        subRows = subRows
    )
}
