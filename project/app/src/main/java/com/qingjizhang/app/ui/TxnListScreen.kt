package com.qingjizhang.app.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.*
import com.qingjizhang.app.data.Direction
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.StatsCaliber
import com.qingjizhang.app.vm.TxnCategoryScope
import com.qingjizhang.app.vm.TxnListSpec
import com.qingjizhang.app.vm.buildScopeSummary
import com.qingjizhang.app.vm.deleteTxn
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 通用账单明细页：首页「更多明细」、总览的收支 / 分类 / 借贷下钻都用它。
 */
@Composable
fun TxnListScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenTxn: (Long) -> Unit
) {
    val spec by vm.txnListSpec.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()

    var filter by remember(spec) { mutableStateOf(spec.filter) }
    // N36：排序状态绑定到当前 spec（= 当前明细的筛选范围）。spec 一变就自动回到默认「时间最新优先」，
    // 所以从别的报表 / 别的下钻进来不会残留上一次的排序。
    var sort by remember(spec) { mutableStateOf(TxnSort.TIME_DESC) }
    var pendingDelete by remember { mutableStateOf<Txn?>(null) }
    var editing by remember { mutableStateOf<Txn?>(null) }
    // N28：长按账单进入多选
    val multi = remember { TxnMultiSelectState() }
    // F20：滚动状态提到变量，交给左滑行做「一开始滚动就自动收起」的宿主
    // v2.21.1：列表改窗口化——原来整页一个 Column + verticalScroll，几千笔时会把所有行
    // 一次性 compose 出来（首屏卡、内存随滚动增长）。LazyColumn 只挂可见行。
    val listState = rememberLazyListState()
    val swipe = rememberSwipeOpenState(listState.isScrollInProgress)
    // v2.95.0：「问一句」——本机自然语言查询（纯规则，不联网）
    var showQuery by remember { mutableStateOf(false) }

    val catById = remember(categories) { categories.associateBy { it.id } }
    // v2.53.0：含回收站账户，已删账户显示「名字（已删除）」而不是一句「已删除账户」
    val accById by vm.accountById.collectAsStateWithLifecycle()
    // N38：标签名（txnId -> 标签），列表副标题里展示
    val tagMap by vm.txnTagMap.collectAsStateWithLifecycle()

    // F20：切换筛选 / 排序 / 明细范围后，原先展开的那一行可能已经不在列表里了，
    // 统一收起，避免留下一个「点哪里都只会收起」的幽灵展开态。
    LaunchedEffect(spec, filter, sort) { swipe.close() }

    if (pendingDelete != null) {
        val t = pendingDelete!!
        TxnDeleteDialog(
            summary = DateFmt.isoDate(t.dateMillis) + " · " + Money.withSymbol(t.amountCents),
            onConfirm = { keep ->
                vm.deleteTxn(t, keepBalance = keep)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
    editing?.let { t ->
        AddEntrySheet(vm = vm, request = AddSheetRequest(editing = t), onDismiss = { editing = null })
    }

    // 时间范围 + 分类 + 账户 + 借贷 + 标签 过滤（F17：下钻必须带上被点对象的 id，不再落到「当期全部」）
    // v2.8.3：谓词抽成纯函数 matchesSpec，逻辑由 TxnListSpecFilterTest 单测守住
    // （曾经的 bug：通过条件写成 spec.categoryId != 0L，带分类 id 时恒真不过滤、
    //  不带分类 id 时反而只放行无分类/一级分类的账单，总览下钻的支出账单整段消失）
    //
    // ⚠️ v2.86.0：这里不再自己算数字。汇总（收入 / 支出 / 笔数 / 二级小计）统一走
    // `buildScopeSummary`，与下钻面板 `TxnPeekBody` 同一个函数 —— 两处各算一遍就会出现
    // 「面板 12 笔、点进整页变 9 笔」「小计加起来和大卡片差几百块」。
    // 注意 catById 也是 key：改完分类名 / 父子关系后必须重算过滤结果。
    // N20：不计入净资产的账户不参与统计口径 —— 金额与笔数按账户范围过滤，流水列表照常展示
    val statsExcluded by vm.statsExcludedAccountIds.collectAsStateWithLifecycle()
    val refundAsIncome by vm.refundAsIncome.collectAsStateWithLifecycle()
    val caliber = remember(refundAsIncome) { StatsCaliber(refundAsIncome) }
    val summary = remember(txns, spec, catById, tagMap, statsExcluded, caliber, filter) {
        buildScopeSummary(
            txns = txns,
            spec = spec,
            catById = catById,
            tagMap = tagMap,
            excludedAccountIds = statsExcluded,
            caliber = caliber,
            filter = filter
        )
    }
    val filtered = summary.rows
    val income = summary.incomeCents
    val expense = summary.expenseCents
    // 借贷页的汇总改成「待收回 / 待归还」，已扣除收回 / 还出的部分。
    // F16：借贷汇总独立于「不计入净资产」口径，所以用完整 scoped（与下面列出的流水同源），
    // 否则会出现「列表里有借贷、汇总却是 0」的矛盾
    val lendTotals = Repository.lendTotals(txns.filter {
        matchesSpec(it, spec, catById, tagMap) && it.type == TxnType.LEND_BORROW
    })
    val lendOut = lendTotals.first
    val lendIn = lendTotals.second
    // 列表里每行都要显示未结金额，这里一次性算好，避免逐行全表过滤
    val lendOutstanding = remember(txns) { Repository.outstandingMap(txns) }

    // 分类下钻时的二级分类小计（v2.86.0：与上面同一份汇总，金额走实计口径）
    val subSummary = summary.subRows

    val sorted = remember(filtered, sort) { sortTxns(filtered, sort) }
    // 时间排序保留按天分组：sorted 本身已按日期排好，groupBy 的首次出现顺序就是日期顺序，
    // 不必再排一次 key；金额排序按天分组没有意义（会退化成"每天各自排序"），直接平铺。
    val byDay = remember(sorted, sort) {
        if (sort.flat) emptyList<Pair<java.time.LocalDate, List<Txn>>>()
        else sorted.groupBy { DateFmt.dateOf(it.dateMillis) }.toList()
    }

    Box(Modifier.fillMaxSize()) {
    // v2.64.0：顶栏从「LazyColumn 的第一项」（跟着滚走）改成钉住的玻璃栏，内容从它下面穿过
    GlassPageScaffold(
        title = spec.title,
        onBack = onBack,
        actions = {
            // 放在明细页而不是首页：查询的结果本来就是「一批账单」，
            // 在这儿问完能直接点进某一条，动线最短
            GlassPillGroup {
                GlassPillItem(
                    Icons.Rounded.AutoAwesome,
                    { showQuery = true },
                    contentDescription = "问一句"
                )
            }
        }
    ) { chromeTop ->
    // 查询弹窗走 AppDialog（独立窗口），挂在 content 顶层即可，不参与列表布局
    if (showQuery) {
        QuerySheet(vm = vm, onOpenTxn = onOpenTxn, onDismiss = { showQuery = false })
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = chromeTop)
    ) {
        item(key = "head") {
        Column(Modifier.padding(horizontal = 14.dp)) {

            // 顶部摘要
            CardBox {
                Column(Modifier.padding(16.dp)) {
                    Text(spec.subtitle, fontSize = TypeScale.caption, color = Sub)
                    Spacer(Modifier.height(7.dp))
                    if (spec.lendOnly) {
                        AmountText(lendOut - lendIn, fontSize = TypeScale.hero, color = Ink)
                    } else {
                        AmountText(income - expense, fontSize = TypeScale.hero, color = Ink)
                    }
                    Spacer(Modifier.height(13.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                    Spacer(Modifier.height(12.dp))
                    Row {
                        if (spec.lendOnly) {
                            SummaryCell("待收回", Money.text(lendOut), Expense, Modifier.weight(1f))
                            SummaryCell("待归还", Money.text(lendIn), Income, Modifier.weight(1f))
                            SummaryCell("账单笔数", "${summary.count} 笔", Ink, Modifier.weight(1f))
                        } else {
                            SummaryCell("收入", "+" + Money.text(income), Income, Modifier.weight(1f))
                            SummaryCell("支出", "-" + Money.text(expense), Expense, Modifier.weight(1f))
                            SummaryCell("账单笔数", "${summary.count} 笔", Ink, Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // 筛选
            if (!spec.lendOnly) {
                // v2.71.0：换成底栏同款分段条（和钱包详情页那条长相一致）
                GlassSegBar(
                    items = listOf("全部", "支出", "收入", "互转"),
                    selected = filter.coerceIn(0, 3),
                    onSelect = { filter = it },
                    height = 38.dp,
                    fontSize = TypeScale.sub,
                    slot = FieldBg
                )
                Spacer(Modifier.height(8.dp))
            }

            // 二级分类小计
            if (subSummary.isNotEmpty()) {
                SectionTitle("二级分类小计", trailing = "共 ${subSummary.size} 项")
                CardBox {
                    Column {
                        subSummary.forEachIndexed { index, row ->
                            val p = if (expense > 0) row.cents * 100.0 / expense else 0.0
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .clip(ContShapes.of(Radius.xs))
                                        .background(catStyle(row.name).color)
                                )
                                Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(row.name, fontSize = TypeScale.body, color = Sub2)
                                    // v2.86.0：占位「无」并进它的一级分类后，标清楚这是「没细分」的部分
                                    if (row.unrefined) {
                                        Text("未细分", fontSize = TypeScale.caption, color = Muted2)
                                    }
                                }
                                Text("${row.count} 笔", fontSize = TypeScale.caption, color = Sub)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    String.format(java.util.Locale.CHINA, "%.1f%%", p),
                                    fontSize = TypeScale.caption,
                                    color = Sub,
                                    modifier = Modifier.width(42.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    Money.text(row.cents),
                                    fontSize = TypeScale.body,
                                    fontWeight = FontWeight.Bold,
                                    color = Ink
                                )
                            }
                            if (index != subSummary.lastIndex) RowDivider()
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            // N36：排序入口和列表标题同一行，按钮上直接显示当前排序状态
            // v2.64.0：标题改走 SubtitleTitle —— 设置里选的小标题样式（竖线/小标/衬线/胶囊）
            // 以前在账单列表这一页不生效，整页只有这一处标题长得和别处不同
            SubtitleTitle(
                text = "全部账单",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 7.dp),
                trailing = { TxnSortChip(current = sort, onPick = { sort = it }) }
            )
            // 金额排序的状态标识：说明已经改成平铺、且是跨天比较
            if (sort.flat) {
                Text(
                    "按金额排序 · 跨天比较，已取消按天分组",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                )
            }
            if (filtered.isEmpty()) {
                CardBox {
                    // v2.73.0：卡内空态统一走 InlineEmpty（原来是手写的 44dp Icon + 一行字）
                    InlineEmpty(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "这个条件下还没有账单",
                        hint = "换个筛选条件，或从首页点「＋」记一笔"
                    )
                }
            }
        }
        }
        // N36：排序只作用在当前筛选结果 filtered 上（不碰 vm.txns / 全局数据）。
        // 排序与分组在 LazyColumn 外面算好（remember），窗口化后行会随滚动反复进出组合，
        // 不能每行都重排一遍（N16）。
        if (sort.flat) {
            items(sorted, key = { it.id }) { t ->
                DetailTxnRow(
                    t = t,
                    modifier = Modifier.padding(horizontal = 14.dp),
                    multi = multi,
                    swipe = swipe,
                    catById = catById,
                    accById = accById,
                    lendOutstanding = lendOutstanding,
                    tagMap = tagMap,
                    onOpenTxn = onOpenTxn,
                    onEdit = { editing = it },
                    onDelete = { pendingDelete = it }
                )
            }
        } else {
            byDay.forEach { (day, list) ->
                item(key = "day-" + day.toString()) {
                    Box(Modifier.padding(horizontal = 14.dp)) {
                        DayHeader(day, list, statsExcluded)
                    }
                }
                items(list, key = { it.id }) { t ->
                    DetailTxnRow(
                        t = t,
                        modifier = Modifier.padding(horizontal = 14.dp),
                        multi = multi,
                        swipe = swipe,
                        catById = catById,
                        accById = accById,
                        lendOutstanding = lendOutstanding,
                        tagMap = tagMap,
                        onOpenTxn = onOpenTxn,
                        onEdit = { editing = it },
                        onDelete = { pendingDelete = it }
                    )
                }
            }
        }
        // 多选栏浮在底部，列表末尾留出高度，否则最后几行会被挡住
        item(key = "bottom") { Spacer(Modifier.height(if (multi.active) 190.dp else 30.dp)) }
    }
    }
        // N28：多选操作栏 + 批量弹窗（未进入多选时不渲染）
        TxnBatchHost(
            vm = vm,
            state = multi,
            allTxns = filtered,
            modifier = Modifier.align(Alignment.BottomCenter),
            // N55：借贷明细列表多选时提供「批量收回」
            lendMode = spec.lendOnly
        )
    }
}

/**
 * 明细页的一行账单：时间排序（按天分组）与金额排序（平铺）共用同一份渲染，
 * 保证两种排序下的行样式、长按多选、左滑行为完全一致。
 */
@Composable
private fun DetailTxnRow(
    t: Txn,
    multi: TxnMultiSelectState,
    swipe: SwipeOpenState,
    catById: Map<Long, Category>,
    accById: Map<Long, Account>,
    lendOutstanding: Map<Long, Long>,
    tagMap: Map<Long, List<String>>,
    onOpenTxn: (Long) -> Unit,
    onEdit: (Txn) -> Unit,
    onDelete: (Txn) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.padding(bottom = 6.dp)) {
        TxnSelectableRow(
            state = multi,
            id = t.id,
            onTap = { onOpenTxn(t.id) },
            onLongPress = { multi.start(t.id) },
            onEdit = { onEdit(t) },
            onDelete = { onDelete(t) },
            // F20：左滑展开状态由本页统一托管（滚动 / 点别处 / 滑开别的行都会自动收起）
            swipeState = swipe
        ) {
            TxnRowContent(
                title = txnTitle(t, catById),
                subtitle = txnSubtitle(t, accById, tagMap[t.id].orEmpty()) +
                    (if (t.type == TxnType.LEND_BORROW)
                        " · " + lendStatusText(lendOutstanding[t.id] ?: 0L, t)
                    else ""),
                amountCents = displayAmount(t),
                amountColor = amountColor(t),
                bottomRight = txnBottomRight(t, accById),
                tag = txnTag(t),
                badge = { TxnBadge(t, catById) }
            )
        }
    }
}

@Composable
private fun SummaryCell(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = TypeScale.body, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 供总览页构造下钻规格 */
object TxnListSpecs {
    /** N54：某个标签下的全部账单（时间不限，按标签聚合） */
    fun tag(name: String): TxnListSpec = TxnListSpec(
        title = "标签 · $name",
        subtitle = "含「$name」标签的全部账单，可继续按时间 / 排序查看",
        tagName = name
    )

    /**
     * v2.82.0：**不限时间**的全部账单（首页「更多明细」用）。
     *
     * 以前首页那个入口走的是 [month]，可它旁边写的是 `共 N 笔`，而 N 是
     * `vm.txnCount`（整本账的总笔数）—— 数字是全量、列表只有本月，
     * 用户点进去找不到上个月那几笔，还会以为账单丢了。
     * 现在首页进来就是全量；本月想看哪个月，用页面里的类型筛选和日期分组。
     */
    fun all(): TxnListSpec = TxnListSpec(
        title = "全部账单",
        subtitle = "全部时间 · 收入 / 支出 / 互转 / 借贷，可切类型与排序",
        filter = 0,
        monthStart = 0L,
        monthEnd = Long.MAX_VALUE
    )

    fun month(filter: Int, label: String): TxnListSpec {
        val now = java.time.LocalDate.now()
        val start = now.withDayOfMonth(1)
        return TxnListSpec(
            title = "本月账单",
            subtitle = DateFmt.isoDate(DateFmt.toMillis(start)) + " ~ " + DateFmt.isoDate(System.currentTimeMillis()) + " · " + label,
            filter = filter,
            monthStart = DateFmt.monthRange(now).first,
            monthEnd = DateFmt.monthRange(now).second
        )
    }

    /**
     * v2.31.0：下钻区间统一走 [StatsPeriod]。
     * 这里是「这段时间」的第四份实现——以前 kind == 3 时 rs / re 传 null 会静默落到「整年」，
     * 总览的自定义区间点进去就是一年，和页面上的数字对不上。
     */
    private fun periodOf(
        kind: Int,
        anchor: java.time.LocalDate,
        rs: java.time.LocalDate? = null,
        re: java.time.LocalDate? = null
    ): com.qingjizhang.app.data.StatsPeriod = com.qingjizhang.app.data.StatsPeriod.of(
        kind = kind,
        anchor = anchor,
        rangeStart = rs ?: anchor,
        rangeEnd = re ?: anchor
    )

    /** 总览当前选中的 日 / 月 / 年 / 自定义区间 对应的时间范围 */
    private fun rangeOf(
        kind: Int,
        anchor: java.time.LocalDate,
        rs: java.time.LocalDate? = null,
        re: java.time.LocalDate? = null
    ): Pair<Long, Long> = if (kind == 3 && (rs == null || re == null)) {
        // 自定义区间缺参数时按「当月」处理，绝不退化成整年
        DateFmt.monthRange(anchor)
    } else {
        periodOf(kind, anchor, rs, re).millisRange
    }

    private fun rangeLabel(
        kind: Int,
        anchor: java.time.LocalDate,
        rs: java.time.LocalDate? = null,
        re: java.time.LocalDate? = null
    ): String {
        val (s, e) = rangeOf(kind, anchor, rs, re)
        return DateFmt.isoDate(s) + " ~ " + DateFmt.isoDate(e - 1)
    }

    /** 区间标题：自定义区间显示 "2026-01-01 ~ 2026-03-31"，其余沿用 日/月/年 文案 */
    private fun labelOf(
        kind: Int,
        anchor: java.time.LocalDate,
        rs: java.time.LocalDate? = null,
        re: java.time.LocalDate? = null
    ): String = if (kind == 3 && (rs == null || re == null)) DateFmt.periodLabel(1, anchor)
    else periodOf(kind, anchor, rs, re).label

    /**
     * 总览下钻：跟随总览当前选中的 日 / 月 / 年（或自定义区间），不再固定成"系统当前月"。
     * 总览切到 2026-03，下钻就是 2026-03；切到 2025 年，下钻就是 2025 全年。
     */
    fun period(
        kind: Int,
        anchor: java.time.LocalDate,
        filter: Int,
        title: String? = null,
        rangeStart: java.time.LocalDate? = null,
        rangeEnd: java.time.LocalDate? = null
    ): TxnListSpec {
        val (s, e) = rangeOf(kind, anchor, rangeStart, rangeEnd)
        val label = labelOf(kind, anchor, rangeStart, rangeEnd)
        return TxnListSpec(
            title = title ?: "$label 账单",
            subtitle = rangeLabel(kind, anchor, rangeStart, rangeEnd) + " · 总览下钻",
            filter = filter,
            monthStart = s,
            monthEnd = e
        )
    }

    /**
     * 分类下钻（F17）：按分类 id 精确过滤，一级分类会连它下面的二级分类账单一起显示。
     * [filter] 跟随图表口径（1 支出 / 2 收入），否则收入分类点进去会空。
     */
    fun category(
        kind: Int,
        anchor: java.time.LocalDate,
        categoryId: Long,
        name: String,
        amountText: String,
        rangeStart: java.time.LocalDate? = null,
        rangeEnd: java.time.LocalDate? = null,
        filter: Int = 1,
        /** v2.86.1：true = 只这一级「没细分」的部分（排行里那一行标着「未细分」） */
        unrefined: Boolean = false
    ): TxnListSpec {
        val (s, e) = rangeOf(kind, anchor, rangeStart, rangeEnd)
        return TxnListSpec(
            title = "$name · 明细" + if (unrefined) "（未细分）" else "",
            subtitle = labelOf(kind, anchor, rangeStart, rangeEnd) + " · " +
                rangeLabel(kind, anchor, rangeStart, rangeEnd) +
                (if (amountText.isBlank()) "" else " · $amountText"),
            filter = filter,
            categoryId = categoryId,
            categoryName = name,
            categoryScope = if (unrefined) TxnCategoryScope.UNREFINED else TxnCategoryScope.TREE,
            monthStart = s,
            monthEnd = e
        )
    }

    /**
     * v2.86.1：未分类下钻。
     *
     * 以前排行里点「未分类」走 [category]（id = 0 + 名字「未分类」），谓词里 0 被当成
     * 「没有分类条件」、名字又永远对不上 —— 点进去要么是全部账单、要么是空列表。
     * 这里显式带上 [TxnCategoryScope.UNCATEGORIZED]。
     */
    fun uncategorized(
        kind: Int,
        anchor: java.time.LocalDate,
        amountText: String,
        rangeStart: java.time.LocalDate? = null,
        rangeEnd: java.time.LocalDate? = null,
        filter: Int = 1
    ): TxnListSpec {
        val (s, e) = rangeOf(kind, anchor, rangeStart, rangeEnd)
        return TxnListSpec(
            title = "未分类 · 明细",
            subtitle = labelOf(kind, anchor, rangeStart, rangeEnd) + " · " +
                rangeLabel(kind, anchor, rangeStart, rangeEnd) +
                (if (amountText.isBlank()) "" else " · $amountText"),
            filter = filter,
            categoryId = 0L,
            categoryName = "",
            categoryScope = TxnCategoryScope.UNCATEGORIZED,
            monthStart = s,
            monthEnd = e
        )
    }

    /** 账户下钻（F17）：按账户 id 精确过滤，只显示该账户的账单 */
    fun account(
        kind: Int,
        anchor: java.time.LocalDate,
        accountId: Long,
        name: String,
        amountText: String,
        rangeStart: java.time.LocalDate? = null,
        rangeEnd: java.time.LocalDate? = null,
        filter: Int = 1
    ): TxnListSpec {
        val (s, e) = rangeOf(kind, anchor, rangeStart, rangeEnd)
        return TxnListSpec(
            title = "$name · 明细",
            subtitle = labelOf(kind, anchor, rangeStart, rangeEnd) + " · " +
                rangeLabel(kind, anchor, rangeStart, rangeEnd) + " · 账户" +
                (if (amountText.isBlank()) "" else " · $amountText"),
            filter = filter,
            accountId = accountId,
            monthStart = s,
            monthEnd = e
        )
    }

    /**
     * v2.39.0：标签维度下钻 —— 跟随总览当前区间（老的 [tag] 不带时间，用于搜索与设置页的「全部账单」）。
     */
    fun tagInRange(
        kind: Int,
        anchor: java.time.LocalDate,
        name: String,
        filter: Int = 1,
        rangeStart: java.time.LocalDate? = null,
        rangeEnd: java.time.LocalDate? = null
    ): TxnListSpec {
        val (s, e) = rangeOf(kind, anchor, rangeStart, rangeEnd)
        return TxnListSpec(
            title = "标签 · $name",
            subtitle = labelOf(kind, anchor, rangeStart, rangeEnd) + " · " +
                rangeLabel(kind, anchor, rangeStart, rangeEnd) + " · 标签",
            filter = filter,
            tagName = name,
            monthStart = s,
            monthEnd = e
        )
    }

    /** v2.39.0：商家维度下钻 —— 同样跟随总览当前区间 */
    fun merchant(
        kind: Int,
        anchor: java.time.LocalDate,
        name: String,
        filter: Int = 1,
        rangeStart: java.time.LocalDate? = null,
        rangeEnd: java.time.LocalDate? = null
    ): TxnListSpec {
        val (s, e) = rangeOf(kind, anchor, rangeStart, rangeEnd)
        return TxnListSpec(
            title = "商家 · $name",
            subtitle = labelOf(kind, anchor, rangeStart, rangeEnd) + " · " +
                rangeLabel(kind, anchor, rangeStart, rangeEnd) + " · 商家",
            filter = filter,
            merchantName = name,
            monthStart = s,
            monthEnd = e
        )
    }

    /** 借贷明细：同样跟随总览当前周期 */
    fun lend(        kind: Int,
        anchor: java.time.LocalDate,
        rangeStart: java.time.LocalDate? = null,
        rangeEnd: java.time.LocalDate? = null
    ): TxnListSpec {
        val (s, e) = rangeOf(kind, anchor, rangeStart, rangeEnd)
        return TxnListSpec(
            title = "借贷明细",
            subtitle = labelOf(kind, anchor, rangeStart, rangeEnd) + " · 待收回 = 借出未收回、待归还 = 借入未还；点某笔可记收回 / 还款",
            filter = 0,
            lendOnly = true,
            monthStart = s,
            monthEnd = e
        )
    }

    /**
     * v2.44.0 · IA：**不限区间的借贷明细**。
     *
     * 借贷从账户页的「往来款」卡进来。那张卡显示的是「此刻还有多少钱在外面」——
     * 一个跨年的存量概念，没有「本月/今年」可言。所以这里把区间放开到全量，
     * 不能用 [lend]（它绑死了总览当前选中的区间，切到「本月」就只剩本月借出的）。
     */
    fun lendAll(): TxnListSpec = TxnListSpec(
        title = "借贷明细",
        subtitle = "全部时间 · 待收回 = 借出未收回、待归还 = 借入未还；点某笔可记收回 / 还款",
        filter = 0,
        lendOnly = true,
        monthStart = 0L,
        monthEnd = Long.MAX_VALUE
    )

    /** 某一天的全部账单（收支日历点日期进来） */
    fun day(date: java.time.LocalDate): TxnListSpec {
        val week = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[date.dayOfWeek.value - 1]
        return TxnListSpec(
            title = DateFmt.isoDate(DateFmt.toMillis(date)) + " 账单",
            subtitle = "$week · 当天的收入 / 支出 / 互转 / 借贷",
            filter = 0,
            monthStart = DateFmt.toMillis(date),
            monthEnd = DateFmt.toMillis(date.plusDays(1))
        )
    }
}

/**
 * 下钻规格的过滤谓词（v2.8.3 从明细页内联逻辑抽出，便于单测）。
 *
 * 时间范围 + 分类（id 精确 / 一级连二级 / 分类名兜底）+ 账户 + 借贷 + 标签。
 *
 * ⚠️ 曾经的 bug（v2.8.2 及以前）：分类通过条件写成 `spec.categoryId != 0L || ...`，
 * 导致「带了分类 id 的下钻恒真不过滤」+「不带分类 id 的下钻反而只放行
 * 无分类或一级分类的账单」——总览预算 / 支出分类 / 逐月支出的下钻里，
 * 挂在二级分类下的支出账单整段消失（只剩互转）。改成下面的三段式：
 * 没带分类条件 → 全放行；带了 id → 按 id（含子类）；只带了名 → 按名兜底。
 */
internal fun matchesSpec(
    t: Txn,
    spec: TxnListSpec,
    catById: Map<Long, Category>,
    tagMap: Map<Long, List<String>>
): Boolean {
    val inRange = t.dateMillis >= spec.monthStart && t.dateMillis < spec.monthEnd
    if (!inRange) return false
    // v2.86.1：「未分类 / 未细分」下钻不再是「没带分类条件」。
    // 以前 categoryId = 0 一律当成「不过滤」，而 0 正好也是未分类桶的 id ——
    // 点「未分类」看到的是全部账单；点「未细分」（带一级 id）又把它所有二级都带上了。
    val specialScope = spec.categoryScope != TxnCategoryScope.TREE
    val noCategoryFilter = spec.categoryId == 0L && spec.categoryName.isEmpty() && !specialScope
    val byId = when (spec.categoryScope) {
        // 未分类：没有分类，或者分类已经被删（悬空 id）
        TxnCategoryScope.UNCATEGORIZED -> t.categoryId == 0L || !catById.containsKey(t.categoryId)
        // 未细分：与排行 / 小计同一个桶判定（一级直挂 + 占位「无」合并）
        TxnCategoryScope.UNREFINED ->
            CategoryTree.subId(catById, t.categoryId) == spec.categoryId
        else -> spec.categoryId != 0L &&
            (t.categoryId == spec.categoryId || catById[t.categoryId]?.parentId == spec.categoryId)
    }
    // 按名字兜底只在默认范围生效：未分类 / 未细分的名字是拼出来的（「未分类」「餐饮」），
    // 拿它去比对分类名永远匹配不上，只会把结果筛空
    val byName = !specialScope && spec.categoryName.isNotEmpty() &&
        (catById[t.categoryId]?.parentId?.takeIf { it != 0L }
            ?.let { catById[it]?.name } ?: catById[t.categoryId]?.name) == spec.categoryName
    if (!(noCategoryFilter || byId || byName)) return false
    if (spec.accountId != 0L && t.accountId != spec.accountId) return false
    if (spec.lendOnly && t.type != TxnType.LEND_BORROW) return false
    if (spec.tagName.isNotEmpty() && tagMap[t.id]?.contains(spec.tagName) != true) return false
    // v2.39.0：商家维度下钻。「未填商家」这个桶单独处理 —— 它代表 merchant 为空那批
    if (spec.merchantName.isNotEmpty()) {
        if (spec.merchantName == "未填商家") {
            if (t.merchant.isNotBlank()) return false
        } else if (!t.merchant.equals(spec.merchantName, ignoreCase = true)) {
            return false
        }
    }
    return true
}
