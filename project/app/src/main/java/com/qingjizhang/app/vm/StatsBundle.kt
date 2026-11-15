package com.qingjizhang.app.vm

import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.StatsPeriod
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.DonutSlice
import com.qingjizhang.app.ui.theme.Palette
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.ReportCat
import com.qingjizhang.app.util.ReportMonth
import com.qingjizhang.app.util.ReportStats
import java.time.LocalDate
import kotlin.math.roundToLong

/**
 * 一次区间扫描的全部聚合结果（v2.31.0 · 三合一 Step 1）。
 *
 * 以前总览页（`buildStats`）和报表页（`buildReport`）各扫一遍同一批账单，
 * 各自算收入 / 支出 / 分类 / 趋势 / 环比；日历页（`calDays`）又自己扫第三遍，
 * 而且用的是全表数据、**没过「不计入净资产」账户的口径**。
 * 于是同一段时间，三个页面能给出三种数字。
 *
 * 现在只有一个 [buildStatsBundle]：给定「账单 + 分类 + 账户 + 区间」，
 * 一次性算出所有页面要的每一个数字。总览和报表拿到的都是同一份结果的不同投影（见
 * [toPeriodStats] / [toReportStats]），日历的每日格子和 [days] 同源。
 * 想加新视图也只是从这里多读一个字段，不会再出现「第二套口径」。
 */
internal data class StatsBundle(
    val period: StatsPeriod,
    /** 账本名（报表卡与导出图上要写） */
    val ledgerName: String = "账本",
    /** 图表口径：0 支出 / 1 收入 */
    val flow: Int = 0,
    /** 分类口径：0 大类 / 1 小类 / 2 账户 */
    val catMode: Int = 0,

    /* ---------------- 三个数字（所有页面共用） ---------------- */
    val incomeCents: Long = 0L,
    val expenseCents: Long = 0L,
    val txnCount: Int = 0,

    /* ---------------- 图表口径对应的一组 ---------------- */
    val flowLabel: String = "支出",
    val flowCents: Long = 0L,
    val flowCount: Int = 0,
    /** 日均（按图表口径均摊到区间天数） */
    val avgPerDayCents: Long = 0L,
    val legend: String = "",

    /* ---------------- 分类 ---------------- */
    /** 环形 / 气泡用的切片（超过 6 类会合并「其他」） */
    val slices: List<DonutSlice> = emptyList(),
    /** 排行用的完整分类列表（一级分类，子分类上卷） */
    val expenseCats: List<ReportCat> = emptyList(),
    val incomeCats: List<ReportCat> = emptyList(),

    /* ---------------- 趋势 ---------------- */
    val trendValues: List<Long> = emptyList(),
    val trendLabels: List<String> = emptyList(),
    val trendTitle: String = "支出趋势",

    /* ---------------- 月度视图 ---------------- */
    /** 按年 12 个桶；其余区间合成 1 个桶（报表柱状图 / 导出图用） */
    val months: List<ReportMonth> = emptyList(),
    /** 月内逐日累计，只在「按月」下非空 */
    val cumIncome: List<Long> = emptyList(),
    val cumExpense: List<Long> = emptyList(),
    val cumDayCount: Int = 0,

    /* ---------------- 对比 ---------------- */
    /** 上一期（等长）合计，环比用 */
    val prevIncomeCents: Long = 0L,
    val prevExpenseCents: Long = 0L,
    /** 上一个自然月的「同期」（同一天数窗口），只在「按月」下有意义 */
    val prevSameIncomeCents: Long = 0L,
    val prevSameExpenseCents: Long = 0L,

    /* ---------------- 极值 / 活跃度 ---------------- */
    val maxExpenseCents: Long = 0L,
    val maxExpenseNote: String = "",
    val activeDays: Int = 0,

    /* ---------------- 预算 ---------------- */
    /** 只在「单个自然月」有意义，其余为 0 */
    val budgetCents: Long = 0L,
    val budgetUsedCents: Long = 0L,

    /* ---------------- 分类逐月（近 12 个月） ---------------- */
    val trendMonths: List<String> = emptyList(),
    val catTrend: Map<Long, List<Long>> = emptyMap(),

    /* ---------------- 每日聚合（日历格子） ---------------- */
    /** 下标 0 = 区间第一天；`DayStat.day` 是「几号」 */
    val days: List<DayStat> = emptyList()
) {
    val balanceCents: Long get() = incomeCents - expenseCents

    /** 总览页要的形状 */
    fun toPeriodStats(): PeriodStats = PeriodStats(
        incomeCents = incomeCents,
        expenseCents = expenseCents,
        balanceCents = balanceCents,
        txnCount = txnCount,
        slices = slices,
        trendValues = trendValues,
        trendLabels = trendLabels,
        trendTitle = trendTitle,
        legend = legend,
        flowLabel = flowLabel,
        flowCents = flowCents
    )

    /** 报表页 / 导出图片要的形状 */
    fun toReportStats(): ReportStats = ReportStats(
        ledgerName = ledgerName,
        title = period.label,
        months = months,
        incomeCents = incomeCents,
        expenseCents = expenseCents,
        count = txnCount,
        expenseCats = expenseCats,
        incomeCats = incomeCats,
        startMs = period.startMs,
        endMs = period.endMs,
        prevIncomeCents = prevIncomeCents,
        prevExpenseCents = prevExpenseCents,
        maxExpenseCents = maxExpenseCents,
        maxExpenseNote = maxExpenseNote,
        activeDays = activeDays,
        budgetCents = budgetCents,
        budgetUsedCents = budgetUsedCents,
        cumIncome = cumIncome,
        cumExpense = cumExpense,
        cumDayCount = cumDayCount,
        prevSameIncomeCents = prevSameIncomeCents,
        prevSameExpenseCents = prevSameExpenseCents,
        trendMonths = trendMonths,
        catTrend = catTrend
    )

    companion object {
        /** 首帧占位（Flow 还没出值时用，界面看到的是全 0 而不是闪一下空列表） */
        fun empty(period: StatsPeriod = StatsPeriod.month(LocalDate.now())): StatsBundle =
            StatsBundle(period = period)
    }
}

/**
 * 一次扫描算出全部聚合。
 *
 * 入参 [list] 必须已经按 [StatsPeriod.fetchRange] 取回、并已按「不计入净资产」账户过滤过
 * （过滤在 `AppViewModel.statsTxns` 里做，与这里的分组统计是两件事）。
 * 窗口内多出来的「上一期 / 12 个月趋势」数据不会污染本期数字——每个指标都自己按日期切。
 */
internal fun buildStatsBundle(
    list: List<Txn>,
    cats: List<Category>,
    accs: List<Account>,
    period: StatsPeriod,
    flow: Int,
    catMode: Int,
    nowMs: Long,
    /** 账本的月度预算（分）；非按月区间不参与计算 */
    monthlyBudgetCents: Long = 0L,
    ledgerName: String = "账本"
): StatsBundle {
    val flowType = if (flow == 1) TxnType.INCOME else TxnType.EXPENSE
    val flowLabel = if (flow == 1) "收入" else "支出"

    // ---------------- 本期 ----------------
    val startMs = period.startMs
    val endMs = period.endMs
    val inRange = list.filter { it.dateMillis in startMs until endMs }
    val counted = inRange.filter { Repository.countsInStats(it) }
    val income = counted.filter { it.type == TxnType.INCOME }.sumOf { Repository.effectiveCents(it) }
    val expense = counted.filter { it.type == TxnType.EXPENSE }.sumOf { Repository.effectiveCents(it) }

    // ---------------- 分类（切片 + 排行） ----------------
    val parentOf = { id: Long -> cats.firstOrNull { it.id == id }?.parentId ?: 0L }
    val nameOf = { id: Long -> cats.firstOrNull { it.id == id }?.name ?: "未分类" }
    val parentName = { id: Long ->
        val pid = parentOf(id)
        if (pid != 0L) cats.firstOrNull { it.id == pid }?.name ?: "未分类"
        else cats.firstOrNull { it.id == id }?.name ?: "未分类"
    }
    val parentIdOf = { id: Long ->
        val pid = parentOf(id)
        if (pid != 0L) pid else cats.firstOrNull { it.id == id }?.id ?: 0L
    }

    fun rank(type: TxnType): List<ReportCat> =
        counted.filter { it.type == type }
            .groupBy { parentName(it.categoryId) }
            .map { (name, ts) ->
                ReportCat(
                    name = name,
                    cents = ts.sumOf { Repository.effectiveCents(it) },
                    count = ts.size,
                    id = ts.firstOrNull()?.let { parentIdOf(it.categoryId) } ?: 0L
                )
            }
            .sortedByDescending { it.cents }

    val grouped = mutableMapOf<String, Long>()
    // 每个桶记住它的真实 id（分类 id 或账户 id），供图例下钻精确过滤（F17）
    val idOfBucket = mutableMapOf<String, Long>()
    counted.filter { it.type == flowType }.forEach { t ->
        val key = when (catMode) {
            // v2.31.0 修：一级分类的 parentId 是 0，旧实现到这里就落进「未分类」，
            // 于是总览的环形图把所有直接记在一级分类上的支出合并成一块「未分类」，
            // 而报表的分类表格是对的 —— 这也是「总览和报表数字对不上」的一个来源。
            0 -> parentOf(t.categoryId).takeIf { it != 0L }?.let { p -> nameOf(p) } ?: nameOf(t.categoryId)
            1 -> if (t.categoryId != 0L) nameOf(t.categoryId) else "未分类"
            else -> accs.firstOrNull { it.id == t.accountId }?.name ?: "未知账户"
        }
        val bucketId = when (catMode) {
            // v2.31.0：一级分类的 parentId 是 0，以前这里就取到 0 —— 图例点「餐饮」会被当成
            // 「合并桶」而显示全部账单。一级分类的真实 id 就是它自己，取它，下钻才准。
            0 -> parentOf(t.categoryId).takeIf { it != 0L } ?: t.categoryId
            1 -> t.categoryId
            else -> t.accountId
        }
        // 同一名称只记第一个 id（「未分类」这类 id = 0 的桶本来就不可下钻）
        if (bucketId != 0L && !idOfBucket.containsKey(key)) idOfBucket[key] = bucketId
        grouped[key] = (grouped[key] ?: 0L) + Repository.effectiveCents(t)
    }
    val entries = grouped.entries.sortedByDescending { it.value }
    val shown: List<Pair<String, Long>> = if (entries.size <= 6) {
        entries.map { it.key to it.value }
    } else {
        entries.take(5).map { it.key to it.value } +
            ("其他（${entries.size - 5} 类）" to entries.drop(5).sumOf { it.value })
    }
    val slices = shown.mapIndexed { i, p ->
        DonutSlice(
            label = p.first,
            valueCents = p.second,
            color = Palette[i % Palette.size],
            id = idOfBucket[p.first] ?: 0L,
            isAccount = catMode == 2
        )
    }
    val flowCents = if (flow == 1) income else expense
    val flowCount = counted.count { it.type == flowType }
    val avg = if (flowCents == 0L) 0L else (flowCents.toDouble() / period.dayCount).roundToLong()

    // ---------------- 趋势（窗口以这一期为基准） ----------------
    val (trendValues, trendLabels, trendTitle) = buildTrend(list, flowType, flowLabel, period)

    // ---------------- 月度柱 / 月内累计 ----------------
    val months: List<ReportMonth> = if (period.kind == StatsPeriod.YEAR) {
        (1..12).map { m ->
            val s = DateFmt.toMillis(LocalDate.of(period.anchor.year, m, 1))
            val e = DateFmt.toMillis(LocalDate.of(period.anchor.year, m, 1).plusMonths(1))
            val sub = counted.filter { it.dateMillis in s until e }
            ReportMonth(
                label = "${m}月",
                incomeCents = sub.filter { it.type == TxnType.INCOME }.sumOf { Repository.effectiveCents(it) },
                expenseCents = sub.filter { it.type == TxnType.EXPENSE }.sumOf { Repository.effectiveCents(it) },
                count = sub.size
            )
        }
    } else {
        listOf(
            ReportMonth(
                label = DateFmt.periodLabel(period.kind, period.anchor),
                incomeCents = income,
                expenseCents = expense,
                count = counted.size
            )
        )
    }
    val cum = if (period.kind == StatsPeriod.MONTH) {
        buildCumulativeSeries(list, startMs, endMs, nowMs)
    } else {
        CumulativeSeries(emptyList(), emptyList(), 0)
    }

    // ---------------- 环比：上一期 + 上月同期 ----------------
    val prev = period.prev
    val prevCounted = list.filter { it.dateMillis in prev.startMs until prev.endMs }
        .filter { Repository.countsInStats(it) }
    val prevIncome = prevCounted.filter { it.type == TxnType.INCOME }.sumOf { Repository.effectiveCents(it) }
    val prevExpense = prevCounted.filter { it.type == TxnType.EXPENSE }.sumOf { Repository.effectiveCents(it) }

    val (prevSameIncome, prevSameExpense) = if (period.kind == StatsPeriod.MONTH && cum.dayCount > 0) {
        val prevFirst = period.start.minusMonths(1)
        val days = minOf(cum.dayCount, prevFirst.lengthOfMonth())
        val prevEnd = DateFmt.toMillis(prevFirst.withDayOfMonth(days).plusDays(1))
        val sub = counted.filter { it.dateMillis in DateFmt.toMillis(prevFirst) until prevEnd }
        sub.filter { it.type == TxnType.INCOME }.sumOf { Repository.effectiveCents(it) } to
            sub.filter { it.type == TxnType.EXPENSE }.sumOf { Repository.effectiveCents(it) }
    } else {
        0L to 0L
    }

    // ---------------- 极值 / 活跃度 / 预算 ----------------
    val maxExpense = counted.filter { it.type == TxnType.EXPENSE }
        .maxByOrNull { Repository.effectiveCents(it) }
    val activeDays = counted.map { DateFmt.dateOf(it.dateMillis) }.distinct().size
    val oneMonth = period.kind == StatsPeriod.MONTH
    val budgetUsed = if (oneMonth) {
        counted.filter { it.type == TxnType.EXPENSE && Repository.countsInBudget(it) }
            .sumOf { Repository.effectiveCents(it) }
    } else 0L

    // ---------------- 分类逐月（近 12 个月） ----------------
    val (trendMonths, catTrend) = buildCatTrend(list, cats, endMs)

    return StatsBundle(
        period = period,
        ledgerName = ledgerName,
        flow = flow,
        catMode = catMode,
        incomeCents = income,
        expenseCents = expense,
        txnCount = counted.size,
        flowLabel = flowLabel,
        flowCents = flowCents,
        flowCount = flowCount,
        avgPerDayCents = avg,
        legend = "$flowLabel ${Money.text(flowCents)}，日均 ${Money.text(avg)}，共计 $flowCount 笔",
        slices = slices,
        expenseCats = rank(TxnType.EXPENSE),
        incomeCats = rank(TxnType.INCOME),
        trendValues = trendValues,
        trendLabels = trendLabels,
        trendTitle = trendTitle,
        months = months,
        cumIncome = cum.income,
        cumExpense = cum.expense,
        cumDayCount = cum.dayCount,
        prevIncomeCents = prevIncome,
        prevExpenseCents = prevExpense,
        prevSameIncomeCents = prevSameIncome,
        prevSameExpenseCents = prevSameExpense,
        maxExpenseCents = maxExpense?.let { Repository.effectiveCents(it) } ?: 0L,
        maxExpenseNote = maxExpense?.note.orEmpty(),
        activeDays = activeDays,
        budgetCents = if (oneMonth) monthlyBudgetCents else 0L,
        budgetUsedCents = budgetUsed,
        trendMonths = trendMonths,
        catTrend = catTrend,
        days = buildDayStats(inRange, period)
    )
}

/** 趋势柱状图：按日 7 天 / 按周 4 周 / 按月 6 个月 / 按年 5 年 / 自定义（同月逐日，跨月逐月） */
private fun buildTrend(
    list: List<Txn>,
    flowType: TxnType,
    flowLabel: String,
    period: StatsPeriod
): Triple<List<Long>, List<String>, String> {
    fun sumOf(dateRange: Pair<Long, Long>): Long =
        list.filter {
            Repository.countsInStats(it) && it.type == flowType &&
                it.dateMillis in dateRange.first until dateRange.second
        }.sumOf { Repository.effectiveCents(it) }

    return when (period.kind) {
        StatsPeriod.DAY -> {
            val days = (6 downTo 0).map { period.anchor.minusDays(it.toLong()) }
            Triple(
                days.map { sumOf(DateFmt.dayRange(it)) },
                days.map { it.dayOfMonth.toString() },
                "近 7 日$flowLabel"
            )
        }
        StatsPeriod.WEEK -> {
            val weeks = (3 downTo 0).map {
                val s = StatsPeriod.mondayOf(period.anchor).minusWeeks(it.toLong())
                s to s.plusWeeks(1)
            }
            Triple(
                weeks.map { (s, e) -> sumOf(DateFmt.toMillis(s) to DateFmt.toMillis(e)) },
                weeks.map { (s, _) -> "${s.monthValue}/${s.dayOfMonth}" },
                "近 4 周$flowLabel"
            )
        }
        StatsPeriod.MONTH -> {
            val months = (5 downTo 0).map { period.anchor.minusMonths(it.toLong()) }
            Triple(
                months.map { sumOf(DateFmt.monthRange(it)) },
                months.map { "${it.monthValue}月" },
                "逐月$flowLabel"
            )
        }
        StatsPeriod.YEAR -> {
            val years = (4 downTo 0).map { period.anchor.year - it }
            Triple(
                years.map { sumOf(DateFmt.yearRange(LocalDate.of(it, 1, 1))) },
                years.map { it.toString() },
                "逐年$flowLabel"
            )
        }
        else -> {
            val sameMonth = period.start.year == period.lastDay.year &&
                period.start.monthValue == period.lastDay.monthValue
            if (sameMonth) {
                val days = (0 until period.dayCount).map { period.start.plusDays(it.toLong()) }
                Triple(
                    days.map { sumOf(DateFmt.dayRange(it)) },
                    days.map { it.dayOfMonth.toString() },
                    "逐日$flowLabel"
                )
            } else {
                val firstMonth = period.start.withDayOfMonth(1)
                val lastMonth = period.lastDay.withDayOfMonth(1)
                val n = java.time.temporal.ChronoUnit.MONTHS.between(firstMonth, lastMonth).toInt()
                val months = (0..n).map { firstMonth.plusMonths(it.toLong()) }.takeLast(12)
                Triple(
                    months.map { sumOf(DateFmt.monthRange(it)) },
                    months.map { "${it.monthValue}月" },
                    "逐月$flowLabel"
                )
            }
        }
    }
}

/**
 * 每日聚合（日历格子）：区间内每天的收入 / 支出 / 笔数。
 *
 * 日历页的「本月合计」就是它求和，所以和总览/报表**不可能**再算出两个数——
 * 以前日历是拿全表自己扫一遍，还没过「不计入净资产」账户的口径，同一个月的合计能和总览差几千块。
 */
internal fun buildDayStats(list: List<Txn>, period: StatsPeriod): List<DayStat> {
    val arr = MutableList(period.dayCount) { i ->
        DayStat(day = period.start.plusDays(i.toLong()).dayOfMonth)
    }
    list.forEach { t ->
        val idx = period.indexOf(DateFmt.dateOf(t.dateMillis))
        if (idx < 0) return@forEach
        val cur = arr[idx]
        val counts = Repository.countsInStats(t)
        arr[idx] = when {
            counts && t.type == TxnType.INCOME -> cur.copy(
                incomeCents = cur.incomeCents + Repository.effectiveCents(t),
                count = cur.count + 1
            )
            counts && t.type == TxnType.EXPENSE -> cur.copy(
                expenseCents = cur.expenseCents + Repository.effectiveCents(t),
                count = cur.count + 1
            )
            // 互转 / 借贷 / 不计入收支的账单：只算「几笔」，不进收入支出
            else -> cur.copy(otherCount = cur.otherCount + 1, count = cur.count + 1)
        }
    }
    return arr
}
