package com.qingjizhang.app.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * 信用卡「本期账单 / 可用额度 / 距还款日」的纯计算（v2.41.0 · 总清单 §4.2）。
 *
 * 拆成不碰数据库、不碰 Compose 的对象，因为这里有三个极易搞错、又极难在真机上验证的地方：
 *
 * 1. **账单日 ≠ 还款日**。账单日决定「哪一段消费算本期」，还款日决定「什么时候要还」。
 *    以前的实现只有 `creditDueDay`（还款日 + 前一天提醒），用户想知道的「这期刷了多少」
 *    根本没地方算 —— 这两件事必须分开表达。
 * 2. **账单日跨月**。账单日 5 号时，今天 11 月 3 日所属的「最近一个账单日」是 10 月 5 日，
 *    不是 11 月 5 日。写错就是整段金额错一个月。
 * 3. **还款日夹取**。还款日 31 号在 2 月要落成 28/29 号（与 [CreditReminder] 同一口径）。
 *
 * 账单日上限取 28：29~31 号在短月份不存在，银行账单日也只给到 28。
 */
data class CreditSummary(
    /** 已出账那一期的第一天（含） */
    val statementStart: LocalDate,
    /** 已出账那一期的结束（不含，= 账单日次日） */
    val statementEnd: LocalDate,
    /** 本期账单：已出账、尚未还的那部分 */
    val statementCents: Long,
    /** 未出账：本账期已经开始、但还没到下一个账单日的消费 */
    val pendingCents: Long,
    /** 可用额度；没设额度时为 null（不显示，别拿 0 冒充） */
    val availableCents: Long?,
    /** 下一个还款日；没设还款日时为 null */
    val dueDate: LocalDate?,
    /** 距还款日天数（0 = 今天，负数 = 已过期） */
    val daysToDue: Int?
)

object CreditCard {

    /** 不晚于 [today] 的最近一个账单日（账单日 1~28） */
    fun lastStatementDay(today: LocalDate, statementDay: Int): LocalDate {
        val d = statementDay.coerceIn(1, 28)
        val thisMonth = today.withDayOfMonth(d)
        return if (!thisMonth.isAfter(today)) thisMonth else thisMonth.minusMonths(1)
    }

    /** 不早于 [today] 的下一个还款日（还款日 1~31，缺日取当月最后一天） */
    fun nextDueDay(today: LocalDate, dueDay: Int): LocalDate {
        val d = dueDay.coerceIn(1, 31)
        val ym = YearMonth.from(today)
        val thisMonth = ym.atDay(minOf(d, ym.lengthOfMonth()))
        if (!thisMonth.isBefore(today)) return thisMonth
        val next = ym.plusMonths(1)
        return next.atDay(minOf(d, next.lengthOfMonth()))
    }

    /**
     * 区间内的净支出：[from, to) 的支出实计金额减去同区间的收入实计金额。
     * 退款 / 优惠 / 手续费都走 [Repository.effectiveCents]，与账户余额同一口径。
     */
    private fun netExpense(txns: List<Txn>, from: LocalDate, to: LocalDate): Long {
        val startMs = com.qingjizhang.app.util.DateFmt.toMillis(from)
        val endMs = com.qingjizhang.app.util.DateFmt.toMillis(to)
        val out = txns.filter {
            it.dateMillis in startMs until endMs && Repository.countsInStats(it)
        }
        val expense = out.filter { it.type == TxnType.EXPENSE }.sumOf { Repository.effectiveCents(it) }
        val income = out.filter { it.type == TxnType.INCOME }.sumOf { Repository.effectiveCents(it) }
        return expense - income
    }

    /**
     * 信用卡摘要。不是信用卡、或没设账单日时返回 null —— 这功能只对配好了的账户出现，
     * 不设就完全不显示，避免半成品数字误导人。
     */
    fun summary(account: Account, txns: List<Txn>, today: LocalDate): CreditSummary? {
        if (!account.isCreditCard) return null
        if (account.creditStatementDay !in 1..28) return null

        val last = lastStatementDay(today, account.creditStatementDay)
        val prev = last.minusMonths(1)
        // 已出账：上一个账单日之后 ~ 本账单日当天（含）→ 左闭右开 [prev+1, last+1)
        val statement = netExpense(txns, prev.plusDays(1), last.plusDays(1))
        // 未出账：本账单日之后 ~ 今天（含）
        val pending = netExpense(txns, last.plusDays(1), today.plusDays(1))

        val limit = account.creditLimitCents.takeIf { it > 0L }
        val available = limit?.let { it - statement - pending }

        val due = if (account.creditDueDay in 1..31) {
            nextDueDay(today, account.creditDueDay)
        } else null

        return CreditSummary(
            statementStart = prev.plusDays(1),
            statementEnd = last.plusDays(1),
            statementCents = statement.coerceAtLeast(0L),
            pendingCents = pending.coerceAtLeast(0L),
            availableCents = available,
            dueDate = due,
            daysToDue = due?.let { ChronoUnit.DAYS.between(today, it).toInt() }
        )
    }
}
