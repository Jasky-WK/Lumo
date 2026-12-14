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
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.animate
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.qingjizhang.app.vm.InsightEvidence
import com.qingjizhang.app.vm.InsightGroup
import com.qingjizhang.app.vm.InsightItem
import com.qingjizhang.app.vm.StatsBundle
import com.qingjizhang.app.vm.TxnListSpec
import com.qingjizhang.app.vm.openTxnList
import com.qingjizhang.app.vm.setCatMode
import com.qingjizhang.app.vm.setFlowMode
import com.qingjizhang.app.vm.toast
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong
import com.qingjizhang.app.ui.theme.ContShapes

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
    onOpenRecurring: () -> Unit
) {
    val stats by vm.periodStats.collectAsStateWithLifecycle()
    // v2.39.0 · §5.1：口径透明化要的原始值（退款 / 优惠 / 手续费）只在 bundle 里
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rangeStart by vm.rangeStart.collectAsStateWithLifecycle()
    val rangeEnd by vm.rangeEnd.collectAsStateWithLifecycle()
    val catMode by vm.catMode.collectAsStateWithLifecycle()
    // 图表口径（F15）：0 支出 / 1 收入。下钻的 filter 也要跟着它走（F17），所以提到最外层
    val flowMode by vm.flowMode.collectAsStateWithLifecycle()
    val ledger by vm.currentLedger.collectAsStateWithLifecycle()
    val budgetUsed by vm.overviewBudgetUsedCents.collectAsStateWithLifecycle()
    val advCustomBudget by vm.advCustomBudget.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val catChart by vm.chartStyle.collectAsStateWithLifecycle()
    // v2.39.0 · §5.1：口径明细弹窗
    var showCaliber by remember { mutableStateOf(false) }

    /**
     * 点图例下钻（F17）：直接用切片带的真实 id 过滤明细 ——
     * 分类 id（大类 / 小类都适用）或账户 id，不再按名字反查（名字反查只认一级分类，
     * 小类与账户会匹配不到，落到「当期全部账单」）。
     * 口径 filter 跟随当前图表口径（1 支出 / 2 收入），否则收入分类点进去会是空的。
     *
     * v2.86.1：`id = 0` 现在明确是「未分类」（以前它和「其他」共用 0，点谁都跳成全部账单）；
     * 「其他」是多个分类合并出来的，没有单一 id 可筛，点了给一句说明而不是误导性地跳页。
     */
    fun drillSlice(slice: DonutSlice) {
        val amountText = "¥" + Money.text(slice.valueCents)
        val filter = if (flowMode == 1) 2 else 1
        when {
            !slice.drillable -> vm.toast("「${slice.label}」是多类合并，请在排行里按类查看")
            slice.isAccount -> onDrillDown(
                TxnListSpecs.account(
                    kind, anchor, slice.id, slice.label, amountText, rangeStart, rangeEnd, filter
                )
            )
            slice.id == 0L -> onDrillDown(
                TxnListSpecs.uncategorized(
                    kind, anchor, amountText, rangeStart, rangeEnd, filter
                )
            )
            else -> onDrillDown(
                TxnListSpecs.category(
                    kind, anchor, slice.id, slice.label, amountText, rangeStart, rangeEnd, filter
                )
            )
        }
    }

    /**
     * v2.39.0 · §10：洞察条目的下钻。凭据只带原始信息（类型 / id / 名字），
     * 在这里翻译成 [TxnListSpec] —— 这样洞察引擎不用依赖 UI 包。
     */
    fun drillEvidence(ev: InsightEvidence) {
        when (ev.kind) {
            1 -> onDrillDown(
                TxnListSpecs.category(
                    kind, anchor, ev.id, ev.name, "",
                    rangeStart = rangeStart, rangeEnd = rangeEnd,
                    filter = if (ev.filter == 0) 1 else ev.filter
                )
            )
            2 -> onDrillDown(
                TxnListSpecs.tagInRange(
                    kind, anchor, ev.name,
                    filter = if (ev.filter == 0) 1 else ev.filter,
                    rangeStart = rangeStart, rangeEnd = rangeEnd
                )
            )
            3 -> onDrillDown(
                TxnListSpecs.account(
                    kind, anchor, ev.id, ev.name, "",
                    rangeStart = rangeStart, rangeEnd = rangeEnd,
                    filter = if (ev.filter == 0) 1 else ev.filter
                )
            )
            4 -> onDrillDown(
                TxnListSpecs.merchant(
                    kind, anchor, ev.name,
                    filter = if (ev.filter == 0) 1 else ev.filter,
                    rangeStart = rangeStart, rangeEnd = rangeEnd
                )
            )
            else -> onDrillDown(
                TxnListSpecs.period(
                    kind, anchor, ev.filter,
                    title = "本期明细",
                    rangeStart = rangeStart, rangeEnd = rangeEnd
                )
            )
        }
    }

    // 数字带（v2.7.1）：把原来的「收支对比卡 + 本月预算卡」压成一条，
    // 内容一个不少（三格数字都能点进明细、预算进度与设置入口都在），但只占一行的高度。
    //
    // v2.48.0 · 对标厘米记账重做：**一个主角 + 两个脚注**。
    // 以前三个金额等宽并排、都是 17sp，扫一眼分不出主次；这台页十次有九次是问
    // 「这段时间花了多少」，所以把支出做成整块卡的主角（hero 字号 + 滚动落定），
    // 收入与结余压成下面一行小字。点哪块都仍然进对应明细，功能没少。
    val budget = ledger?.monthlyBudgetCents ?: 0L
    val motion = LocalAppMotion.current
    CardBox {
        val animatedExpense = rememberRollingCents(stats.expenseCents, motion)
        val animatedIncome = rememberRollingCents(stats.incomeCents, motion)
        val animatedBalance = rememberRollingCents(stats.balanceCents, motion)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("支出", fontSize = TypeScale.sub, color = Sub)
                Spacer(Modifier.width(6.dp))
                Text(
                    "共 ${stats.txnCount} 笔",
                    fontSize = TypeScale.caption,
                    color = Muted2
                )
                Spacer(Modifier.weight(1f))
                Text("点数字看明细 ›", fontSize = TypeScale.caption, color = Primary)
            }
            Spacer(Modifier.height(2.dp))
            AmountText(
                cents = animatedExpense,
                color = Ink,
                fontSize = TypeScale.hero,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ContShapes.of(Radius.sm))
                    .clickable {
                        onDrillDown(
                            TxnListSpecs.period(
                                kind, anchor, 1,
                                rangeStart = rangeStart,
                                rangeEnd = rangeEnd
                            )
                        )
                    }
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FootAmount(
                    label = "收入",
                    cents = animatedIncome,
                    color = Income,
                    sign = "+",
                    modifier = Modifier.weight(1f)
                ) { onDrillDown(TxnListSpecs.period(kind, anchor, 2, rangeStart = rangeStart, rangeEnd = rangeEnd)) }
                FootAmount(
                    label = "结余",
                    cents = animatedBalance,
                    color = if (animatedBalance < 0) Expense else Primary,
                    sign = "",
                    modifier = Modifier.weight(1f)
                ) { onDrillDown(TxnListSpecs.period(kind, anchor, 0, rangeStart = rangeStart, rangeEnd = rangeEnd)) }
            }
            // v2.39.0 · §5.1 口径透明化：把三个「调整项」摊开写一行。
            // 意义是「数字对不上时用户能自己找到原因」，不是装饰。
            if (bundle.refundCents > 0L || bundle.discountCents > 0L || bundle.feeCents > 0L) {
                Spacer(Modifier.height(7.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(ContShapes.of(Radius.sm))
                        .clickable { showCaliber = true }
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        caliberSummary(bundle),
                        fontSize = TypeScale.caption,
                        color = Muted2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text("怎么算的", fontSize = TypeScale.caption, color = Primary)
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
                        .clip(ContShapes.of(Radius.xs))
                        .background(Track)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((pct / 100f).coerceIn(0.01f, 1f))
                            .fillMaxHeight()
                            .clip(ContShapes.of(Radius.xs))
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

    // ---------------- 资金流向（v2.48.0 · 对标厘米「资金去向分布 / 资金来源分布」）----------------
    //
    // 以前这里是两块：「统计口径」一张卡（两个大按钮）＋「支出分类」另一张卡。
    // 同一个动作被拆成两步，还多占一块版面。厘米把「支出 / 收入」放在分布卡的第一行 ——
    // 它是这张图的**条件**，不是独立功能。现在合成一张：第一行切口径，第二行切维度与图形。
    // 标题也跟着口径走：支出叫「资金去向」、收入叫「资金来源」（就是厘米的原词）。
    SectionTitle(
        if (flowMode == 1) "资金来源" else "资金去向",
        trailing = "${stats.flowLabel} · 点分类看明细 ›"
    )
    CardBox {
        Column(Modifier.padding(14.dp)) {
            // v2.71.0：这两条从 `SegSmall` 换成 [GlassSegBar]（底栏同款玻璃 + 会滑的珠子 +
            // 拖拽惯性拉伸）。卡片是白底，槽色必须传 FieldBg —— 不传的话玻璃白膜和白卡
            // 差不到几个色阶，整条会读成「什么都没有」。
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(148.dp)) {
                    GlassSegBar(
                        items = listOf("支出", "收入"),
                        selected = flowMode,
                        onSelect = { vm.setFlowMode(it) },
                        height = 32.dp,
                        fontSize = TypeScale.sub,
                        slot = FieldBg
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "共 " + Money.withSymbol(stats.flowCents),
                    fontSize = TypeScale.caption,
                    color = Sub
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // v2.15.20：改用两个 30dp 图标按钮。
                // 文字胶囊太宽，和三个中文标签的分段控件挤在一行时会把控件压扁、自己也被裁掉
                // v2.53.0：去掉「账户」这一档 —— 账户有独立页签（含净额与双色条），
                // 三个维度挤在这里既挤又重复。老版本存下来的 catMode = 2 在这里回收成「大类」。
                if (catMode > 1) {
                    LaunchedEffect(Unit) { vm.setCatMode(0) }
                }
                GlassSegBar(
                    items = listOf("大类", "小类"),
                    selected = catMode.coerceIn(0, 1),
                    onSelect = { vm.setCatMode(it) },
                    modifier = Modifier.weight(1f),
                    height = 32.dp,
                    fontSize = TypeScale.sub,
                    slot = FieldBg
                )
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

    // v2.39.0 · §5.1：数字带的「怎么算的」弹窗
    if (showCaliber) CaliberDetailDialog(bundle) { showCaliber = false }

    // ⚠️ v2.44.0 · IA：「资产与借贷」与「应收应付」两块已整体搬到账户页（AccountsScreen 的往来款卡）。
    //
    // 原因是**时点数据不能挂在区间页里**：这两块展示的是「此刻」的挂账余额，
    // 而本页顶部有区间条 —— 用户切到「上个月」，上面所有数字都跟着变，唯独这两块不变。
    // 那不是排版问题，是让人误以为这两块也是「上个月的数据」。
    // 账户页本来就是「此刻有多少钱」，往来款跟着它才讲得通。
}


/**
 * v2.32.0：总览页「排行」视图段 —— 原来的报表页分类表格。
 *
 * v2.39.0 · §5.3：补上「标签 / 账户 / 商家」三个维度。**口径全部来自同一个 [StatsBundle]**，
 * 四个维度的合计与页面顶部数字对齐；区别只在于「一笔账单归到哪个键上」：
 * 分类是一对一，标签是一对多（一笔挂两个标签就分别计两次），账户与商家是一对一。
 */
internal fun unfinishedMonthIndex(year: Int, today: LocalDate): Int? =
    if (year == today.year) today.monthValue - 1 else null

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
                        .clip(ContShapes.of(Radius.xs))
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
                    Modifier.padding(horizontal = 12.dp),
                    // v2.95.0：当前年视图下，最后那个月还没过完 —— 用斜纹标「还在涨」
                    forecastIndex = unfinishedMonthIndex(anchor.year, LocalDate.now()),
                    // 尾随 lambda 只能填最后一个参数，这里必须显式命名
                    onBarClick = { idx: Int ->
                        // v2.10.0：点某个月 → 该月账单明细（月份下标从 0 开始，+1 即月份）
                        onDrillDown(
                            TxnListSpecs.period(
                                kind = 1,
                                anchor = LocalDate.of(anchor.year, idx + 1, 1),
                                filter = 0,
                                title = "${idx + 1}月账单"
                            )
                        )
                    }
                )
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
                                .clip(ContShapes.of(Radius.md))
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
                        .clip(ContShapes.of(Radius.sm))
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
    onRowClick: (ReportCat) -> Unit,
    /** 标签 / 账户 / 商家三个维度只有表格形态，不显示气泡切换按钮 */
    showStyleToggle: Boolean = true,
    emptyText: String = "这段时间没有记录"
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(title, fontSize = TypeScale.section, fontWeight = FontWeight.Bold, color = Ink)
            if (trailing != null && rows.isNotEmpty()) {
                Text(trailing, fontSize = TypeScale.caption, color = Muted2, maxLines = 1)
            }
        }
        if (rows.isNotEmpty()) {
            Spacer(Modifier.weight(1f))
            if (showStyleToggle) {
                ChartIcon(Icons.Rounded.TableRows, !bubble, "表格") { if (bubble) onToggleBubble() }
                Spacer(Modifier.width(6.dp))
                ChartIcon(Icons.Rounded.BubbleChart, bubble, "气泡") { if (!bubble) onToggleBubble() }
            }
        }
    }
    if (bubble) {
        CardBox {
            if (rows.isEmpty()) {
                // v2.73.0：卡内空态统一走 InlineEmpty（表格形态仍保留表头下的一行字）
                InlineEmpty(Icons.Rounded.PieChart, emptyText)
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
        CatTable(rows, totalCents, color, onRowClick, emptyText)
    }
}

/** 分类表格：表头（分类 / 笔数 / 金额 / 占比）+ 数据行，点整行进明细 */
@Composable
private fun CatTable(
    rows: List<ReportCat>,
    totalCents: Long,
    color: Color,
    onRowClick: (ReportCat) -> Unit,
    emptyText: String = "这段时间没有记录"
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
                    emptyText,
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
                    .clip(ContShapes.of(8.dp))
                    .clickable { onAction() }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}

// ---------------- v2.39.0 · §5.1 口径透明化 ----------------

/**
 * 数字带下面那行小字：把「记账金额」和「统计金额」之间的三个调整项摊开。
 *
 * 用户看到支出比预期少一点时，第一反应是「App 算错了」。这一行就是答案，
 * 而且点开还有完整公式 —— 与其解释一百遍，不如让数字自己交代。
 */
internal fun caliberSummary(b: StatsBundle): String {
    val parts = mutableListOf<String>()
    if (b.refundCents > 0L) {
        parts += if (b.refundAsIncome) {
            "退款计入收入 " + Money.withSymbol(b.refundCents)
        } else {
            "退款冲减 " + Money.withSymbol(b.refundCents)
        }
    }
    if (b.discountCents > 0L) parts += "优惠 " + Money.withSymbol(b.discountCents)
    if (b.feeCents > 0L) parts += "手续费 " + Money.withSymbol(b.feeCents)
    return if (parts.isEmpty()) "" else "含 " + parts.joinToString(" · ")
}

/**
 * 口径明细弹窗：三类调整项的金额 + 笔数 + 当前公式。
 *
 * 只做「解释」，不做「修改」—— 修改入口在设置里（退款口径开关），
 * 放在这里会让一个说明弹窗变成设置页，反而不好找。
 */
@Composable
internal fun CaliberDetailDialog(
    b: StatsBundle,
    onDismiss: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        shape = ContShapes.of(Radius.lg),
        title = {
            Text("这笔数怎么来的", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
        },
        text = {
            Column {
                Text(
                    b.period.label,
                    fontSize = TypeScale.caption,
                    color = Muted2
                )
                Spacer(Modifier.height(12.dp))
                CaliberRow("退款", b.refundCents, "${b.refundCount} 笔带退款")
                RowDivider()
                CaliberRow("优惠", b.discountCents, "满减 / 折扣")
                RowDivider()
                CaliberRow("手续费", b.feeCents, "提现 / 转账费用")
                Spacer(Modifier.height(14.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(ContShapes.of(Radius.md))
                        .background(FieldBgAlt)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        if (b.refundAsIncome) {
                            "支出 = 记账金额 − 优惠 + 手续费\n收入 = 记账收入 + 退款"
                        } else {
                            "支出 = 记账金额 − 退款 − 优惠 + 手续费"
                        },
                        fontSize = TypeScale.sub,
                        color = Ink,
                        lineHeight = 20.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "两种口径的结余相同，只是退款算在「少花」还是「多赚」。只影响统计，不影响账户余额。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        lineHeight = 17.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "当前口径：" + if (b.refundAsIncome) "退款计入收入" else "退款冲减支出（默认）" +
                        " · 可在「设置 → 数据与统计」里切换",
                    fontSize = TypeScale.caption,
                    color = Muted2
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("知道了", color = Primary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun CaliberRow(label: String, cents: Long, hint: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = TypeScale.body, color = Ink)
        Spacer(Modifier.width(8.dp))
        Text(hint, fontSize = TypeScale.caption, color = Muted2)
        Spacer(Modifier.weight(1f))
        Text(
            if (cents > 0L) Money.withSymbol(cents) else "—",
            fontSize = TypeScale.body,
            fontWeight = FontWeight.SemiBold,
            color = if (cents > 0L) Ink else Muted2
        )
    }
}

// ---------------- v2.39.0 · §10 洞察摘要行 ----------------

/** 摘要卡里的一行：图标 + 结论 + 依据 + 可选下钻。三段式，不是一句话了事。 */
@Composable
private fun InsightBriefRow(item: InsightItem, onDrill: (InsightEvidence) -> Unit) {
    val icon = when (item.group) {
        InsightGroup.STRUCTURE -> Icons.Rounded.DonutLarge
        InsightGroup.COMPARE -> Icons.Rounded.TrendingUp
        InsightGroup.RHYTHM -> Icons.Rounded.CalendarMonth
        InsightGroup.ACTION -> Icons.Rounded.Lightbulb
    }
    val tint = when (item.group) {
        InsightGroup.STRUCTURE -> Primary
        InsightGroup.COMPARE -> if (item.title.contains("少花") || item.title.contains("降")) Income else Expense
        InsightGroup.RHYTHM -> Sky
        InsightGroup.ACTION -> Orange
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        IconBadge(icon, tint, size = 30.dp, iconSize = 16.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                lineHeight = 20.sp
            )
            if (item.reason.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    item.reason,
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 17.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            item.evidence?.let { ev ->
                Spacer(Modifier.height(5.dp))
                Text(
                    "看明细 ›",
                    fontSize = TypeScale.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = Primary,
                    modifier = Modifier
                        .clip(ContShapes.of(Radius.sm))
                        .clickable { onDrill(ev) }
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                )
            }
        }
    }
}

/**
 * 金额主数字下方那一行「收入 / 结余」（v2.48.0）。
 *
 * 它们不再是并列的主数字，而是支出的脚注 —— 所以字更小、颜色更淡，
 * 但仍然各自可点进明细（功能不能因为「变次要」而消失）。
 */
@Composable
private fun FootAmount(
    label: String,
    cents: Long,
    color: Color,
    sign: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .clip(ContShapes.of(Radius.sm))
            .clickable { onClick() }
    ) {
        Text(label, fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.height(2.dp))
        Text(
            (if (cents < 0) "-" else sign) + Money.withSymbol(kotlin.math.abs(cents)),
            fontSize = TypeScale.body,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1
        )
    }
}

/**
 * 总览金额的滚动显示。
 *
 * 动画只插值 0..1 的进度，金额本身始终按「分」用 Long 计算，避免旧版
 * 直接把金额转成 Float 后在大金额上丢掉角分。进度曲线仍由 [AppMotion.roll]
 * 提供，因此标准/完整档保留旧版的数字滚动和末段回弹，关闭档直接落到最终值。
 */
@Composable
private fun rememberRollingCents(target: Long, motion: AppMotion): Long {
    var displayed by remember { mutableLongStateOf(if (motion.enabled) 0L else target) }
    LaunchedEffect(target, motion.level) {
        val start = displayed
        if (motion.enabled && start != target) {
            animate(0f, 1f, animationSpec = motion.roll()) { fraction, _ ->
                displayed = interpolateCents(start, target, fraction)
            }
        }
        displayed = target
    }
    return if (motion.enabled) displayed else target
}

internal fun interpolateCents(from: Long, target: Long, fraction: Float): Long {
    if (fraction <= 0f || from == target) return from
    if (fraction == 1f) return target
    val value = (from.toDouble() + (target.toDouble() - from.toDouble()) * fraction).roundToLong()
    return when {
        from >= 0L && target >= 0L -> value.coerceAtLeast(0L)
        from <= 0L && target <= 0L -> value.coerceAtMost(0L)
        else -> value
    }
}

/**
 * 分类排行 TOP 6（v2.48.0 · 对标厘米记账「支出分类排行」）。
 *
 * 厘米的总览里，分类不是只有一张环形图，下面还有一份带横条的排行 —— 
 * 环形答「占比大致怎么分」，横条答「具体是多少、谁第二」。
 * 我们以前把完整排行放在另一个视图段里，要切 tab 才看得到；
 * 现在前 6 名直接摊在本页，完整四维度（分类/标签/账户/商家）点一下才展开。
 */
