package com.qingjizhang.app.data

import com.qingjizhang.app.util.DateFmt
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * 统计区间（v2.31.0 · 三合一 Step 1）。
 *
 * 在此之前，「这段时间算哪几天」有五份各写一遍的实现：
 * `AppViewModel.statsWindow`、`buildStats`、`buildReport`、`calDays`、`TxnListSpecs.rangeOf`。
 * 五份里只要有一份算错（比如自定义区间取上一期做环比、分类逐月趋势要回看 12 个月），
 * 就会出现「总览说支出 3000，报表说 3120，明细又是另一个数」。
 *
 * 这个类把「区间」这一件事收成一处：起点 / 终点 / 文案 / 前后翻页 / 图表要的回看窗口。
 * 它不碰数据库、不碰 Compose，纯日期运算，所以单测不需要 Android 环境。
 *
 * `kind` 沿用历史编号（0 日 / 1 月 / 2 年 / 3 自定义），4 = 按周（v2.31.0 新增，
 * 区间条上的「按周」在 Step 2 重排界面时接上，现在先让模型能表达，避免届时光改一次语义）。
 */
data class StatsPeriod(
    val kind: Int,
    val anchor: LocalDate,
    /** 自定义区间的起止（含首尾两天）；非自定义时忽略 */
    val rangeStart: LocalDate = anchor,
    val rangeEnd: LocalDate = anchor
) {

    // ---------------- 区间本体（一律含头不含尾，按本地日期） ----------------

    /** 区间第一天 */
    val start: LocalDate
        get() = when (kind) {
            // v2.32.0：**按日 = 最近 7 天**（决策 D3）。
            // v2.31 抽区间时误写成 1 天：趋势图按 anchor 往前数 7 天有 7 个点，
            // 而 inRange 只圈住当天，于是「支出 ¥120」下面挂着一张七天都有数的折线图，
            // 两个数字互相矛盾。区间条的「按日」从这一次起就是 7 天窗口。
            DAY -> anchor.minusDays(DAYS_PER_DAY_VIEW.toLong())
            WEEK -> mondayOf(anchor)
            MONTH -> anchor.withDayOfMonth(1)
            YEAR -> anchor.withDayOfYear(1)
            else -> if (rangeStart.isAfter(rangeEnd)) rangeEnd else rangeStart
        }

    /** 区间结束后第一天（不含） */
    val endExclusive: LocalDate
        get() = when (kind) {
            DAY -> anchor.plusDays(1)
            WEEK -> mondayOf(anchor).plusWeeks(1)
            MONTH -> anchor.withDayOfMonth(1).plusMonths(1)
            YEAR -> anchor.withDayOfYear(1).plusYears(1)
            else -> (if (rangeStart.isAfter(rangeEnd)) rangeStart else rangeEnd).plusDays(1)
        }

    /** 区间最后一天（含） */
    val lastDay: LocalDate get() = endExclusive.minusDays(1)

    /** 区间天数（按日 / 按周 / 按月 / 按年恒 ≥ 1） */
    val dayCount: Int get() = ChronoUnit.DAYS.between(start, endExclusive).toInt().coerceAtLeast(1)

    val startMs: Long get() = DateFmt.toMillis(start)
    val endMs: Long get() = DateFmt.toMillis(endExclusive)

    /** 给 SQL 用的 [startMs, endMs) */
    val millisRange: Pair<Long, Long> get() = startMs to endMs

    /** 区间条文案。按月 / 按年与旧的 `DateFmt.periodLabel(kind, anchor)` 一字不差 */
    val label: String
        get() = when (kind) {
            CUSTOM -> DateFmt.isoRange(start, lastDay)
            WEEK -> mondayOf(anchor).let { "${it.monthValue}月${it.dayOfMonth}日 那周" }
            // 按日是 7 天窗口，写「11月15日」会误导（那是锚点，不是区间）
            DAY -> "${start.monthValue}月${start.dayOfMonth}日 ~ ${lastDay.monthValue}月${lastDay.dayOfMonth}日"
            else -> DateFmt.periodLabel(kind, anchor)
        }

    /** 区间内的第几天（0 起）；不在区间返回 -1 */
    fun indexOf(date: LocalDate): Int {
        if (date.isBefore(start) || !date.isBefore(endExclusive)) return -1
        return ChronoUnit.DAYS.between(start, date).toInt()
    }

    // ---------------- 翻页 ----------------

    /** 前后翻一页；自定义区间整段平移（长度不变） */
    fun shift(delta: Int): StatsPeriod = when (kind) {
        DAY -> copy(anchor = anchor.plusDays(delta.toLong()))
        WEEK -> copy(anchor = anchor.plusWeeks(delta.toLong()))
        MONTH -> copy(anchor = anchor.plusMonths(delta.toLong()))
        YEAR -> copy(anchor = anchor.plusYears(delta.toLong()))
        else -> {
            val span = dayCount.toLong()
            val by = span * delta
            copy(rangeStart = start.plusDays(by), rangeEnd = lastDay.plusDays(by))
        }
    }

    /** 上一期（等长）：环比 / 同比都用它，不再自己算 `endMs - span` */
    val prev: StatsPeriod get() = shift(-1)

    val next: StatsPeriod get() = shift(1)

    // ---------------- 图表要的回看窗口 ----------------

    /**
     * 趋势图最早需要的一天：
     * 按日看 7 天、按周看 4 周、按月看 6 个月、按年看 5 年；自定义区间同月看逐日、跨月看 12 个月。
     */
    val trendStart: LocalDate
        get() = when (kind) {
            DAY -> anchor.minusDays(DAYS_PER_DAY_VIEW.toLong())
            WEEK -> start.minusWeeks(3)
            MONTH -> start.minusMonths(5)
            YEAR -> LocalDate.of(anchor.year - 4, 1, 1)
            else -> if (start.year == lastDay.year && start.monthValue == lastDay.monthValue) start
            else monthStartOf(lastDay).minusMonths(11)
        }

    /** 分类逐月趋势：所选区间最后一个月的月初往前 12 个月（含当月） */
    val catTrendStart: LocalDate get() = monthStartOf(lastDay).minusMonths(11)

    /** 分类逐月趋势的结束（不含），= 最后一个月下一个月初 */
    val catTrendEndExclusive: LocalDate get() = monthStartOf(lastDay).plusMonths(1)

    /**
     * 取数窗口的起点：**所有要用的窗口里最早的那一天**。
     *
     * 这是「三页数字必须一致」的关键——以前报表的取数窗口只覆盖趋势（按月 6 个月），
     * 于是「环比」去查上个月、分类逐月趋势去查 12 个月时，账单根本不在内存里，
     * 结果恒为 0；自定义区间的环比更是永远 0。窗口一次给足，谁都不用再补查。
     */
    val fetchStart: LocalDate
        get() = minOf(start, prev.start, trendStart, catTrendStart)

    /** 给 SQL 的完整取数窗口 [fetchStart, endExclusive) */
    val fetchRange: Pair<Long, Long> get() = DateFmt.toMillis(fetchStart) to endMs

    // ---------------- 构造 ----------------

    companion object {
        const val DAY = 0
        const val MONTH = 1
        const val YEAR = 2
        const val CUSTOM = 3
        const val WEEK = 4

        /**
         * 「按日」视图往前回看几天（含锚点当天，共 [DAYS_PER_DAY_VIEW] + 1 天）。
         * 决策 D3：按日 = 最近 7 天，趋势图、排行、趋势三个视图共用同一个窗口。
         */
        const val DAYS_PER_DAY_VIEW = 6

        fun day(anchor: LocalDate): StatsPeriod = StatsPeriod(DAY, anchor)

        fun week(anchor: LocalDate): StatsPeriod = StatsPeriod(WEEK, anchor)

        fun month(anchor: LocalDate): StatsPeriod = StatsPeriod(MONTH, anchor)

        fun year(anchor: LocalDate): StatsPeriod = StatsPeriod(YEAR, anchor)

        fun custom(start: LocalDate, end: LocalDate): StatsPeriod =
            StatsPeriod(CUSTOM, start, start, end)

        /**
         * 从界面状态四元组构造（periodKind / anchor / rangeStart / rangeEnd）。
         * 自定义区间的首尾顺序反了就地纠正，越界的 kind 退回按月。
         */
        fun of(kind: Int, anchor: LocalDate, rangeStart: LocalDate, rangeEnd: LocalDate): StatsPeriod {
            val k = if (kind in DAY..WEEK) kind else MONTH
            return StatsPeriod(k, anchor, minOf(rangeStart, rangeEnd), maxOf(rangeStart, rangeEnd))
        }

        /** 周一为一周第一天（与收支日历格子一致） */
        internal fun mondayOf(date: LocalDate): LocalDate =
            date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        private fun monthStartOf(date: LocalDate): LocalDate = date.withDayOfMonth(1)
    }
}
