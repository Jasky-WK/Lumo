package com.qingjizhang.app.data

import com.qingjizhang.app.util.DateFmt
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/**
 * 预算的「当前这一期」（v2.41.0 · 总清单 §8.2）。
 *
 * 以前一条预算就是一个固定区间 `startMillis..endMillis`，过了期限就变成「已结束」，
 * 用户每个月都得重新建一条 —— 这等于没做预算。现在多三种循环（每月 / 每周 / 每年），
 * 区间是**现算**的，不落库：
 *
 * - 不落库的理由：落库就要有个「谁负责往前推」的角色 —— 要么启动时改表（打开 App 就写库），
 *   要么闹钟里改（用户不开闹钟就永远停在上个月）。现算是纯函数，永远对，且可单测。
 * - 首次区间只用来记住「这个预算从什么时候开始存在」，循环预算不再看它的结束日。
 *
 * 层级（[Budget.parentId]）不参与区间计算，只影响展示与汇总。
 */
object BudgetPeriod {

    const val NONE = 0
    const val MONTHLY = 1
    const val WEEKLY = 2
    const val YEARLY = 3

    val labels = listOf("不循环", "每月", "每周", "每年")

    /** 这一期的 [start, endExclusive)，单位毫秒 */
    fun rangeOf(budget: Budget, today: LocalDate): Pair<Long, Long> {
        val (s, e) = when (budget.recurKind) {
            MONTHLY -> {
                val ym = YearMonth.from(today)
                ym.atDay(1) to ym.plusMonths(1).atDay(1)
            }
            WEEKLY -> {
                val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                monday to monday.plusWeeks(1)
            }
            YEARLY -> {
                LocalDate.of(today.year, 1, 1) to LocalDate.of(today.year + 1, 1, 1)
            }
            // 不循环：沿用创建时填的起止（endMillis 含当天 → 右开要 +1 天）
            else -> DateFmt.dateOf(budget.startMillis) to DateFmt.dateOf(budget.endMillis).plusDays(1)
        }
        return DateFmt.toMillis(s) to DateFmt.toMillis(e)
    }

    /** 上一期的 [start, endExclusive)：结转要用 */
    fun previousRangeOf(budget: Budget, today: LocalDate): Pair<Long, Long> {
        val (startMs, _) = rangeOf(budget, today)
        val prevAnchor = DateFmt.dateOf(startMs).minusDays(1)
        return rangeOf(budget, prevAnchor)
    }

    /** 0 未开始 / 1 进行中 / 2 已结束。循环预算恒为「进行中」 */
    fun phaseOf(budget: Budget, today: LocalDate): Int {
        if (budget.recurKind != NONE) return 1
        if (today.isBefore(DateFmt.dateOf(budget.startMillis))) return 0
        if (today.isAfter(DateFmt.dateOf(budget.endMillis))) return 2
        return 1
    }

    /** 这一期的文案（卡片副标题）：循环预算写「11月」「第 46 周」「2026 年」，非循环写日期段 */
    fun labelOf(budget: Budget, today: LocalDate): String = when (budget.recurKind) {
        MONTHLY -> "${today.monthValue} 月"
        WEEKLY -> {
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            "${monday.monthValue}/${monday.dayOfMonth} 那周"
        }
        YEARLY -> "${today.year} 年"
        else -> DateFmt.isoRange(DateFmt.dateOf(budget.startMillis), DateFmt.dateOf(budget.endMillis))
    }

    /**
     * 上期结转进来的金额：上期没用完的部分，只在「循环 + 开了结转」时非 0。
     *
     * 超支不往下摊（负数按 0 处理）—— 上期超支已经提醒过一次，再压到下期只会让下期
     * 一开局就红着，用户会直接关掉这个预算。
     */
    fun carryOverCents(
        budget: Budget,
        txns: List<Txn>,
        excludedAccountIds: Set<Long>,
        today: LocalDate
    ): Long {
        if (budget.recurKind == NONE || !budget.carryOver) return 0L
        val (ps, pe) = previousRangeOf(budget, today)
        val used = txns.filter { t ->
            t.dateMillis in ps until pe &&
                Repository.countsInBudget(t, budget.direction) &&
                (budget.categoryId == 0L || t.categoryId == budget.categoryId) &&
                (budget.accountId == 0L || t.accountId == budget.accountId) &&
                Repository.matchesBudgetKeyword(budget.keyword, t) &&
                Repository.inStatsAccountScope(t, excludedAccountIds)
        }.sumOf { Repository.effectiveCents(it) }
        return (budget.amountCents - used).coerceAtLeast(0L)
    }
}
