package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.ArApDirection
import com.qingjizhang.app.data.HouseInsight
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.ReportCat
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.TxnListSpec
import com.qingjizhang.app.vm.openTxnList
import com.qingjizhang.app.vm.setCatMode
import com.qingjizhang.app.vm.setFlowMode
import java.time.LocalDate
import java.time.ZoneId

/**
 * v2.32.0：总览页「概览」视图段。
 *
 * 这是原来 839 行总览页的主体，减去两样东西：
 * ① 趋势折线 → 搬到「趋势」段（那里才是看形状的地方，留在这里会和趋势段重复）；
 * ② 顶部的区间条与周期切换 → 提到容器，四个视图共用一条。
 */
@Composable
internal fun OverviewPane(
    vm: AppViewModel,
    onDrillDown: (TxnListSpec) -> Unit,
    onOpenArAp: () -> Unit,
    onOpenRecurring: () -> Unit
) {
    val stats by vm.periodStats.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rangeStart by vm.rangeStart.collectAsStateWithLifecycle()
    val rangeEnd by vm.rangeEnd.collectAsStateWithLifecycle()
    val catMode by vm.catMode.collectAsStateWithLifecycle()
    // 图表口径（F15）：0 支出 / 1 收入。下钻的 filter 也要跟着它走（F17），所以提到最外层
    val flowMode by vm.flowMode.collectAsStateWithLifecycle()
    val ledger by vm.currentLedger.collectAsStateWithLifecycle()
    val lend by vm.lendSummary.collectAsStateWithLifecycle()
    val budgetUsed by vm.budgetUsedCents.collectAsStateWithLifecycle()
    val advLend by vm.advLend.collectAsStateWithLifecycle()
    val advArAp by vm.advArAp.collectAsStateWithLifecycle()
    val advCustomBudget by vm.advCustomBudget.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val arAps by vm.arAps.collectAsStateWithLifecycle()
    val arPending = arAps.filter { it.direction == ArApDirection.RECEIVABLE }
    val apPending = arAps.filter { it.direction == ArApDirection.PAYABLE }
    val remainingOf: (List<com.qingjizhang.app.data.ArAp>) -> Long = { list ->
        list.sumOf { (it.amountCents - it.settledCents).coerceAtLeast(0L) }
    }
    val catChart by vm.chartStyle.collectAsStateWithLifecycle()

    /**
     * 点图例下钻（F17）：直接用切片带的真实 id 过滤明细 ——
     * 分类 id（大类 / 小类都适用）或账户 id，不再按名字反查（名字反查只认一级分类，
     * 小类与账户会匹配不到，落到「当期全部账单」）。合并出来的「其他」桶（id = 0）保持看全部。
     * 口径 filter 跟随当前图表口径（1 支出 / 2 收入），否则收入分类点进去会是空的。
     */
    fun drillSlice(slice: DonutSlice) {
        val amountText = "¥" + Money.text(slice.valueCents)
        val filter = if (flowMode == 1) 2 else 1
        when {
            slice.id == 0L -> onDrillDown(
                TxnListSpecs.period(
                    kind, anchor, filter,
                    title = "${slice.label} · 明细",
                    rangeStart = rangeStart,
                    rangeEnd = rangeEnd
                )
            )
            slice.isAccount -> onDrillDown(
                TxnListSpecs.account(
                    kind, anchor, slice.id, slice.label, amountText, rangeStart, rangeEnd, filter
                )
            )
            else -> onDrillDown(
                TxnListSpecs.category(
                    kind, anchor, slice.id, slice.label, amountText, rangeStart, rangeEnd, filter
                )
            )
        }
    }

    // 数字带（v2.7.1）：把原来的「收支对比卡 + 本月预算卡」压成一条，
    // 内容一个不少（三格数字都能点进明细、预算进度与设置入口都在），但只占一行的高度
    val budget = ledger?.monthlyBudgetCents ?: 0L
    CardBox {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth()) {
                listOf(
                    Triple("收入", stats.incomeCents, Income),
                    Triple("支出", stats.expenseCents, Expense),
                    Triple("结余", stats.balanceCents, Primary)
                ).forEachIndexed { i, (label, cents, color) ->
                    // v2.15.19：数字滚动，不再瞬间跳到新值
                    val shownCents by animateFloatAsState(
                        targetValue = cents.toFloat(),
                        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
                        label = "stat$i"
                    )
                    if (i > 0) Spacer(Modifier.width(8.dp))
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable {
                                onDrillDown(
                                    TxnListSpecs.period(
                                        kind, anchor,
                                        when (i) {
                                            0 -> 2
                                            1 -> 1
                                            else -> 0
                                        },
                                        rangeStart = rangeStart,
                                        rangeEnd = rangeEnd
                                    )
                                )
                            }
                    ) {
                        Text(label, fontSize = TypeScale.caption, color = Sub)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            Money.withSymbol(shownCents.toLong()),
                            fontSize = TypeScale.title,
                            fontWeight = FontWeight.Bold,
                            color = color,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (budget > 0L) {
                val pct = ((budgetUsed * 100) / budget).toInt()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDrillDown(
                                TxnListSpecs.period(
                                    kind, anchor, 1,
                                    title = "本月支出 · 明细",
                                    rangeStart = rangeStart,
                                    rangeEnd = rangeEnd
                                )
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "预算 " + pct + "% · 剩 " + Money.withSymbol((budget - budgetUsed).coerceAtLeast(0L)),
                        fontSize = TypeScale.caption,
                        color = Muted2
                    )
                    Spacer(Modifier.weight(1f))
                    Text("看本月支出 ›", fontSize = TypeScale.caption, color = Primary)
                }
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(Radius.xs))
                        .background(Track)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((pct / 100f).coerceIn(0.01f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(Radius.xs))
                            .background(if (budgetUsed > budget) Expense else Primary)
                    )
                }
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.setBudget(500000L) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("还没设预算，点这里快速设为 ¥5,000", fontSize = TypeScale.caption, color = Primary)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Rounded.KeyboardArrowRight, null, tint = Chevron, modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    // 统计口径（F15）：收入 / 支出，管住下面的分类图
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("统计口径", fontSize = TypeScale.body, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.weight(1f))
    }
    CardBox {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            listOf("支出" to 0, "收入" to 1).forEach { (label, mode) ->
                val on = flowMode == mode
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(Radius.md))
                        .clickable { vm.setFlowMode(mode) },
                    shape = RoundedCornerShape(Radius.md),
                    color = if (on) (if (mode == 1) Income else Expense) else FieldBg
                ) {
                    Text(
                        label,
                        modifier = Modifier.padding(vertical = 9.dp),
                        textAlign = TextAlign.Center,
                        fontSize = TypeScale.body,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        color = if (on) MaterialTheme.colorScheme.onPrimary else Sub2
                    )
                }
                if (mode == 0) Spacer(Modifier.width(8.dp))
            }
        }
    }

    // v2.15.0：本月洞察——周期识别 / 月度对比 / 预算预测。
    // 全部是统计与规则，不依赖任何模型；没有值得说的内容就整块不显示。
    val allTxns by vm.txns.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    val nameOf = remember(categories) { categories.associateBy({ it.id }, { it.name }) }
    val insight = remember(allTxns, rules, budgetUsed, ledger) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val monthStart = ms(today.withDayOfMonth(1))
        val nextMonth = ms(today.withDayOfMonth(1).plusMonths(1))
        val prevMonth = ms(today.withDayOfMonth(1).minusMonths(1))
        val cur = allTxns.filter { it.dateMillis >= monthStart && it.dateMillis < nextMonth }
        val prev = allTxns.filter { it.dateMillis >= prevMonth && it.dateMillis < monthStart }
        HouseInsights(
            recurring = HouseInsight.recurringCandidates(
                allTxns,
                rules.map { HouseInsight.signatureOfRule(it) }.toSet(),
                limit = 1
            ).firstOrNull(),
            compares = HouseInsight.monthCompare(cur, prev, limit = 2),
            forecast = HouseInsight.forecast(
                spentCents = budgetUsed,
                budgetCents = ledger?.monthlyBudgetCents ?: 0L,
                dayOfMonth = today.dayOfMonth,
                daysInMonth = today.lengthOfMonth()
            )
        )
    }
    if (insight.hasAny) {
        SectionTitle("本月洞察", trailing = "根据你的账单自动总结")
        CardBox {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                insight.recurring?.let { c ->
                    InsightRow(
                        icon = Icons.Rounded.Repeat,
                        tint = Primary,
                        text = "每月 " + c.dayOfMonth + " 号有一笔 " +
                            Money.withSymbol(c.amountCents) +
                            (nameOf[c.categoryId]?.let { "（$it）" } ?: "") +
                            "，已经出现 " + c.count + " 次",
                        action = "设为周期",
                        onAction = onOpenRecurring
                    )
                }
                insight.compares.forEach { c ->
                    val cat = nameOf[c.categoryId] ?: "某个分类"
                    val pctText = if (c.isNew) "本月新增" else Math.abs(c.percent).toString() + "%"
                    InsightRow(
                        icon = if (c.up) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                        tint = if (c.up) Expense else Income,
                        text = cat + (if (c.up) " 比上月多 " else " 比上月少 ") + pctText +
                            "（" + (if (c.up) "+" else "-") +
                            Money.withSymbol(Math.abs(c.deltaCents)) + "）"
                    )
                }
                insight.forecast?.let { f ->
                    InsightRow(
                        icon = Icons.Rounded.WarningAmber,
                        tint = Orange,
                        text = "按现在的节奏，本月会超支 " + Money.withSymbol(f.overspendCents) +
                            "（预计花 " + Money.withSymbol(f.projectedCents) + "）"
                    )
                }
            }
        }
    }

    // 分类占比（点图例 / 气泡下钻）
    SectionTitle("${stats.flowLabel}分类", trailing = "点分类看明细 ›")
    CardBox {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // v2.15.20：改用两个 30dp 图标按钮。
                // 文字胶囊太宽，和三个中文标签的分段控件挤在一行时会把控件压扁、自己也被裁掉
                SegSmall(
                    listOf("大类", "小类", "账户"),
                    catMode,
                    Modifier.weight(1f)
                ) { vm.setCatMode(it) }
                Spacer(Modifier.width(8.dp))
                ChartIcon(Icons.Rounded.DonutLarge, catChart == 0, "环形图") { vm.setChartStyle(0) }
                Spacer(Modifier.width(6.dp))
                ChartIcon(Icons.Rounded.BubbleChart, catChart == 1, "气泡图") { vm.setChartStyle(1) }
            }
            Spacer(Modifier.height(16.dp))
            if (stats.slices.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("这段时间没有${stats.flowLabel}记录", fontSize = TypeScale.body, color = Sub)
                }
            } else if (catChart == 1) {
                // v2.15.21：气泡模式不再显示右侧图例，整块长方形都给气泡（118dp 见方塞不下字）
                // v2.15.22：高度从 176 拉到 236 —— 用户允许切到气泡时卡片变高，
                //           这样最大的球直径能到 ~150dp，落下来的过程也更明显
                GravityBubbleChart(
                    slices = stats.slices,
                    height = 236.dp,
                    onSliceClick = { id ->
                        stats.slices.firstOrNull { it.id == id }?.let { drillSlice(it) }
                    }
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DonutChart(
                        slices = stats.slices,
                        totalCents = stats.flowCents,
                        centerLabel = "总${stats.flowLabel}"
                    )
                    Spacer(Modifier.width(16.dp))
                    LegendList(
                        stats.slices,
                        stats.flowCents,
                        Modifier.weight(1f),
                        onSliceClick = { drillSlice(it) }
                    )
                }
            }
        }
    }

    // 自定义预算（N30）：与月度预算并存；没有自定义预算时不显示、不占空间
    if (advCustomBudget) CustomBudgetOverview(vm)

    // 借贷汇总（点任意一格看明细）
    if (advLend) {
        SectionTitle("资产与借贷", trailing = "点任意一格看明细 ›")
        CardBox {
            Row(Modifier.padding(14.dp)) {
                LendCell("待收回", lend.first, Expense, Modifier.weight(1f)) {
                    onDrillDown(TxnListSpecs.lend(kind, anchor, rangeStart, rangeEnd))
                }
                Spacer(Modifier.width(10.dp))
                LendCell("待归还", lend.second, Income, Modifier.weight(1f)) {
                    onDrillDown(TxnListSpecs.lend(kind, anchor, rangeStart, rangeEnd))
                }
                Spacer(Modifier.width(10.dp))
                LendCell("净额", lend.first - lend.second, Primary, Modifier.weight(1f)) {
                    onDrillDown(TxnListSpecs.lend(kind, anchor, rangeStart, rangeEnd))
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            "待收回 = 借出未收回，待归还 = 借入未还；都不计入收支与预算",
            fontSize = TypeScale.caption,
            color = Muted2,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }

    // 应收应付总款表格（N44）：点表格进应收应付明细，结算后的账单才计入余额
    if (advArAp) {
        Spacer(Modifier.height(2.dp))
        CardBox(Modifier.clickable { onOpenArAp() }) {
            ArApTableRow("应收款（待收）", arPending.size, remainingOf(arPending), Income)
            RowDivider()
            ArApTableRow("应付款（待付）", apPending.size, remainingOf(apPending), Expense)
            RowDivider()
            ArApTableRow(
                "净额",
                null,
                remainingOf(arPending) - remainingOf(apPending),
                Ink
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            "应收应付只是备忘：不计入余额，收付后才生成账单",
            fontSize = TypeScale.caption,
            color = Muted2,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

/**
 * v2.32.0：总览页「排行」视图段 —— 原来的报表页分类表格。
 *
 * 只做「谁花得多」这一件事：分类 / 笔数 / 金额 / 占比 四列，点整行进该分类明细。
 * 标签 / 账户 / 商家 三个维度是后续版本的事（见总清单 §5），这版先把分类搬干净。
 */
@Composable
internal fun RankPane(
    vm: AppViewModel,
    onDrillDown: (TxnListSpec) -> Unit
) {
    val stats by vm.reportStats.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rangeStart by vm.rangeStart.collectAsStateWithLifecycle()
    val rangeEnd by vm.rangeEnd.collectAsStateWithLifecycle()
    // v2.21.1：分类块的呈现方式（0 表格 / 1 气泡），和概览的分类图开关分开存
    val reportCatStyle by vm.reportChartStyle.collectAsStateWithLifecycle()

    fun openCat(row: ReportCat) {
        onDrillDown(
            TxnListSpecs.category(
                kind = kind,
                anchor = anchor,
                categoryId = row.id,
                name = row.name,
                amountText = "",
                rangeStart = rangeStart,
                rangeEnd = rangeEnd
            )
        )
    }

    CatSection(
        title = "支出分类",
        trailing = "共 ${stats.count} 笔 · ${stats.ledgerName}",
        rows = stats.expenseCats,
        totalCents = stats.expenseCents,
        color = Expense,
        bubble = reportCatStyle == 1,
        onToggleBubble = { vm.setReportChartStyle(if (reportCatStyle == 1) 0 else 1) },
        onRowClick = { openCat(it) }
    )

    if (stats.incomeCats.isNotEmpty()) {
        CatSection(
            title = "收入分类",
            trailing = null,
            rows = stats.incomeCats,
            totalCents = stats.incomeCents,
            color = Income,
            bubble = reportCatStyle == 1,
            onToggleBubble = { vm.setReportChartStyle(if (reportCatStyle == 1) 0 else 1) },
            onRowClick = { openCat(it) }
        )
    }

    Spacer(Modifier.height(10.dp))
    Text(
        "占比按当前区间的合计计算；点任意一行看该分类的每一笔",
        fontSize = TypeScale.caption,
        color = Muted2,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

/**
 * v2.32.0：总览页「趋势」视图段 —— 原来报表页的四张图。
 *
 * 顺序按「先看形状，再看对比，最后看分类」：
 * 区间趋势折线 → 本月累计 → 环比 → 月度收支柱 → 分类逐月。
 * 前三张各自带区间条件，按日 / 自定义模式下只有第一张和最后一张会出现，不会留空块。
 */
@Composable
internal fun TrendPane(
    vm: AppViewModel,
    onDrillDown: (TxnListSpec) -> Unit
) {
    val stats by vm.periodStats.collectAsStateWithLifecycle()
    val report by vm.reportStats.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rangeStart by vm.rangeStart.collectAsStateWithLifecycle()
    val rangeEnd by vm.rangeEnd.collectAsStateWithLifecycle()
    val flowMode by vm.flowMode.collectAsStateWithLifecycle()
    var trendCatId by remember { mutableStateOf(0L) }

    // 区间趋势折线（原总览页那张）：下钻口径跟着当前图表口径走
    SectionTitle(stats.trendTitle, trailing = "点图表看明细 ›")
    CardBox(Modifier.clickable {
        onDrillDown(
            TxnListSpecs.period(
                kind, anchor, if (flowMode == 1) 2 else 1,
                title = stats.trendTitle + " · 明细",
                rangeStart = rangeStart,
                rangeEnd = rangeEnd
            )
        )
    }) {
        Column {
            TrendChart(stats.trendValues)
            XAxis(stats.trendLabels)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Line)
            )
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(RoundedCornerShape(Radius.xs))
                        .background(if (flowMode == 1) Income else Expense)
                )
                Spacer(Modifier.width(7.dp))
                Text(stats.legend, fontSize = TypeScale.caption, color = Sub2)
            }
        }
    }

    // v2.9.0：月内累计（只在「按月」有意义）
    if (kind == 1 && report.cumExpense.size >= 2) {
        SectionTitle(
            "本月累计",
            trailing = if (report.budgetCents > 0L) "预算线 " + Money.text(report.budgetCents) else "未设预算"
        )
        CardBox {
            Column(Modifier.padding(vertical = 10.dp)) {
                CumulativeChart(
                    cumIncome = report.cumIncome,
                    cumExpense = report.cumExpense,
                    budgetCents = report.budgetCents,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                XAxis(
                    listOf(
                        "1日",
                        "${(report.cumDayCount + 1) / 2}日",
                        "${report.cumDayCount}日"
                    )
                )
                TrendLegendDots()
            }
        }
    }

    if (kind == 1) {
        SectionTitle("环比", trailing = "对比上月同期")
        CardBox {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                CompareRow("支出", report.expenseCents, report.prevSameExpenseCents, Expense, upIsGood = false)
                Spacer(Modifier.height(10.dp))
                CompareRow("收入", report.incomeCents, report.prevSameIncomeCents, Income, upIsGood = true)
            }
        }
    }

    if (kind == 2 && report.months.size >= 2) {
        SectionTitle("月度收支", trailing = "收入 / 支出 · 点柱子看明细")
        CardBox {
            Column(Modifier.padding(vertical = 10.dp)) {
                MonthBars(
                    report.months,
                    Modifier.padding(horizontal = 12.dp)
                ) { idx ->
                    // v2.10.0：点某个月 → 该月账单明细（月份下标从 0 开始，+1 即月份）
                    vm.openTxnList(
                        TxnListSpecs.period(
                            kind = 1,
                            anchor = LocalDate.of(anchor.year, idx + 1, 1),
                            filter = 0,
                            title = "${idx + 1}月账单"
                        )
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(report.months.first().label, fontSize = TypeScale.caption, color = Sub)
                    Text(report.months.last().label, fontSize = TypeScale.caption, color = Sub)
                }
                TrendLegendDots()
            }
        }
    }

    // v2.9.0：分类逐月趋势（近 12 个月，与所选区间无关）
    if (report.expenseCats.isNotEmpty() && report.trendMonths.size == 12) {
        val rows = report.expenseCats.take(6)
        val selected = rows.firstOrNull { it.id == trendCatId } ?: rows.first()
        SectionTitle("分类逐月趋势", trailing = "近 12 个月 · 点分类切换")
        CardBox {
            Column(Modifier.padding(vertical = 10.dp)) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp)
                ) {
                    rows.forEach { row ->
                        val on = row.id == selected.id
                        Text(
                            row.name,
                            fontSize = TypeScale.sub,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            color = if (on) OnPrimary else Ink,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(RoundedCornerShape(Radius.md))
                                .background(if (on) Primary else FieldBg)
                                .clickable { trendCatId = row.id }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                TrendChart(
                    values = report.catTrend[selected.id] ?: List(12) { 0L },
                    lineColor = Expense,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                XAxis(
                    listOf(
                        report.trendMonths[0],
                        report.trendMonths[3],
                        report.trendMonths[6],
                        report.trendMonths[9],
                        report.trendMonths[11]
                    )
                )
                // v2.10.0：趋势只能看形状，点这里看「这个分类最近 12 个月」的每一笔
                Text(
                    "查看「${selected.name}」近 12 个月账单 ›",
                    fontSize = TypeScale.sub,
                    fontWeight = FontWeight.SemiBold,
                    color = Primary,
                    modifier = Modifier
                        .padding(start = 12.dp, top = 4.dp)
                        .clip(RoundedCornerShape(Radius.sm))
                        .clickable {
                            val end = LocalDate.now().withDayOfMonth(1).plusMonths(1)
                            val start = end.minusMonths(12)
                            vm.openTxnList(
                                TxnListSpec(
                                    title = "分类 · ${selected.name}",
                                    subtitle = DateFmt.isoDate(DateFmt.toMillis(start)) + " ~ " +
                                        DateFmt.isoDate(DateFmt.toMillis(end) - 1) + " · 含子分类",
                                    filter = 1,
                                    categoryId = selected.id,
                                    categoryName = selected.name,
                                    monthStart = DateFmt.toMillis(start),
                                    monthEnd = DateFmt.toMillis(end)
                                )
                            )
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
    }

    if (!(kind == 1) && !(kind == 2)) {
        Spacer(Modifier.height(8.dp))
        Text(
            "「本月累计」「环比」只在按月视图出现，「月度收支」只在按年视图出现",
            fontSize = TypeScale.caption,
            color = Muted2,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

// ---------------- 共用小组件 ----------------

/** 应收应付总款表格的一行：项目 + 笔数 + 金额（金额按待收 / 待付口径） */
@Composable
private fun ArApTableRow(
    label: String,
    count: Int?,
    cents: Long,
    color: Color
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = TypeScale.body, color = Ink)
        Spacer(Modifier.weight(1f))
        if (count != null) {
            Text("$count 笔", fontSize = TypeScale.sub, color = Sub2)
            Spacer(Modifier.width(12.dp))
        }
        Text(
            "¥" + Money.text(cents),
            fontSize = TypeScale.body,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun LendCell(
    label: String,
    cents: Long,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    Column(
        modifier
            .clip(RoundedCornerShape(Radius.md))
            .background(FieldBgAlt)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 12.dp)
    ) {
        Text(label, fontSize = TypeScale.caption, color = Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(5.dp))
        Text(
            "¥" + Money.text(cents),
            fontSize = TypeScale.title,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1
        )
    }
}

/**
 * v2.9.0 环比一行：本期金额 + 「较上月 ±x%」。
 * 支出的百分比上涨用红色（不好），收入上涨用绿色；反之反过来。
 */
@Composable
private fun CompareRow(
    label: String,
    current: Long,
    prev: Long,
    color: Color,
    upIsGood: Boolean
) {
    val delta = if (prev <= 0L) null else (current - prev) * 100.0 / prev
    val deltaColor = when {
        delta == null -> Muted2
        delta >= 0 -> if (upIsGood) Income else Expense
        else -> if (upIsGood) Expense else Income
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = TypeScale.body, color = Ink, modifier = Modifier.weight(1f))
        Text(
            Money.withSymbol(current),
            fontSize = TypeScale.title,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Spacer(Modifier.width(10.dp))
        Text(
            if (delta == null) "上月同期无数据"
            else {
                val sign = if (delta >= 0) "+" else "−"
                "较上月 $sign${Math.abs(delta).toInt()}%"
            },
            fontSize = TypeScale.caption,
            color = deltaColor,
            modifier = Modifier.width(92.dp),
            textAlign = TextAlign.End,
            maxLines = 1
        )
    }
}

/** 图表图例：收入 / 支出两个小圆点 */
@Composable
private fun TrendLegendDots() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf("收入" to Income, "支出" to Expense).forEach { (name, color) ->
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(4.dp))
            Text(name, fontSize = TypeScale.caption, color = Sub)
            Spacer(Modifier.width(10.dp))
        }
    }
}

/**
 * v2.21.1：分类块 = 标题（含「表格 / 气泡」切换）+ 表格或气泡。
 *
 * 为什么默认表格：排行视图是「看数字办事」（笔数、金额、占比都要能读），
 * 气泡图只能表达「谁大谁小」，所以它是可选视图，不抢默认位。
 * 两种视图共用同一个点击回调，下钻行为完全一致。
 */
@Composable
private fun CatSection(
    title: String,
    trailing: String?,
    rows: List<ReportCat>,
    totalCents: Long,
    color: Color,
    bubble: Boolean,
    onToggleBubble: () -> Unit,
    onRowClick: (ReportCat) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(title, fontSize = TypeScale.body, fontWeight = FontWeight.Bold, color = Ink)
            if (trailing != null && rows.isNotEmpty()) {
                Text(trailing, fontSize = TypeScale.caption, color = Muted2, maxLines = 1)
            }
        }
        if (rows.isNotEmpty()) {
            Spacer(Modifier.weight(1f))
            ChartIcon(Icons.Rounded.TableRows, !bubble, "表格") { if (bubble) onToggleBubble() }
            Spacer(Modifier.width(6.dp))
            ChartIcon(Icons.Rounded.BubbleChart, bubble, "气泡") { if (!bubble) onToggleBubble() }
        }
    }
    if (bubble) {
        CardBox {
            if (rows.isEmpty()) {
                Text(
                    "这段时间没有记录",
                    fontSize = TypeScale.sub,
                    color = Sub,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    textAlign = TextAlign.Center
                )
            } else {
                // 颜色按行序循环取调色板，和概览页的 DonutSlice 取色规则保持一致
                val slices = remember(rows) {
                    rows.mapIndexed { i, r ->
                        DonutSlice(
                            label = r.name,
                            valueCents = r.cents,
                            color = Palette[i % Palette.size],
                            id = r.id
                        )
                    }
                }
                GravityBubbleChart(
                    slices = slices,
                    height = 236.dp,
                    onSliceClick = { id -> rows.firstOrNull { it.id == id }?.let(onRowClick) }
                )
            }
        }
    } else {
        CatTable(rows, totalCents, color, onRowClick)
    }
}

/** 分类表格：表头（分类 / 笔数 / 金额 / 占比）+ 数据行，点整行进明细 */
@Composable
private fun CatTable(
    rows: List<ReportCat>,
    totalCents: Long,
    color: Color,
    onRowClick: (ReportCat) -> Unit
) {
    CardBox {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("分类", fontSize = TypeScale.caption, color = Muted2, modifier = Modifier.weight(1.6f))
                Text("笔数", fontSize = TypeScale.caption, color = Muted2, modifier = Modifier.weight(0.7f), textAlign = TextAlign.End)
                Text("金额", fontSize = TypeScale.caption, color = Muted2, modifier = Modifier.weight(1.1f), textAlign = TextAlign.End)
                Text("占比", fontSize = TypeScale.caption, color = Muted2, modifier = Modifier.weight(0.7f), textAlign = TextAlign.End)
            }
            RowDivider()
            if (rows.isEmpty()) {
                Text(
                    "这段时间没有记录",
                    fontSize = TypeScale.sub,
                    color = Sub,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    textAlign = TextAlign.Center
                )
            } else {
                rows.forEachIndexed { index, row ->
                    if (index > 0) RowDivider()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onRowClick(row) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(row.name, fontSize = TypeScale.body, color = Ink, maxLines = 1, modifier = Modifier.weight(1.6f), overflow = TextOverflow.Ellipsis)
                        Text(
                            "${row.count}",
                            fontSize = TypeScale.sub,
                            color = Sub,
                            modifier = Modifier.weight(0.7f),
                            textAlign = TextAlign.End
                        )
                        Text(
                            Money.text(row.cents),
                            fontSize = TypeScale.body,
                            color = color,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1.1f),
                            textAlign = TextAlign.End
                        )
                        Text(
                            if (totalCents <= 0L) "—" else ((row.cents * 100.0 / totalCents).toInt()).toString() + "%",
                            fontSize = TypeScale.sub,
                            color = Sub2,
                            modifier = Modifier.weight(0.7f),
                            textAlign = TextAlign.End
                        )
                    }
                }
            }
        }
    }
}

/** v2.15.0：洞察卡片的数据聚合（三项都是可选的，全空就不显示整块） */
private data class HouseInsights(
    val recurring: HouseInsight.RecurringCandidate?,
    val compares: List<HouseInsight.CategoryChange>,
    val forecast: HouseInsight.Forecast?
) {
    val hasAny: Boolean get() = recurring != null || compares.isNotEmpty() || forecast != null
}

/** 洞察卡片里的一行：图标 + 一句话 + 可选操作 */
@Composable
private fun InsightRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    text: String,
    action: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp).padding(top = 1.dp))
        Spacer(Modifier.width(9.dp))
        Text(
            text,
            fontSize = TypeScale.sub,
            color = Ink,
            lineHeight = 18.sp,
            modifier = Modifier.weight(1f)
        )
        if (action != null && onAction != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                action,
                fontSize = TypeScale.caption,
                color = Primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onAction() }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}
