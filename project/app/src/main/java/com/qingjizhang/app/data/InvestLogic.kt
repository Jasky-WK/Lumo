package com.qingjizhang.app.data

/**
 * 投资理财账户的「资金分配」口径（v2.76.1）。
 *
 * 一句话：**余额是账户里实际有多少钱**（初始余额 + 流水，从别的账户转进来就加），
 * **持仓是这些钱分配给了哪些产品**，差额就是还没分配的钱。
 *
 * ⚠️ 两者不能互相覆盖：
 * - 让持仓覆盖余额 → 转账进来的钱在账上消失（v2.76.0 就是这么错的：账单生成了，
 *   钱却不在余额里，用户以为丢钱；老账户有余额的也被持仓抹平）；
 * - 让余额覆盖市值 → 手动改余额就把持仓抹了，浮盈浮亏也一起编进账里。
 *
 * 浮盈浮亏只作为「未分配为负（市值涨过余额）」的提示存在，不进余额、不进净资产 ——
 * 卖出落袋那一刻由用户自己记一笔收入，那时才真正作数。
 */
object InvestLogic {

    /** 已分配 = 该账户下所有持仓的市值合计 */
    fun allocatedCents(holdings: List<Holding>): Long = holdings.sumOf { it.valueCents }

    /**
     * 未分配 = 账户余额 − 已分配市值。
     *
     * 可能为负：持仓涨了（市值高于账户里实际的钱），负数就是浮盈。
     * 页面照样显示这个数（文案改成「市值高于余额」），但**不催着分配**。
     */
    fun unallocatedCents(balanceCents: Long, allocatedCents: Long): Long =
        balanceCents - allocatedCents

    /** 需要提醒去分配的额度：只提醒「还有钱闲着」，浮盈那种负差不用管 */
    fun reminderCents(balanceCents: Long, allocatedCents: Long): Long =
        unallocatedCents(balanceCents, allocatedCents).coerceAtLeast(0L)

    /** 按账户分组算「已分配」，账户页列表要按行显示未分配 */
    fun allocatedByAccount(holdings: List<Holding>): Map<Long, Long> =
        holdings.groupBy { it.accountId }.mapValues { (_, list) -> allocatedCents(list) }
}
