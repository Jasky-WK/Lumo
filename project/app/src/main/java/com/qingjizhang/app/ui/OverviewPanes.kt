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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
    onOpenRecurring: () -> Unit,
    onOpenInsight: () -> Unit = {}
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
    val budgetUsed by vm.budgetUsedCents.collectAsStateWithLifecycle()
    val advCustomBudget by vm.advCustomBudget.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val catChart by vm.chartStyle.collectAsStateWithLifecycle()
    // v2.39.0 · §5.1：口径明细弹窗
    var showCaliber by remember { mutableStateOf(false) }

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
    // 厘米是 1000ms + 回弹曲线：数字末段会冲过目标再落回来，这一下就是「钱数出来了」
    val heroExpense by animateFloatAsState(
        targetValue = stats.expenseCents.toFloat(),
        animationSpec = motion.roll(),
        label = "heroExpense"
    )
    val footIncome by animateFloatAsState(
        targetValue = stats.incomeCents.toFloat(),
        animationSpec = motion.roll(),
        label = "footIncome"
    )
    val footBalance by animateFloatAsState(
        targetValue = stats.balanceCents.toFloat(),
        animationSpec = motion.roll(),
        label = "footBalance"
    )
    CardBox {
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
                cents = heroExpense.toLong(),
                color = Ink,
                fontSize = TypeScale.hero,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.sm))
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
                    cents = footIncome.toLong(),
                    color = Income,
                    sign = "+",
                    modifier = Modifier.weight(1f)
                ) { onDrillDown(TxnListSpecs.period(kind, anchor, 2, rangeStart = rangeStart, rangeEnd = rangeEnd)) }
                FootAmount(
                    label = "结余",
                    cents = footBalance.toLong(),
                    color = if (stats.balanceCents < 0) Expense else Primary,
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
                        .clip(RoundedCornerShape(Radius.sm))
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(148.dp)) {
                    SegSmall(listOf("支出", "收入"), flowMode) { vm.setFlowMode(it) }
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

    // v2.39.0 · §10 洞察 2.0。
    //
    // v2.44.0 · IA：**从 3 张卡压成 1 条**。
    // 原来这里铺开三条摘要 + 分隔线 + 「生成完整洞察」，占掉近半屏 ——
    // 和本页「看数」的主线（收支 → 构成）抢位置。现在只留最相关的一条，
    // 想看全部点右侧进全文页（同一个 [InsightScreen]，内容一样，只是不再占首页版面）。
    // 空区间也要保留一句「这段时间还没有记账」，否则用户以为功能坏了。
    val report by vm.insightReport.collectAsStateWithLifecycle()
    SectionTitle(
        "本期洞察",
        trailing = if (report.empty) "这段时间还没有数据" else "${report.periodLabel} · 自动生成"
    )
    CardBox {
        Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp)) {
            val first = report.summary.firstOrNull()
            if (first == null) {
                Text("这段时间还没有可分析的数据", fontSize = TypeScale.body, color = Sub)
            } else {
                InsightBriefRow(first, onDrill = { ev -> drillEvidence(ev) })
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 11.dp)
                        .height(1.dp)
                        .background(Line)
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.sm))
                        .clickable { onOpenInsight() }
                        .padding(top = 11.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "查看全部洞察",
                        fontSize = TypeScale.sub,
                        fontWeight = FontWeight.SemiBold,
                        color = Primary
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${report.items.size} 条 · 共四组",
                        fontSize = TypeScale.caption,
                        color = Muted2
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Rounded.ChevronRight,
                        null,
                        tint = Primary,
                        modifier = Modifier.size(16.dp)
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
@Composable
internal fun RankPane(
    vm: AppViewModel,
    onDrillDown: (TxnListSpec) -> Unit
) {
    val stats by vm.reportStats.collectAsStateWithLifecycle()
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rangeStart by vm.rangeStart.collectAsStateWithLifecycle()
    val rangeEnd by vm.rangeEnd.collectAsStateWithLifecycle()
    val dim by vm.rankDim.collectAsStateWithLifecycle()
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

    fun openTag(row: ReportCat, filter: Int) {
        onDrillDown(
            TxnListSpecs.tagInRange(
                kind = kind,
                anchor = anchor,
                name = row.name,
                filter = filter,
                rangeStart = rangeStart,
                rangeEnd = rangeEnd
            )
        )
    }

    fun openAccount(row: ReportCat, filter: Int) {
        onDrillDown(
            TxnListSpecs.account(
                kind = kind,
                anchor = anchor,
                accountId = row.id,
                name = row.name,
                amountText = "",
                rangeStart = rangeStart,
                rangeEnd = rangeEnd,
                filter = filter
            )
        )
    }

    fun openMerchant(row: ReportCat, filter: Int) {
        onDrillDown(
            TxnListSpecs.merchant(
                kind = kind,
                anchor = anchor,
                name = row.name,
                filter = filter,
                rangeStart = rangeStart,
                rangeEnd = rangeEnd
            )
        )
    }

    SegSmall(listOf("分类", "标签", "账户", "商家"), dim) { vm.setRankDim(it) }
    Spacer(Modifier.height(2.dp))

    when (dim) {
        1 -> {
            CatSection(
                title = "支出标签",
                trailing = if (bundle.tagCats.isEmpty()) null else "共 ${stats.count} 笔 · ${stats.ledgerName}",
                rows = bundle.tagCats,
                totalCents = stats.expenseCents,
                color = Expense,
                bubble = false,
                onToggleBubble = {},
                showStyleToggle = false,
                emptyText = "这段时间的支出还没打标签",
                onRowClick = { openTag(it, 1) }
            )
            if (bundle.tagIncomeCats.isNotEmpty()) {
                CatSection(
                    title = "收入标签",
                    trailing = null,
                    rows = bundle.tagIncomeCats,
                    totalCents = stats.incomeCents,
                    color = Income,
                    bubble = false,
                    onToggleBubble = {},
                    showStyleToggle = false,
                    onRowClick = { openTag(it, 2) }
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "一笔账单可以挂多个标签，所以各标签金额之和可能大于总支出",
                fontSize = TypeScale.caption,
                color = Muted2,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        2 -> {
            CatSection(
                title = "支出账户",
                trailing = "共 ${stats.count} 笔 · ${stats.ledgerName}",
                rows = bundle.accountCats,
                totalCents = stats.expenseCents,
                color = Expense,
                bubble = false,
                onToggleBubble = {},
                showStyleToggle = false,
                onRowClick = { openAccount(it, 1) }
            )
            if (bundle.accountIncomeCats.isNotEmpty()) {
                CatSection(
                    title = "收入账户",
                    trailing = null,
                    rows = bundle.accountIncomeCats,
                    totalCents = stats.incomeCents,
                    color = Income,
                    bubble = false,
                    onToggleBubble = {},
                    showStyleToggle = false,
                    onRowClick = { openAccount(it, 2) }
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "这里说的是「钱从哪个账户花出去」，互转与借贷不计入",
                fontSize = TypeScale.caption,
                color = Muted2,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        3 -> {
            CatSection(
                title = "支出商家",
                trailing = "共 ${stats.count} 笔 · ${stats.ledgerName}",
                rows = bundle.merchantCats,
                totalCents = stats.expenseCents,
                color = Expense,
                bubble = false,
                onToggleBubble = {},
                showStyleToggle = false,
                emptyText = "这段时间的支出还没填商家",
                onRowClick = { openMerchant(it, 1) }
            )
            if (bundle.merchantIncomeCats.isNotEmpty()) {
                CatSection(
                    title = "收入商家",
                    trailing = null,
                    rows = bundle.merchantIncomeCats,
                    totalCents = stats.incomeCents,
                    color = Income,
                    bubble = false,
                    onToggleBubble = {},
                    showStyleToggle = false,
                    onRowClick = { openMerchant(it, 2) }
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "商家是记一笔里「对方 / 店铺」那一栏，没填的归到「未填商家」",
                fontSize = TypeScale.caption,
                color = Muted2,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        else -> {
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
    }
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
                Text(
                    emptyText,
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
                    .clip(RoundedCornerShape(8.dp))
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
        shape = RoundedCornerShape(Radius.lg),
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
                        .clip(RoundedCornerShape(Radius.md))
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
                        .clip(RoundedCornerShape(Radius.sm))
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
            .clip(RoundedCornerShape(Radius.sm))
            .clickable { onClick() }
    ) {
        Text(label, fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.height(2.dp))
        Text(
            sign + Money.withSymbol(kotlin.math.abs(cents)),
            fontSize = TypeScale.body,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1
        )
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
@Composable
internal fun RankTopSection(vm: AppViewModel, onDrillDown: (TxnListSpec) -> Unit) {
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rangeStart by vm.rangeStart.collectAsStateWithLifecycle()
    val rangeEnd by vm.rangeEnd.collectAsStateWithLifecycle()
    val motion = LocalAppMotion.current
    var open by rememberSaveable { mutableStateOf(false) }

    val rows = bundle.expenseCats.take(6)
    if (rows.isEmpty()) return
    val total = bundle.expenseCents.coerceAtLeast(1L)
    val maxCents = rows.first().cents.coerceAtLeast(1L)

    SectionTitle("分类排行", trailing = "TOP ${rows.size} · 支出的前几名")
    CardBox {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            rows.forEach { row ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.sm))
                        .clickable {
                            onDrillDown(
                                TxnListSpecs.category(
                                    kind, anchor, row.id, row.name, "",
                                    rangeStart = rangeStart, rangeEnd = rangeEnd, filter = 1
                                )
                            )
                        }
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                row.name,
                                fontSize = TypeScale.body,
                                color = Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                "-" + Money.text(row.cents),
                                fontSize = TypeScale.body,
                                fontWeight = FontWeight.Bold,
                                color = Ink
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                String.format(
                                    java.util.Locale.CHINA, "%.0f%%",
                                    row.cents * 100.0 / total
                                ),
                                fontSize = TypeScale.caption,
                                color = Sub,
                                modifier = Modifier.width(34.dp),
                                textAlign = TextAlign.End
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        // 横条按「第一名 = 满格」归一，不按总额：
                        // 按总额归一的话第一名常常只有 20%，整排都成了短须，看不出差距
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(Radius.xs))
                                .background(Track)
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth((row.cents.toFloat() / maxCents).coerceIn(0.03f, 1f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(Radius.xs))
                                    .background(Expense.copy(alpha = 0.75f))
                            )
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(1.dp).background(Line))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.sm))
                    .clickable { open = !open }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("完整排行", fontSize = TypeScale.sub, fontWeight = FontWeight.SemiBold, color = Primary)
                Spacer(Modifier.weight(1f))
                Text(
                    "分类 · 标签 · 账户 · 商家",
                    fontSize = TypeScale.caption,
                    color = Muted2
                )
                val arrow by animateFloatAsState(
                    targetValue = if (open) 180f else 0f,
                    animationSpec = motion.rotate(),
                    label = "rankArrow"
                )
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Primary,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = arrow }
                )
            }
        }
    }
    if (open) {
        Spacer(Modifier.height(6.dp))
        RankPane(vm = vm, onDrillDown = onDrillDown)
    }
}

/**
 * 账户流入流出（v2.48.0 · 对标厘米记账「账户明细与流水」里的总流入 / 总流出）。
 *
 * 口径只说一件事：这段时间里，钱从哪个账户出去的、又进了哪个账户。
 * 数据取自同一个 [StatsBundle]（`accountCats` / `accountIncomeCats`），
 * 所以合计与顶部数字必然一致 —— 不另算一套。
 */
@Composable
internal fun AccountFlowSection(vm: AppViewModel, onDrillDown: (TxnListSpec) -> Unit) {
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rangeStart by vm.rangeStart.collectAsStateWithLifecycle()
    val rangeEnd by vm.rangeEnd.collectAsStateWithLifecycle()

    // 两个维度各自一份，按账户 id 合并成一行「流入 / 流出」
    data class Flow(val id: Long, val name: String, val out: Long, val inc: Long)
    val flows = remember(bundle) {
        val map = LinkedHashMap<Long, Flow>()
        bundle.accountCats.forEach {
            map[it.id] = Flow(it.id, it.name, it.cents, map[it.id]?.inc ?: 0L)
        }
        bundle.accountIncomeCats.forEach {
            map[it.id] = Flow(it.id, it.name, map[it.id]?.out ?: 0L, it.cents)
        }
        map.values.sortedByDescending { it.out + it.inc }
    }
    if (flows.isEmpty()) return
    val maxV = flows.maxOf { it.out + it.inc }.coerceAtLeast(1L)

    SectionTitle("账户流入流出", trailing = "共 ${flows.size} 个账户")
    CardBox {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row {
                Text(
                    "流入 +" + Money.withSymbol(bundle.incomeCents),
                    fontSize = TypeScale.sub,
                    fontWeight = FontWeight.Bold,
                    color = Income
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "流出 -" + Money.withSymbol(bundle.expenseCents),
                    fontSize = TypeScale.sub,
                    fontWeight = FontWeight.Bold,
                    color = Expense
                )
            }
            Spacer(Modifier.height(8.dp))
            flows.take(5).forEach { f ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.sm))
                        .clickable {
                            onDrillDown(
                                TxnListSpecs.account(
                                    kind, anchor, f.id, f.name, "",
                                    rangeStart = rangeStart, rangeEnd = rangeEnd, filter = 0
                                )
                            )
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        f.name,
                        fontSize = TypeScale.body,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(96.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    // 一条双向条：左段红（流出）、右段绿（流入），段长按该账户的流水规模。
                    // ⚠️ 两段必须放进 Row 分权重，直接叠两个 fillMaxWidth 会重叠成一条。
                    Box(
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(Radius.xs))
                            .background(Track)
                    ) {
                        Row(Modifier.fillMaxSize()) {
                            Box(
                                Modifier
                                    .weight(f.out.toFloat().coerceAtLeast(0.0001f))
                                    .fillMaxHeight()
                                    .background(Expense.copy(alpha = 0.8f))
                            )
                            Box(
                                Modifier
                                    .weight(f.inc.toFloat().coerceAtLeast(0.0001f))
                                    .fillMaxHeight()
                                    .background(Income.copy(alpha = 0.8f))
                            )
                            // 剩余空白（按最大账户归一后剩下的比例）
                            val rest = (maxV - f.out - f.inc).coerceAtLeast(0L)
                            if (rest > 0L) {
                                Box(Modifier.weight(rest.toFloat()).fillMaxHeight())
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        if (f.inc > 0L) {
                            Text(
                                "+" + Money.text(f.inc),
                                fontSize = TypeScale.caption,
                                color = Income,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (f.out > 0L) {
                            Text(
                                "-" + Money.text(f.out),
                                fontSize = TypeScale.caption,
                                color = Expense,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
