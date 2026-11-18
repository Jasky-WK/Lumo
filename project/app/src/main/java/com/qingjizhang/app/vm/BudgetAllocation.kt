package com.qingjizhang.app.vm

import com.qingjizhang.app.data.Budget
import com.qingjizhang.app.data.BudgetPeriod

/**
 * 月度预算的分配情况（v2.63.0）。
 *
 * ## 为什么要有这个东西
 * v2.62 把「总预算 / 分类预算 / 时段预算」摆在一页上，但读起来像三个互不相干的预算。
 * 实际上分类预算不是第二套预算，而是**从月度总额里划出去的份额**：
 *
 * ```
 * 总额 3,000 = 餐饮 1,000 + 交通 500 + 购物 800 + 未分配 700
 * ```
 *
 * 只有把「未分配」显式算出来，用户才知道这 3,000 里还剩多少是可以再安排的；
 * 否则他只是看到几个百分比条，没有任何一个数字回答「我还能再加一个类目吗」。
 *
 * ## 三条口径
 * 1. **已分配**只累加「启用」的分类预算。暂停的那条本期不占额度 —— 与它的进度条
 *    在界面上显示「已暂停、进度清零」保持一致。
 * 2. **已分配用 `totalCents`（含上期结转）** 而不是 `amountCents`：结转进来的钱
 *    确实能花，算进已分配才不会出现「四个分类的可用额加起来比总额还多」。
 * 3. **超额不拦**。Σ分类 > 总额是用户自己的选择，可能是先拆类目再回头调总额；
 *    拦下来只会让他卡在半路。所以这里只负责把差额算出来，界面上标红提示。
 *
 * 时段预算（自定义起止 / 每周 / 每年 / 不限分类）**不参与**这套分配 —— 它回答的是
 * 「这件专门的事花多少」，与「这个月整体花多少」不是同一个池子。
 */
data class BudgetAllocation(
    /** 本月总预算（`ledger.monthlyBudgetCents`），0 = 没设 */
    val total: Long,
    /** Σ 启用的分类预算可用额度 */
    val allocated: Long
) {
    val hasTotal: Boolean get() = total > 0L

    /** 还没分配给任何分类的额度；没设总额时恒为 0（没有池子可分） */
    val unallocated: Long get() = (total - allocated).coerceAtLeast(0L)

    /**
     * 分配超额（> 0 表示 Σ分类 > 总额）。
     *
     * 没设总额时恒为 0：没有池子就谈不上「拆多了」，那不是超额，是几个独立上限
     * （对应 `CategoryBudgetDialog` 里那句「这条先作为独立上限」）。
     */
    val overallocated: Long get() = if (hasTotal) (allocated - total).coerceAtLeast(0L) else 0L

    val over: Boolean get() = hasTotal && allocated > total

    /** 分配条比例（超额封顶 100%） */
    val ratio: Float
        get() = if (total <= 0L) 0f else (allocated.toFloat() / total).coerceIn(0f, 1f)

    /** 还能再给一个分类分多少 —— 对话框里的上限提示 */
    val available: Long get() = if (hasTotal) unallocated else 0L
}

/** 纯计算，不碰数据库：界面上任何一处算分配都走这里，别再各写一遍。 */
fun budgetAllocation(monthlyBudget: Long, categoryBudgets: List<BudgetProgress>): BudgetAllocation =
    BudgetAllocation(
        total = monthlyBudget,
        allocated = categoryBudgets.sumOf { if (it.budget.enabled) it.totalCents else 0L }
    )

/**
 * 是不是「分类预算」。
 *
 * 分类预算和时段预算在库里是同一张表，靠 `categoryId + 每月` 这一个条件分流
 * （理由见 `ui/BudgetCenterScreen.kt` 文件头）。这个判定在预算中心和首页预算卡
 * 都要用，写在一处才不会哪天一边改了另一边没跟上。
 */
fun Budget.isCategoryBudget(): Boolean =
    categoryId != 0L && recurKind == BudgetPeriod.MONTHLY
