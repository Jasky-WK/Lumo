package com.qingjizhang.app.data

import com.qingjizhang.app.util.DateFmt
import java.time.LocalDate
import kotlin.math.abs

/**
 * 余额推演（v2.99.0 · 09 台账「余额推演图（阈值虚线 + 预测曲线）」，08·1.5）。
 *
 * 存根那张卡的原文是：横轴到月末，**虚线是余额阈值**，橙线是预测曲线，
 * 拐点处标「12月10日扣 Claude 时不够」。这里照这个语法做，口径换成本地账本能做到的：
 *
 * - **起点** = 当前净资产（只算「计入净资产」的账户，和顶栏那个数同源）。
 * - **横轴** = 今天 → 本月最后一天。
 * - **预测曲线** = 已登记的周期账单（[RecurringRule]）逐笔落下 + 剩余天数按
 *   **近 90 天手动记账的日均净变化** 匀速漂移。
 * - **阈值虚线** = 0（余额跌破 0 就是「不够」）。可通过参数改，默认 0。
 * - **拐点** = 第一次跌破阈值的那天，带上当天最大的一笔周期账单名。
 *
 * ## 为什么不把周期账单也算进日均
 * 周期账单是**确定的**（有金额、有日子），日均是**不确定的**。混在一起算两遍就重复了：
 * 所以日均只统计 `ruleId == 0` 的手动流水，周期的那部分走 [RecurringEngine.upcomingDates]。
 *
 * ## 明确不做的
 * - 不推演「还没登记的周期性支出」（房租没建规则就不算）—— 那是猜，不是推演。
 * - 不做 Monte Carlo / 置信区间。日均一个数够了，画一条线比画一片雾更容易读。
 * - 借贷按 0 处理：钱从账户挪到借贷账户，两边都在账本里，净资产不变。
 */
data class ForecastPoint(val date: LocalDate, val cents: Long)

/** 推演里某一笔「已登记的周期账单」对净资产的影响 */
data class ForecastEvent(val date: LocalDate, val name: String, val deltaCents: Long)

/** 余额第一次跌破阈值的那天 */
data class ForecastBreach(
    val date: LocalDate,
    /** 当天最大的一笔周期账单名；当天没有周期账单就是 null */
    val eventName: String?,
    val cents: Long
)

data class BalanceForecast(
    val start: LocalDate,
    val end: LocalDate,
    val startCents: Long,
    val thresholdCents: Long,
    /** 日均净变化（收入 − 支出），正常是个负数 */
    val dailyNetCents: Long,
    val points: List<ForecastPoint>,
    val events: List<ForecastEvent>,
    val breach: ForecastBreach?
) {
    val endCents: Long get() = points.lastOrNull()?.cents ?: startCents
    val minCents: Long get() = points.minOfOrNull { it.cents } ?: startCents
    val maxCents: Long get() = points.maxOfOrNull { it.cents } ?: startCents
}

object BalanceForecaster {

    /** 日均的取数窗口（天）。90 天 ≈ 一个季度，能盖住工资日与账单日的节奏，又不会被去年某次大额支出带偏 */
    const val HISTORY_DAYS = 90

    fun build(
        today: LocalDate,
        /** 当前净资产（分） */
        startCents: Long,
        accounts: List<Account>,
        /** 近 [HISTORY_DAYS] 天内的流水就够；多给不碍事 */
        txns: List<Txn>,
        rules: List<RecurringRule>,
        /** 「现在」的毫秒值 —— 决定哪些周期账单已经落过账 */
        nowMillis: Long,
        thresholdCents: Long = 0L
    ): BalanceForecast {
        val counted = accounts.filter { it.countInNetWorth }.mapTo(mutableSetOf()) { it.id }
        val excluded = Repository.statsExcludedAccountIds(accounts)
        val end = today.withDayOfMonth(today.lengthOfMonth())

        // ---- 1) 日均净变化：只看手动记账（周期账单下面单独算）----
        val winStart = today.minusDays((HISTORY_DAYS - 1).toLong())
        var income = 0L
        var expense = 0L
        for (t in txns) {
            if (t.ruleId != 0L) continue
            if (t.excludeFromStats) continue
            if (!Repository.inStatsAccountScope(t, excluded)) continue
            val d = DateFmt.dateOf(t.dateMillis)
            if (d.isBefore(winStart) || d.isAfter(today)) continue
            when (t.type) {
                TxnType.EXPENSE -> expense += Repository.effectiveCents(t)
                TxnType.INCOME -> income += Repository.effectiveCents(t)
                else -> Unit
            }
        }
        // 向下取整：宁可把日子估得紧一点，也不要给用户一个偏乐观的月末
        val dailyNet = Math.floorDiv(income - expense, HISTORY_DAYS.toLong())

        // ---- 2) 已登记的周期账单 ----
        val fromMs = DateFmt.toMillis(today)
        val untilMs = DateFmt.toMillis(end.plusDays(1)) - 1L
        val events = mutableListOf<ForecastEvent>()
        for (r in rules) {
            val delta = ruleDelta(r, counted)
            if (delta == 0L) continue
            for (ms in RecurringEngine.upcomingDates(r, fromMs, untilMs)) {
                events += ForecastEvent(DateFmt.dateOf(ms), r.name, delta)
            }
        }
        val byDay = events.groupBy { it.date }

        // ---- 3) 逐日走出曲线 ----
        val points = mutableListOf<ForecastPoint>()
        var bal = startCents
        var breach: ForecastBreach? = null
        var d = today
        while (!d.isAfter(end)) {
            // 今天的流水已经计入余额了，日均从明天开始扣
            if (d != today) bal += dailyNet
            val todays = byDay[d].orEmpty()
            for (e in todays) bal += e.deltaCents
            points += ForecastPoint(d, bal)
            if (breach == null && bal < thresholdCents) {
                breach = ForecastBreach(d, todays.maxByOrNull { abs(it.deltaCents) }?.name, bal)
            }
            d = d.plusDays(1)
        }

        return BalanceForecast(
            start = today,
            end = end,
            startCents = startCents,
            thresholdCents = thresholdCents,
            dailyNetCents = dailyNet,
            points = points,
            events = events,
            breach = breach
        )
    }

    /**
     * 一条周期规则对**净资产**的影响。
     *
     * - 支出 / 收入：主账户计入净资产才算。
     * - 互转：两边都计入（或都不计入）时净值为 0；只有一边计入才会改变净资产。
     *   规则上没有「实际到账金额」字段，转入方按 [RecurringRule.amountCents] 算（老账单的语义）。
     * - 借贷：钱从账户挪到借贷账户，两边都在账本里，净资产不变。
     */
    private fun ruleDelta(r: RecurringRule, counted: Set<Long>): Long = when (r.type) {
        TxnType.EXPENSE -> if (r.accountId in counted) -r.amountCents else 0L
        TxnType.INCOME -> if (r.accountId in counted) r.amountCents else 0L
        TxnType.TRANSFER -> {
            val from = r.accountId in counted
            val to = r.transferToAccountId in counted
            when {
                from && !to -> -r.amountCents
                !from && to -> r.amountCents
                else -> 0L
            }
        }
        TxnType.LEND_BORROW -> 0L
    }
}
