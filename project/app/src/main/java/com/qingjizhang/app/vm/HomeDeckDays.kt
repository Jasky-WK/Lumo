package com.qingjizhang.app.vm

import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import java.time.LocalDate

/**
 * 牌堆的取数范围（v2.88.0）：能往回拖 45 天、往前拖 10 天。
 *
 * 为什么不只是「本月」：跨月看账是常态（月初想回看上月最后几天），
 * 而尺子一旦停在边界就拖不动，用户会以为坏了。
 */
const val DeckBackDays = 45
const val DeckAheadDays = 10

/**
 * 日牌堆的一格：某一天的收支汇总 + 最多三笔样例（v2.88.0）。
 *
 * 为什么不在 SQL 里 GROUP BY：牌堆的卡面要显示「前 3 笔流水」，只拿汇总还得再查一次；
 * 窗口只有 56 天、几百行，一次读进来在内存里切比两次查询便宜。
 */
data class DeckDay(
    /** 当日支出（口径同统计页：[Repository.effectiveCents]） */
    val outCents: Long,
    /** 当日收入 */
    val inCents: Long,
    /** 当日账单笔数（**不含互转** —— 互转在两个账户之间搬钱，算笔数会让「N 笔 · 收 X」自相矛盾） */
    val count: Int,
    /** 卡面下半部分的三笔样例，已按时间倒序 */
    val samples: List<Txn>
)

/**
 * 把一段时间的账单按天聚合成牌堆数据。
 *
 * 口径全部走 Repository：`inStatsAccountScope`（不计入净资产的账户不参与汇总）+
 * `effectiveCents`（退款 / 优惠后的实计金额）。**不要在这里临时写一套判断** ——
 * 牌堆上的数字必须和总览、明细页表头对得上。
 */
fun buildDeckDays(txns: List<Txn>, excludedAccountIds: Set<Long>): Map<LocalDate, DeckDay> {
    if (txns.isEmpty()) return emptyMap()
    val byDay = LinkedHashMap<LocalDate, MutableList<Txn>>()
    for (t in txns) {
        byDay.getOrPut(com.qingjizhang.app.util.DateFmt.dateOf(t.dateMillis)) { mutableListOf() }.add(t)
    }
    val out = LinkedHashMap<LocalDate, DeckDay>(byDay.size)
    for ((day, list) in byDay) {
        var outCents = 0L
        var inCents = 0L
        var count = 0
        for (t in list) {
            if (t.type == TxnType.TRANSFER) continue
            val counted = Repository.inStatsAccountScope(t, excludedAccountIds)
            if (counted) {
                when (t.type) {
                    TxnType.EXPENSE -> outCents += Repository.effectiveCents(t)
                    TxnType.INCOME -> inCents += Repository.effectiveCents(t)
                    else -> Unit
                }
            }
            count++
        }
        // 样例给卡面用：支出优先（看这天花了什么），最多 3 笔
        val samples = list
            .filter { it.type != TxnType.TRANSFER }
            .sortedByDescending { it.dateMillis }
            .take(3)
        out[day] = DeckDay(outCents, inCents, count, samples)
    }
    return out
}
