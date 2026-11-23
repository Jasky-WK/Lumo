package com.qingjizhang.app.data

/**
 * 投资理财账户的口径（v2.78.0 定稿）。
 *
 * 用户心智模型：**投资理财账户是一整个账户页，每只持仓是它下面的一个子账户。**
 *
 * 所以账户页的大字必须是**总资产**，不是余额：
 *
 * ```
 * 总资产 = 现金 + 持仓市值
 *          现金   = 账户余额（初始余额 + 流水），从别的账户转进来就加、花出去就减
 *          持仓市值 = Σ 该账户下所有子账户的 valueCents
 * ```
 *
 * ⚠️ 这两块**永不互相覆盖**：
 * - 让持仓覆盖余额 → 转账进来的钱在账上消失（v2.76.0 就是这么错的）；
 * - 让余额覆盖市值 → 手动改余额就把持仓抹了。
 * - 买入 / 定投是「现金 → 市值」，卖出是「市值 → 现金」，只是换了形态；
 *   只有净值涨跌和分红真正改变总资产。
 *
 * 现金为负是允许的（透支买入），页面照显示。
 */
object InvestLogic {

    /** 已分配 = 该账户下所有子账户（持仓）的市值合计 */
    fun allocatedCents(holdings: List<Holding>): Long = holdings.sumOf { it.valueCents }

    /** 现金 = 账户余额（初始 + 流水） */
    fun cashCents(balanceCents: Long): Long = balanceCents

    /** 总资产 = 现金 + 持仓市值 */
    fun totalCents(balanceCents: Long, allocatedCents: Long): Long = balanceCents + allocatedCents

    /**
     * 「还有多少闲钱没买成产品」——只用于提醒，不动钱。
     *
     * 现金为负（透支买入）时不提醒。
     */
    fun idleCashCents(balanceCents: Long): Long = balanceCents.coerceAtLeast(0L)

    /** 按账户分组算「已分配」，账户页列表要按行显示闲钱 / 持仓数 */
    fun allocatedByAccount(holdings: List<Holding>): Map<Long, Long> =
        holdings.groupBy { it.accountId }.mapValues { (_, list) -> allocatedCents(list) }
}
