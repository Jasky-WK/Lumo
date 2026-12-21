package com.qingjizhang.core

/**
 * 账务口径的唯一真源（纯 JVM，无 Android / Room / Compose 依赖）。
 *
 * 历史上「实计金额」在 Repository、LedgerQuery、HouseInsight 各写了一份。
 * 三者的收支分支相同，但 HouseInsight 漏了互转 / 借贷按原额的分支——
 * 一旦有人把它用在非支出账单上，就会出现「同一笔账在不同页面显示不同数」。
 * 这里把它收成一处，app 侧三个入口只做「Txn -> 字段」的适配。
 */
object LedgerRules {

    /**
     * 实计金额（分）：
     * - 支出 / 收入：`amountCents - refundCents - discountCents + feeCents`，下限 0
     * - 互转 / 借贷：按原额，不走退款 / 优惠 / 手续费口径
     *
     * 支出与收入的账户余额变动、收支统计、预算都按它算；
     * 手续费 / 优惠只针对收支账单。
     */
    fun effectiveCents(
        isIncomeExpense: Boolean,
        amountCents: Long,
        refundCents: Long,
        discountCents: Long,
        feeCents: Long
    ): Long = if (isIncomeExpense) {
        (amountCents - refundCents - discountCents + feeCents).coerceAtLeast(0L)
    } else {
        amountCents
    }

    /** 是否计入收入 / 支出统计（互转与借贷不计） */
    fun affectsIncomeExpense(isExpense: Boolean, isIncome: Boolean): Boolean =
        isExpense || isIncome

    /** 会计口径：计入收支统计的账单（互转 / 借贷不计，「不计入收支」的也排除） */
    fun countsInStats(isExpense: Boolean, isIncome: Boolean, excludeFromStats: Boolean): Boolean =
        affectsIncomeExpense(isExpense, isIncome) && !excludeFromStats

    /** 是否计入预算：只统计支出，且没有勾「不计入预算」 */
    fun countsInBudget(isExpense: Boolean, excludeFromBudget: Boolean): Boolean =
        isExpense && !excludeFromBudget

    /** 有报销 / 退款时，列表与详情用它做提示 */
    fun hasRefund(refundCents: Long): Boolean = refundCents > 0L

    /** 有手续费 / 优惠时，列表与详情用它做提示 */
    fun hasFeeOrDiscount(feeCents: Long, discountCents: Long): Boolean =
        feeCents > 0L || discountCents > 0L
}
