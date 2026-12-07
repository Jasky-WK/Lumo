package com.qingjizhang.app.vm

import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryTree
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.StatsPeriod
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.DONUT_MAX_SLICES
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
    /** v2.53.0：二级分类（明细）排行，厘米的「分类排行」就是这一层 */
    val expenseSubCats: List<ReportCat> = emptyList(),
    val incomeSubCats: List<ReportCat> = emptyList(),

    /* ---------------- 趋势 ---------------- */
    val trendValues: List<Long> = emptyList(),
    val trendLabels: List<String> = emptyList(),
    val trendTitle: String = "支出趋势",
    /** v2.53.0：每日净消费（支出 − 收入）与它自己的标签，总览那条线用 */
    val netTrendValues: List<Long> = emptyList(),
    val netTrendLabels: List<String> = emptyList(),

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
    val days: List<DayStat> = emptyList(),

    /* ---------------- 维度排行（v2.39.0 · §5.3） ---------------- */
    /**
     * 除分类以外的三个排行维度。全部按「本期 + 计入收支」的同一批账单算，
     * 所以这四个维度的合计**必然**等于 [expenseCents] / [incomeCents]——
     * 一个账单挂两个标签时会分别计入两个标签，这是维度本身的性质，不是口径错。
     */
    val tagCats: List<ReportCat> = emptyList(),
    val tagIncomeCats: List<ReportCat> = emptyList(),
    val accountCats: List<ReportCat> = emptyList(),
    val accountIncomeCats: List<ReportCat> = emptyList(),
    val merchantCats: List<ReportCat> = emptyList(),
    val merchantIncomeCats: List<ReportCat> = emptyList(),

    /* ---------------- 标签页的三张卡（v2.53.0） ----------------
     * 标签是一对多：`tagCats` 的合计会大于总支出，不能直接拿来当「已标记支出」。
     * 这两项按**账单**去重算：一笔挂了标签就算进 tagged，没挂就算进 untagged。
     */
    val taggedExpenseCents: Long = 0L,
    val untaggedExpenseCents: Long = 0L,

    /* ---------------- 口径透明化（v2.39.0 · §5.1） ---------------- */
    /** 本期支出账单上带的退款合计（不管口径开关怎么设，都是原始值，供说明文字用） */
    val refundCents: Long = 0L,
    val discountCents: Long = 0L,
    val feeCents: Long = 0L,
    /** 带退款的账单笔数 */
    val refundCount: Int = 0,
    /** 口径：true = 退款计入收入（支出不扣退款） */
    val refundAsIncome: Boolean = false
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
 * 统计口径（v2.39.0 · §5.1「退款口径」开关）。
 *
 * ⚠️ 它**只影响统计**，不影响账户余额 —— 余额永远按真实现金流（[Repository.accountDeltas]，
 * 内部仍用 `Repository.effectiveCents`）算。钱退回来了，卡里就是多了那笔，不会因为
 * 用户把口径切成「计入收入」而改变。
 *
 * 两种口径的**结余恒等**，只是收入 / 支出的分解不同：
 * ```
 * 冲减支出：支出 = 金额 − 退款 − 优惠 + 手续费
 * 计入收入：支出 = 金额 − 优惠 + 手续费，收入 += 退款
 * ```
 * 所以切换口径不会让「结余」跳变，只会让两个数字互相搬一点，这正是它安全的理由。
 */
internal data class StatsCaliber(val refundAsIncome: Boolean = false) {
    fun cents(t: Txn): Long = when (t.type) {
        TxnType.EXPENSE, TxnType.INCOME ->
            if (refundAsIncome) {
                (t.amountCents - t.discountCents + t.feeCents).coerceAtLeast(0L)
            } else {
                Repository.effectiveCents(t)
            }
        else -> t.amountCents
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
    ledgerName: String = "账本",
    /** 账单 id → 标签名（§5.3 标签排行用；不传就只有分类维度） */
    tagMap: Map<Long, List<String>> = emptyMap(),
    /** 统计口径（§5.1）；默认「退款冲减支出」= 老行为 */
    caliber: StatsCaliber = StatsCaliber()
): StatsBundle {
    val flowType = if (flow == 1) TxnType.INCOME else TxnType.EXPENSE
    val flowLabel = if (flow == 1) "收入" else "支出"

    // ---------------- 本期 ----------------
    val startMs = period.startMs
    val endMs = period.endMs
    val inRange = list.filter { it.dateMillis in startMs until endMs }
    val counted = inRange.filter { Repository.countsInStats(it) }

    // v2.53.0 · 标签页：按账单去重算「已标记 / 未标记」。
    // 不能用 tagCats 求和 —— 标签是一对多，一笔挂两个标签会被计两次。
    var taggedExpense = 0L
    var untaggedExpense = 0L
    counted.filter { it.type == TxnType.EXPENSE }.forEach { t ->
        val c = caliber.cents(t)
        if (tagMap[t.id].orEmpty().any { it.isNotBlank() }) taggedExpense += c else untaggedExpense += c
    }
    // 「退款计入收入」口径：退款不进支出，改加到收入里（结余恒等，见 StatsCaliber 注释）
    val refundToIncome = if (caliber.refundAsIncome) {
        counted.filter { it.type == TxnType.EXPENSE }.sumOf { it.refundCents }
    } else 0L
    val income = counted.filter { it.type == TxnType.INCOME }.sumOf { caliber.cents(it) } + refundToIncome
    val expense = counted.filter { it.type == TxnType.EXPENSE }.sumOf { caliber.cents(it) }

    // ---------------- 口径透明化：退款 / 优惠 / 手续费（原始值，与开关无关） ----------------
    val expenseTxns = counted.filter { it.type == TxnType.EXPENSE }
    val refundCents = expenseTxns.sumOf { it.refundCents }
    val discountCents = expenseTxns.sumOf { it.discountCents }
    val feeCents = expenseTxns.sumOf { it.feeCents }
    val refundCount = expenseTxns.count { it.refundCents > 0L }

    // ---------------- 分类（切片 + 排行） ----------------
    val catById = cats.associateBy { it.id }

    /**
     * 显示名（v2.86.0）：占位子分类「无」显示为它所属的一级名，悬空 / 未选显示「未分类」。
     * 规则唯一实现见 [CategoryTree] —— 明细页、排行、环形图都从那里取，不再各写一套。
     */
    fun displayName(id: Long): String = CategoryTree.name(catById, id)

    /** 大类桶：二级 / 占位都上卷到一级 id；无效 id 归 0 */
    fun topIdOf(id: Long): Long = CategoryTree.topId(catById, id)

    /**
     * 明细桶（v2.86.0）：**两种「没细分」必须落到同一个桶**（一级直挂 + 占位「无」）。
     *
     * 以前按**名字** groupBy，于是所有一级分类下的「无」被并成一行、
     * 多处同名的二级（「咖啡」）也被并成一行，而 `id` 只取第一个出现的那笔
     * → 排行行的金额是几个父分类的和，点进去却只筛一个 id，数字当然对不上。
     */
    fun subIdOf(id: Long): Long = CategoryTree.subId(catById, id)

    /** 这个桶是不是「一级分类下没细分的部分」 */
    fun isUnrefined(id: Long): Boolean = CategoryTree.isUnrefined(catById, id)

    fun rank(type: TxnType): List<ReportCat> =
        counted.filter { it.type == type }
            .groupBy { topIdOf(it.categoryId) }
            .map { (id, ts) ->
                ReportCat(
                    name = if (id == 0L) "未分类" else displayName(id),
                    cents = ts.sumOf { caliber.cents(it) },
                    count = ts.size,
                    id = id
                )
            }
            .sortedByDescending { it.cents }

    fun rankSub(type: TxnType): List<ReportCat> =
        counted.filter { it.type == type }
            .groupBy { subIdOf(it.categoryId) }
            .map { (id, ts) ->
                ReportCat(
                    name = if (id == 0L) "未分类" else displayName(id),
                    cents = ts.sumOf { caliber.cents(it) },
                    count = ts.size,
                    id = id,
                    unrefined = isUnrefined(id)
                )
            }
            .sortedByDescending { it.cents }

    /**
     * 通用维度排行（§5.3）：一笔账单可以落到多个键上（标签是一对多），
     * 所以用 `flatMap` 展开而不是 `groupBy`。键的第二个值是「下钻用的真实 id」，
     * 标签 / 商家没有 id，用 0，下钻靠名字。
     */
    fun rankBy(type: TxnType, keysOf: (Txn) -> List<Pair<String, Long>>): List<ReportCat> =
        counted.filter { it.type == type }
            .flatMap { t -> keysOf(t).map { (name, id) -> Triple(name, id, caliber.cents(t)) } }
            .groupBy { it.first }
            .map { (name, rows) ->
                ReportCat(
                    name = name,
                    cents = rows.sumOf { it.third },
                    count = rows.size,
                    id = rows.firstOrNull { it.second != 0L }?.second ?: 0L
                )
            }
            .sortedByDescending { it.cents }

    val tagKeys = { t: Txn ->
        tagMap[t.id].orEmpty().filter { it.isNotBlank() }.map { it to 0L }
    }
    /**
     * v2.53.0：账户名带「（已删除）」标记。
     *
     * [accs] 现在含回收站里的账户（软删，名字还在），所以大部分情况能取到真名；
     * 万一 id 真的悬空（老数据/手工改库），才落回「已删除账户」。
     * 以前这里一律 `?: "未知账户"`，几个已删账户会被 groupBy 并成同一个桶。
     */
    fun accountNameOf(id: Long): String =
        accs.firstOrNull { it.id == id }?.let {
            if (it.deletedAt > 0L) it.name + "（已删除）" else it.name
        } ?: "已删除账户"
    val accKeys = { t: Txn ->
        listOf(accountNameOf(t.accountId) to t.accountId)
    }
    val merchantKeys = { t: Txn ->
        listOf(t.merchant.trim().ifBlank { "未填商家" } to 0L)
    }

    // v2.86.0：桶一律按 **id** 聚合，名字只用于显示。
    // 以前以名字为 key —— 两个不同分类同名就会并成一个桶，图例金额是两者之和、
    // 点进去却只筛其中一个 id。
    val grouped = mutableMapOf<Long, Long>()
    counted.filter { it.type == flowType }.forEach { t ->
        // v2.86.0：桶与排行同一套 id 映射（大类上卷一级 / 明细合并「未细分」），
        // 否则环形图的图例金额和点进去的合计又会各说一套。
        val bucketId = when (catMode) {
            0 -> topIdOf(t.categoryId)
            1 -> subIdOf(t.categoryId)
            else -> t.accountId
        }
        grouped[bucketId] = (grouped[bucketId] ?: 0L) + caliber.cents(t)
    }
    val entries = grouped.entries.sortedByDescending { it.value }
    // v2.56.0：截断口径对齐厘米（`ReportScreenKt.DonutChartSection`）
    // —— 最多 8 段 = **Top7 + 其他**。以前是 Top5，原因是怕图例太长；
    // 但 Top5 会把第 6、7 名（往往正是「想看看有没有异常」的那几类）糊进「其他」里。
    // 调色板正好 8 色，不会出现相邻同色。
    val truncated = entries.size > DONUT_MAX_SLICES
    val shown: List<Pair<Long, Long>> = if (!truncated) {
        entries.map { it.key to it.value }
    } else {
        val head = DONUT_MAX_SLICES - 1
        entries.take(head).map { it.key to it.value } +
            (0L to entries.drop(head).sumOf { it.value })
    }
    fun bucketLabel(id: Long): String = if (catMode == 2) accountNameOf(id) else displayName(id)
    val slices = shown.mapIndexed { i, p ->
        val isOther = truncated && i == shown.lastIndex
        DonutSlice(
            label = if (isOther) "其他（${entries.size - (DONUT_MAX_SLICES - 1)} 类）" else bucketLabel(p.first),
            valueCents = p.second,
            color = Palette[i % Palette.size],
            // v2.86.1：「其他」是多类合并出来的，明细页没法用单个 id 表达 ——
            // 以前它和「未分类」共用 id = 0，点任一都被当成「全部账单」。
            // 现在「其他」用 -1（永远不可能命中真实分类）并标 drillable = false；
            // id = 0 留给「未分类」，点它下钻到未分类账单。
            id = if (isOther) -1L else p.first,
            drillable = !isOther
        )
    }
    val flowCents = if (flow == 1) income else expense
    val flowCount = counted.count { it.type == flowType }
    val avg = if (flowCents == 0L) 0L else (flowCents.toDouble() / period.dayCount).roundToLong()

    // ---------------- 趋势（窗口以这一期为基准） ----------------
    val (trendValues, trendLabels, trendTitle) = buildTrend(list, flowType, flowLabel, period, caliber)

    /**
     * v2.53.0 · 总览的「每日净消费趋势」（厘米同款）。
     *
     * 净消费 = 当日支出 − 当日收入。两条线用**同一个** buildTrend 分桶，
     * 所以点位与标签必然对齐，不会出现一条 30 个点、另一条 31 个点。
     */
    val (netTrend, netLabels) = buildNetTrend(list, period, caliber)

    // ---------------- 月度柱 / 月内累计 ----------------
    val months: List<ReportMonth> = if (period.kind == StatsPeriod.YEAR) {
        (1..12).map { m ->
            val s = DateFmt.toMillis(LocalDate.of(period.anchor.year, m, 1))
            val e = DateFmt.toMillis(LocalDate.of(period.anchor.year, m, 1).plusMonths(1))
            val sub = counted.filter { it.dateMillis in s until e }
            ReportMonth(
                label = "${m}月",
                incomeCents = sub.filter { it.type == TxnType.INCOME }.sumOf { caliber.cents(it) } +
                    sub.filter { it.type == TxnType.EXPENSE }.sumOf {
                        if (caliber.refundAsIncome) it.refundCents else 0L
                    },
                expenseCents = sub.filter { it.type == TxnType.EXPENSE }.sumOf { caliber.cents(it) },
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
        buildCumulativeSeries(list, startMs, endMs, nowMs, caliber)
    } else {
        CumulativeSeries(emptyList(), emptyList(), 0)
    }

    // ---------------- 环比：上一期 + 上月同期 ----------------
    val prev = period.prev
    val prevCounted = list.filter { it.dateMillis in prev.startMs until prev.endMs }
        .filter { Repository.countsInStats(it) }
    val prevRefundIncome = if (caliber.refundAsIncome) {
        prevCounted.filter { it.type == TxnType.EXPENSE }.sumOf { it.refundCents }
    } else 0L
    val prevIncome = prevCounted.filter { it.type == TxnType.INCOME }.sumOf { caliber.cents(it) } + prevRefundIncome
    val prevExpense = prevCounted.filter { it.type == TxnType.EXPENSE }.sumOf { caliber.cents(it) }

    val (prevSameIncome, prevSameExpense) = if (period.kind == StatsPeriod.MONTH && cum.dayCount > 0) {
        val prevFirst = period.start.minusMonths(1)
        val days = minOf(cum.dayCount, prevFirst.lengthOfMonth())
        val prevEnd = DateFmt.toMillis(prevFirst.withDayOfMonth(days).plusDays(1))
        // ⚠️ v2.75.1：这里以前写的是 `counted`，而 counted 已经被裁成本月
        // → 与上一月区间的交集恒为空 → 环比永远显示「上月同期无数据」。
        // 必须从 list（fetchRange 已含上一期）里切，并单独过一遍计数口径。
        val sub = list.filter { it.dateMillis in DateFmt.toMillis(prevFirst) until prevEnd }
            .filter { Repository.countsInStats(it) }
        val refund = if (caliber.refundAsIncome) {
            sub.filter { it.type == TxnType.EXPENSE }.sumOf { it.refundCents }
        } else 0L
        sub.filter { it.type == TxnType.INCOME }.sumOf { caliber.cents(it) } + refund to
            sub.filter { it.type == TxnType.EXPENSE }.sumOf { caliber.cents(it) }
    } else {
        0L to 0L
    }

    // ---------------- 极值 / 活跃度 / 预算 ----------------
    val maxExpense = counted.filter { it.type == TxnType.EXPENSE }
        .maxByOrNull { caliber.cents(it) }
    val activeDays = counted.map { DateFmt.dateOf(it.dateMillis) }.distinct().size
    val oneMonth = period.kind == StatsPeriod.MONTH
    val budgetUsed = if (oneMonth) {
        counted.filter { it.type == TxnType.EXPENSE && Repository.countsInBudget(it) }
            .sumOf { caliber.cents(it) }
    } else 0L

    // ---------------- 分类逐月（近 12 个月） ----------------
    val (trendMonths, catTrend) = buildCatTrend(list, cats, endMs, caliber)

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
        expenseSubCats = rankSub(TxnType.EXPENSE),
        incomeSubCats = rankSub(TxnType.INCOME),
        trendValues = trendValues,
        trendLabels = trendLabels,
        netTrendValues = netTrend,
        netTrendLabels = netLabels,
        trendTitle = trendTitle,
        months = months,
        cumIncome = cum.income,
        cumExpense = cum.expense,
        cumDayCount = cum.dayCount,
        prevIncomeCents = prevIncome,
        prevExpenseCents = prevExpense,
        prevSameIncomeCents = prevSameIncome,
        prevSameExpenseCents = prevSameExpense,
        maxExpenseCents = maxExpense?.let { caliber.cents(it) } ?: 0L,
        maxExpenseNote = maxExpense?.note.orEmpty(),
        activeDays = activeDays,
        budgetCents = if (oneMonth) monthlyBudgetCents else 0L,
        budgetUsedCents = budgetUsed,
        trendMonths = trendMonths,
        catTrend = catTrend,
        days = buildDayStats(inRange, period, caliber),
        tagCats = rankBy(TxnType.EXPENSE, tagKeys),
        tagIncomeCats = rankBy(TxnType.INCOME, tagKeys),
        accountCats = rankBy(TxnType.EXPENSE, accKeys),
        accountIncomeCats = rankBy(TxnType.INCOME, accKeys),
        merchantCats = rankBy(TxnType.EXPENSE, merchantKeys),
        merchantIncomeCats = rankBy(TxnType.INCOME, merchantKeys),
        taggedExpenseCents = taggedExpense,
        untaggedExpenseCents = untaggedExpense,
        refundCents = refundCents,
        discountCents = discountCents,
        feeCents = feeCents,
        refundCount = refundCount,
        refundAsIncome = caliber.refundAsIncome
    )
}

/** 趋势柱状图：按日 7 天 / 按周 4 周 / 按月 6 个月 / 按年 5 年 / 自定义（同月逐日，跨月逐月） */
private fun buildTrend(
    list: List<Txn>,
    flowType: TxnType,
    flowLabel: String,
    period: StatsPeriod,
    caliber: StatsCaliber = StatsCaliber()
): Triple<List<Long>, List<String>, String> {
    fun sumOf(dateRange: Pair<Long, Long>): Long =
        list.filter {
            Repository.countsInStats(it) && it.type == flowType &&
                it.dateMillis in dateRange.first until dateRange.second
        }.sumOf { caliber.cents(it) }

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
internal fun buildDayStats(
    list: List<Txn>,
    period: StatsPeriod,
    caliber: StatsCaliber = StatsCaliber()
): List<DayStat> {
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
                incomeCents = cur.incomeCents + caliber.cents(t),
                count = cur.count + 1
            )
            counts && t.type == TxnType.EXPENSE -> cur.copy(
                expenseCents = cur.expenseCents + caliber.cents(t),
                // 「退款计入收入」口径：退款不扣支出，改成当天的一笔收入。
                // 日历的日合计必须和 bundle 的合计一致，所以这里不能省。
                incomeCents = cur.incomeCents + (if (caliber.refundAsIncome) t.refundCents else 0L),
                count = cur.count + 1
            )
            // 互转 / 借贷 / 不计入收支的账单：只算「几笔」，不进收入支出
            else -> cur.copy(otherCount = cur.otherCount + 1, count = cur.count + 1)
        }
    }
    return arr
}

/**
 * v2.53.0 · 总览那条「每日净消费」的分桶。
 *
 * **不能复用 [buildTrend]**：那个函数按月给的是「近 6 个月」的月度桶（给月度柱图用的），
 * 拿它当「每日」会得到 6 个点、还标着「6月/7月…」。
 *
 * 规则按区间长度分：
 * - 2~62 天（一周 / 一个月 / 自定义的短区间）→ **按天**，标签 `M/D`；
 * - 更长（按年 / 跨月自定义）→ **按月**，标签 `M月`。
 */
private fun buildNetTrend(
    list: List<Txn>,
    period: StatsPeriod,
    caliber: StatsCaliber
): Pair<List<Long>, List<String>> {
    fun netOf(range: Pair<Long, Long>): Long {
        var expense = 0L
        var income = 0L
        list.filter {
            Repository.countsInStats(it) && it.dateMillis in range.first until range.second
        }.forEach { t ->
            val c = caliber.cents(t)
            when (t.type) {
                TxnType.EXPENSE -> expense += c
                TxnType.INCOME -> income += c
                else -> Unit
            }
        }
        return expense - income
    }
    return if (period.dayCount in 2..62) {
        val days = (0 until period.dayCount).map { period.start.plusDays(it.toLong()) }
        days.map { netOf(DateFmt.dayRange(it)) } to days.map { "${it.monthValue}/${it.dayOfMonth}" }
    } else {
        val months = generateSequence(period.start.withDayOfMonth(1)) { it.plusMonths(1) }
            .takeWhile { !it.isAfter(period.lastDay) }
            .toList()
        months.map { netOf(DateFmt.monthRange(it)) } to months.map { "${it.monthValue}月" }
    }
}
