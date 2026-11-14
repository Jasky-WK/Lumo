package com.qingjizhang.app.data

import com.qingjizhang.app.util.DateFmt
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 热力图指标：金额（只算支出）/ 笔数（支出 + 收入） */
enum class HeatMetric { AMOUNT, COUNT }

/** 一个格子：某一天的支出金额与账单笔数 */
data class HeatCell(
    val date: LocalDate,
    /** 列索引（第几周，0 = 最早那一周） */
    val week: Int,
    /** 行索引（0 = 一周起始日，默认周一） */
    val day: Int,
    val amountCents: Long,
    val count: Int
)

/** 顶部月份标记：第 [week] 列开始的那一周属于 [label] 月 */
data class HeatMonthMark(val week: Int, val label: String)

/**
 * 一年热力图的数据模型。
 *
 * 设计参照厘米记账 `ReportHeatmapCalculator`（见 `文档/规划/厘米记账逆向/05` §3），
 * 关键是**用 P95 而不是最大值做颜色分母**：
 * 一年里只要有一笔房租，最大值归一化就会把其余 364 天全压成白色，
 * 看着像「这一年没记账」，而 P95 让「日常水平」占满色阶。
 */
data class HeatmapModel(
    val cells: List<HeatCell> = emptyList(),
    val weeks: Int = 0,
    val marks: List<HeatMonthMark> = emptyList(),
    /** 金额档的「繁忙阈值」= 非零天的 P95（分） */
    val busyAmountCents: Long = 0L,
    /** 笔数档的「繁忙阈值」= 非零天的 P95 */
    val busyCount: Int = 0,
    val maxAmountCents: Long = 0L,
    val maxCount: Int = 0,
    val totalAmountCents: Long = 0L,
    val totalCount: Int = 0,
    /** 有记录的天数（用来算「平均每个记账日花多少」） */
    val activeDays: Int = 0,
    val start: LocalDate? = null,
    val end: LocalDate? = null
) {
    val isEmpty: Boolean get() = cells.isEmpty() || totalCount == 0

    private fun rawLevel(value: Long, busy: Long): Int = when {
        value <= 0L -> 0
        busy <= 0L -> 4 // 有值但阈值是 0（只有一天有记录）→ 直接最深
        else -> (Math.min(3.0, Math.floor(value.toDouble() / busy * 4.0))).toInt() + 1
    }

    /** 0..4 五档，4 = P95 及以上统一最深 */
    fun levelOf(cell: HeatCell, metric: HeatMetric): Int = when (metric) {
        HeatMetric.AMOUNT -> rawLevel(cell.amountCents, busyAmountCents)
        HeatMetric.COUNT -> rawLevel(cell.count.toLong(), busyCount.toLong())
    }

    /** 某一格在图例里显示的数值 */
    fun valueOf(cell: HeatCell, metric: HeatMetric): Long = when (metric) {
        HeatMetric.AMOUNT -> cell.amountCents
        HeatMetric.COUNT -> cell.count.toLong()
    }
}

object HeatmapData {

    /** 网格覆盖的天数：一年 */
    const val DAYS = 365

    /**
     * 构建热力图。
     *
     * 口径与报表一致：只算 [Repository.countsInStats] 的账单；
     * 金额只累加支出（收入不算「花得多」），笔数支出收入都算；
     * 未来日期直接丢弃（周期账单可能提前生成）。
     */
    fun build(
        txns: List<Txn>,
        today: LocalDate,
        weekStart: DayOfWeek = DayOfWeek.MONDAY
    ): HeatmapModel {
        // ① 先把网格起点算出来，后面才好在同一区间里过滤
        val back = today.minusDays((DAYS - 1).toLong())
        val lead = ((back.dayOfWeek.value - weekStart.value) + 7) % 7
        val start = back.minusDays(lead.toLong())

        val amountByDay = HashMap<LocalDate, Long>()
        val countByDay = HashMap<LocalDate, Int>()
        txns.forEach { t ->
            if (t.deletedAt > 0L) return@forEach
            if (t.type != TxnType.EXPENSE && t.type != TxnType.INCOME) return@forEach
            if (!Repository.countsInStats(t)) return@forEach
            val d = DateFmt.dateOf(t.dateMillis)
            if (d.isAfter(today) || d.isBefore(start)) return@forEach
            countByDay[d] = (countByDay[d] ?: 0) + 1
            if (t.type == TxnType.EXPENSE) {
                amountByDay[d] = (amountByDay[d] ?: 0L) + Repository.effectiveCents(t)
            }
        }

        // ② 行优先铺格子：week = i / 7，day = i % 7
        val cells = ArrayList<HeatCell>(DAYS + 6)
        var d = start
        while (!d.isAfter(today)) {
            val i = cells.size
            cells += HeatCell(
                date = d,
                week = i / 7,
                day = i % 7,
                amountCents = amountByDay[d] ?: 0L,
                count = countByDay[d] ?: 0
            )
            d = d.plusDays(1)
        }
        val weeks = if (cells.isEmpty()) 0 else cells.last().week + 1

        // ③ P95 作为繁忙阈值（最近秩法，不插值）
        val nzAmounts = cells.map { it.amountCents }.filter { it > 0L }.sorted()
        val nzCounts = cells.map { it.count }.filter { it > 0 }.sorted()
        val busyAmount = percentile95(nzAmounts.map { it.toDouble() }).toLong()
        val busyCount = percentile95(nzCounts.map { it.toDouble() }).toInt()

        return HeatmapModel(
            cells = cells,
            weeks = weeks,
            marks = monthMarks(cells, weeks),
            busyAmountCents = busyAmount,
            busyCount = busyCount,
            maxAmountCents = nzAmounts.lastOrNull() ?: 0L,
            maxCount = nzCounts.lastOrNull() ?: 0,
            totalAmountCents = nzAmounts.sum(),
            totalCount = nzCounts.sum(),
            activeDays = maxOf(nzAmounts.size, nzCounts.size),
            start = cells.firstOrNull()?.date,
            end = cells.lastOrNull()?.date
        )
    }

    /**
     * 月份标记：每列第一天的月份一变就记一笔。
     * 前两个标记相隔不足 3 周去掉第一个——手机上那两个「7月」「8月」会叠在一起。
     */
    internal fun monthMarks(cells: List<HeatCell>, weeks: Int): List<HeatMonthMark> {
        val marks = ArrayList<HeatMonthMark>()
        var lastMonth = -1
        for (w in 0 until weeks) {
            val first = cells.getOrNull(w * 7) ?: break
            val m = first.date.monthValue
            if (m != lastMonth) {
                marks += HeatMonthMark(w, "${m}月")
                lastMonth = m
            }
        }
        if (marks.size > 1 && marks[1].week - marks[0].week < 3) marks.removeAt(0)
        return marks
    }

    /** 最近秩法 P95：`sorted[floor((n-1)*0.95)]` */
    internal fun percentile95(sorted: List<Double>): Double {
        if (sorted.isEmpty()) return 0.0
        val idx = Math.floor((sorted.size - 1) * 0.95).toInt().coerceIn(0, sorted.size - 1)
        return sorted[idx]
    }

    /** 某天在网格里的第几列（给「跳到今天」用） */
    fun weekOf(model: HeatmapModel, date: LocalDate): Int? =
        model.cells.firstOrNull { it.date == date }?.week

    /** 两个日期相差多少天（列表副标题里算「连续记账天数」之类用） */
    fun daysBetween(a: LocalDate, b: LocalDate): Long = ChronoUnit.DAYS.between(a, b)
}
