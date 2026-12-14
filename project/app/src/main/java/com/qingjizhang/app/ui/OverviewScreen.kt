package com.qingjizhang.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.backdrops.layerBackdrop
import com.qingjizhang.app.data.StatsPeriod
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.TxnListSpec
import com.qingjizhang.app.vm.resetPeriod
import com.qingjizhang.app.vm.setCustomRange
import com.qingjizhang.app.vm.setOverviewView
import com.qingjizhang.app.vm.setPeriodKind
import com.qingjizhang.app.vm.shiftAnchorMonths
import com.qingjizhang.app.vm.shiftPeriod
import kotlinx.coroutines.launch
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 总览（v2.32.0 三合一，方案 B「一页多视图」）
 *
 * 以前「总览 / 报表 / 收支日历」是三个入口、三套时间选择器、各算一遍同一批账单。
 * 现在合成一页，**一个入口 + 一条区间 + 四个视角**：
 *
 * ```
 * 总览（底栏 Tab3）—— **只放「一段时间里的收支」**
 * ├─ 区间条   ‹ 2026 年 11 月 ›      （四个视图共用，切视图不重置）
 * ├─ 视图段   构成 · 日历 · 排行 · 趋势
 * ├─ 范围    按日（最近 7 天）/ 按周 / 按月 / 按年 / 自定义
 * ├─ 构成     金额 + 预算 · 分类图（环图 / 气泡）· 洞察一条
 * ├─ 日历     月历格子；按年时变成近一年热力图（同一种东西的两种密度）
 * ├─ 排行     分类 / 标签 / 账户 / 商家表格，点行进明细
 * └─ 趋势     区间折线 · 本月累计 · 环比 · 月度柱 · 分类逐月
 * ```
 *
 * v2.44.0 · IA 两条硬规矩（以后加东西先看这两条）：
 * 1. **本页只放会随区间变的数据。** 「资产与借贷」「应收应付」是时点数据，
 *    已搬到账户页的「往来款」卡 —— 挂在带区间条的页面上会让人以为它们也跟着变。
 * 2. **第一个视图叫「构成」不叫「概览」。** 页面本来就叫「总览」，
 *    「总览 → 概览」两个词几乎同义，用户每次都得想「我在哪个概览」。
 *
 * 这个文件只负责**容器**：顶栏、区间条、两个切换器、以及导出弹窗。
 * 三个内容视图在 [OverviewPanes]，日历视图在 [OverviewCalendarPane]，导出在 [OverviewExport]。
 */
@Composable
fun OverviewScreen(
    vm: AppViewModel,
    onDrillDown: (TxnListSpec) -> Unit,
    /** v2.40.0：下钻浮层里点某一笔 → 账单详情 */
    onOpenTxn: (Long) -> Unit = {},
    /** v2.15.0：洞察卡片里的「设为周期」跳转 */
    onOpenRecurring: () -> Unit = {},
    /** v2.39.0 · §10：进洞察全文页 */
    onOpenInsight: () -> Unit = {}
) {
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rangeStart by vm.rangeStart.collectAsStateWithLifecycle()
    val rangeEnd by vm.rangeEnd.collectAsStateWithLifecycle()
    // v2.48.0：收支日历从「一个视图段」变成本页最后一块**可折叠**内容（默认收起）
    var calendarOpen by rememberSaveable { mutableStateOf(false) }
    val motion = LocalAppMotion.current

    // 区间条文案：
    // - 按日 = 最近 7 天（决策 D3）。锚点就是今天时直接写「最近 7 天」，翻到过去就写日期范围；
    // - 按周（v2.40.0）：锚点在本周时写「本周」，否则写「M月D日 那周」；
    // - 自定义写首尾日期；
    // - 按月 / 按年沿用既有格式。
    val today = java.time.LocalDate.now()
    val thisMonday = StatsPeriod.mondayOf(today)
    val periodLabel = when {
        kind == StatsPeriod.CUSTOM -> DateFmt.isoRange(rangeStart, rangeEnd)
        kind == StatsPeriod.DAY && anchor == today -> "最近 7 天"
        kind == StatsPeriod.WEEK && StatsPeriod.mondayOf(anchor) == thisMonday -> "本周"
        else -> StatsPeriod.of(kind, anchor, rangeStart, rangeEnd).label
    }
    // 「回到当前」的文案跟着模式走：按日说今天、按周说本周、按月说本月、按年说今年
    val atNow = when (kind) {
        StatsPeriod.DAY -> anchor == today
        StatsPeriod.WEEK -> StatsPeriod.mondayOf(anchor) == thisMonday
        StatsPeriod.MONTH -> anchor.year == today.year && anchor.monthValue == today.monthValue
        StatsPeriod.YEAR -> anchor.year == today.year
        else -> false
    }
    val backLabel = when (kind) {
        StatsPeriod.DAY -> "回到今天"
        StatsPeriod.WEEK -> "回到本周"
        StatsPeriod.YEAR -> "回到今年"
        else -> "回到本月"
    }

    var showRange by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }

    /**
     * 下钻减重（v2.40.0 · §5.4）：**先在本页弹浮层，不整页跳走**。
     *
     * 以前点图例 / 表格行 / 洞察条目都是 `onDrillDown` 直接换页，用户看完那几笔
     * 想回到刚才那张图要按返回 + 重新滚回位置。现在浮层里给合计 + 前 20 笔，
     * 底部「查看全部 N 笔」才走原来的整页明细。
     *
     * 兜底：拿不到浮层宿主（预览 / 单测）或不在主窗口时，退回整页跳转，行为不变。
     */
    val overlay = LocalGlassOverlay.current
    val canPeek = overlay != null && inMainWindow()

    fun drill(spec: TxnListSpec) {
        if (!canPeek || overlay == null) {
            onDrillDown(spec)
            return
        }
        overlay.show("txnPeek", onDismiss = { }) {
            TxnPeekBody(
                vm = vm,
                spec = spec,
                onOpenTxn = { id ->
                    overlay.dismiss()
                    onOpenTxn(id)
                },
                onOpenFull = {
                    overlay.dismiss()
                    onDrillDown(spec)
                },
                onClose = { overlay.dismiss() }
            )
        }
    }

    // 离开总览页时收掉自己的浮层，别把面板留在别的页面上
    DisposableEffect(Unit) {
        onDispose { if (overlay?.isShowingKey("txnPeek") == true) overlay.dismiss() }
    }

    if (showRange) {
        RangePickerDialog(
            initialStart = rangeStart,
            initialEnd = rangeEnd,
            onDismiss = { showRange = false },
            onConfirm = { s, e ->
                vm.setCustomRange(s, e)
                showRange = false
            }
        )
    }
    if (showExport) {
        ExportDialog(vm = vm, onDismiss = { showExport = false })
    }

    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    /**
     * 翻页：日历展开着、而当前是「按日 / 按周」时，一次只挪 7 天 / 一周在月历上看不出变化，
     * 所以这时改成挪一个月（锚点月份 +delta，区间种类不变）。
     * 其余情况沿用统一的 [shiftPeriod]：按周 / 按月 / 按年 / 自定义各自翻各自的一页。
     */
    fun shift(delta: Int) {
        if (calendarOpen && (kind == StatsPeriod.DAY || kind == StatsPeriod.WEEK)) {
            vm.shiftAnchorMonths(delta)
        } else {
            vm.shiftPeriod(delta)
        }
    }

    // v2.53.0 · 六页签。切页签回到顶部，否则从「趋势」切到「总览」会停在半路
    var tabIndex by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    var showPeriodPicker by remember { mutableStateOf(false) }
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()

    // v2.55.0 · **内容层与顶栏层改成并列的两个兄弟**，顶栏里的玻璃才有真折射可采。
    //
    //   ① 内容层自己录一块 backdrop（只录滚动内容，**不含**顶栏/页签条）；
    //   ② 顶栏 + 页签条盖在内容上面，首屏内容靠 padding 让开它们，
    //      滚动之后内容画进那块留白 —— 也就是**从玻璃下面穿过**，
    //      有东西从底下过，blur + lens 才看得出来；否则背后永远是纯底色，玻璃跟白片没区别。
    //
    //   ⚠️ 千万不要把 `LocalBarGlassBackdrop` provide 到内容层所在的子树：
    //   那是「图层里的控件采自己所在图层」，RenderThread 在 native 层递归崩（v2.22.0）。
    val bgColor = Bg
    // v2.60.0：玻璃关掉 / 性能降档时返回 null —— 这层全屏离屏图层就不录了
    val pageBackdrop = rememberPageGlassBackdrop(bgColor)
    // 顶栏 + 页签条的实际高度，量出来给内容层让位（顶栏高度会随滚动 44↔40 变，不能写死）
    // v2.59.0：末尾多一段 [TopChromeFade] 透明渐隐带，所以初始值 = 104 + 20
    // v2.67.0：页面从屏幕顶起笔，chrome 含状态栏高度 —— 初始值直接算上它，
    // 否则第一帧内容会少让 32dp、被 onSizeChanged 修正时抖一下
    val statusInsets = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var chromeHeight by remember { mutableStateOf(statusInsets + 124.dp) }
    val density = LocalDensity.current

    Box(Modifier.fillMaxSize()) {
        // 顶栏固定不随内容滚动；长按标题回到顶部
        CompositionLocalProvider(LocalBarGlassBackdrop provides pageBackdrop) {
            Box(
                Modifier
                    .fillMaxWidth()
                    // zIndex 让这一层后绘制：声明顺序在内容之前，绘制顺序在内容之后
                    .zIndex(1f)
                    .onSizeChanged { chromeHeight = with(density) { it.height.toDp() } }
            ) {
            // v2.59.0：模糊带盖住**整条 chrome**（顶栏 + 页签条 + 渐隐带）。
            // 只盖顶栏那 56dp 的话，页签条后面那 48dp 内容一直是清晰的 ——
            // 页签一滚就有一行字从胶囊缝里清清楚楚地穿过去。
            Box(Modifier.matchParentSize().topBarBlur())
            Column(Modifier.fillMaxWidth()) {
        TopBar(
            title = "总览",
            // v2.44.0 · IA：抽屉删除，左侧不再有 ≡
            onTitleLongPress = { scope.launch { scrollState.animateScrollTo(0) } },
            // v2.53.0：区间条本身就是**选择器入口** —— 点中间的文字弹出
            // 「最近 7 天 / 按周 / 按月 / 按年 / 自定义」，不再单独占一行 SegSmall。
            // 厘米也只有一条「2026年11月」，换区间是点标题而不是再铺一排按钮。
            titleTrailing = {
                // v2.54.0：区间胶囊也换成液态玻璃 —— 和底栏、页签条、右上角同一族材质。
                // 32dp 是四条玻璃里最矮的一条：区间一个月只改一两次，靠高度差把重要性压下去。
                Row(
                    Modifier
                        // v2.74.0：32 → 36dp。左右两颗翻页箭头原来只有 26dp 的点击区，
                        // 撑满条高是这里不破坏「最矮一条玻璃」层级的最大尺寸。
                        .height(36.dp)
                        .barGlass(height = 36.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClickLabel = "上一个区间") { shift(-1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.ChevronLeft,
                            contentDescription = "上一个区间",
                            tint = Sub2,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Row(
                        Modifier
                            .clip(ContShapes.of(Radius.sm))
                            .clickable { showPeriodPicker = true }
                            .padding(horizontal = 3.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            periodLabel,
                            fontSize = TypeScale.body,
                            fontWeight = FontWeight.Bold,
                            color = Ink,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.widthIn(max = 100.dp)
                        )
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "切换区间",
                            tint = Sub,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClickLabel = "下一个区间") { shift(1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = "下一个区间",
                            tint = Sub2,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                // 翻到过去时给一条「回到现在」的回头路（文案随模式变：今天 / 本周 / 本月 / 今年）。
                if (!atNow) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        backLabel,
                        fontSize = TypeScale.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = Primary,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(ContShapes.of(Radius.sm))
                            .clickable { vm.resetPeriod() }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    )
                }
            },
            actions = {
                // v2.53.0：右上角统一成首页 / 账户页那套**椭圆胶囊**
                // （洞察 + 导出）。单个圆钮和别处不一致，两个圆钮又各飘各的。
                GlassPillGroup {
                    GlassPillItem(
                        icon = Icons.Rounded.AutoAwesome,
                        onClick = { onOpenInsight() },
                        contentDescription = "本期洞察"
                    )
                    GlassPillItem(
                        icon = Icons.Rounded.FileDownload,
                        onClick = { showExport = true },
                        contentDescription = "导出"
                    )
                }
            }
        )
        // v2.54.0：页签条**钉在顶栏下面**，不再跟着内容滚走。
        // 玻璃胶囊只有常驻才读得出「浮在页面上」；跟着滚走就退回成普通的一行按钮。
        GlassSegBar(
            items = OverviewTab.all.map { it.label },
            selected = tabIndex,
            onSelect = { index ->
                tabIndex = index
                scope.launch { scrollState.scrollTo(0) }
            },
            height = 44.dp,
            fontSize = TypeScale.body,
            // 底部留 4dp：滚动区就在胶囊下面开始裁，紧贴着胶囊底边会像「内容被切了一刀」，
            // 留一点页面底色再接内容，胶囊才是浮在上面的
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 4.dp)
        )
        // 渐隐带：透明留白，模糊与雾在这里线性淡出（高度必须 = [TopChromeFade]）
        Spacer(Modifier.height(TopChromeFade))
            }
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                // 内容录成一层：顶栏那几块玻璃的采样源
                .pageBackdropLayer(pageBackdrop)
                // ⚠️ 顺序不能反：nestedScroll 必须包在 verticalScroll **外层**，
                // 反了就成了 scrollable 的子节点，永远收不到滚动（v2.11.1 修复账户/总览不收缩）
                .chromeCollapseOnScroll()
                .verticalScroll(scrollState)
                // 首屏内容让开顶栏 + 页签条；滚动之后会画进这段留白 = 从玻璃下面穿过。
                // 底部 96dp：底栏是悬浮胶囊不占位，内容仍要从它底下穿过（毛玻璃取样）
                .padding(top = chromeHeight, bottom = 96.dp)
        ) {
            Column(Modifier.padding(horizontal = 14.dp)) {
                Spacer(Modifier.height(10.dp))

                when (OverviewTab.of(tabIndex)) {
                    OverviewTab.OVERVIEW -> {
                        // ① 金额（支出 hero）+ 预算 + 口径
                        OverviewPane(
                            vm = vm,
                            onDrillDown = ::drill,
                            onOpenRecurring = onOpenRecurring
                        )
                        // ② 每日净消费（厘米总览那条线）：支出 − 收入，按日
                        if (bundle.netTrendValues.size > 1) {
                            SectionTitle(
                                "每日净消费",
                                trailing = "支出 − 收入 · 点标题右边 ✨ 看完整洞察"
                            )
                            CardBox {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    TrendChart(
                                        values = bundle.netTrendValues,
                                        lineColor = Primary
                                    )
                                    val labels = bundle.netTrendLabels
                                    XAxis(
                                        listOfNotNull(
                                            labels.firstOrNull(),
                                            labels.getOrNull(labels.size / 2),
                                            labels.lastOrNull()
                                        )
                                    )
                                }
                            }
                        }
                        // ③ 排行四连（分类明细 → 大类支出 → 大类收入 → 商家）
                        CategoryRankSection(
                            vm = vm, onDrillDown = ::drill, subLevel = true,
                            title = "分类排行"
                        )
                        CategoryRankSection(
                            vm = vm, onDrillDown = ::drill, subLevel = false,
                            title = "大类支出排行"
                        )
                        CategoryRankSection(
                            vm = vm, onDrillDown = ::drill, subLevel = false,
                            income = true, title = "大类收入排行"
                        )
                        MerchantRankSection(vm = vm, onDrillDown = ::drill)

                        // ④ 收支日历：默认收起。它回答的是「这个月哪天花得多」，
                        // 属于**回头查**的需求，常驻页尾会白占一屏。
                        SectionTitle(
                            "收支日历",
                            trailing = if (calendarOpen) "点月份翻页" else "每天花了多少"
                        )
                        CardBox {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { calendarOpen = !calendarOpen }
                                    .padding(horizontal = 15.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = Primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(9.dp))
                                Text(
                                    if (calendarOpen) "收起收支日历" else "展开收支日历",
                                    fontSize = TypeScale.sub,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Ink
                                )
                                Spacer(Modifier.weight(1f))
                                val arrow by animateFloatAsState(
                                    targetValue = if (calendarOpen) 180f else 0f,
                                    animationSpec = motion.rotate(),
                                    label = "calArrow"
                                )
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = Sub,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer { rotationZ = arrow }
                                )
                            }
                        }
                        if (calendarOpen) {
                            Spacer(Modifier.height(10.dp))
                            CalendarPane(vm = vm, onDrillDown = ::drill)
                        }
                    }

                    OverviewTab.CATEGORY -> CategoryTab(vm = vm, onDrillDown = ::drill)
                    OverviewTab.MERCHANT -> MerchantTab(vm = vm, onDrillDown = ::drill)
                    OverviewTab.ACCOUNT -> AccountTab(vm = vm, onDrillDown = ::drill)
                    OverviewTab.TAG -> TagTab(vm = vm, onDrillDown = ::drill)
                    OverviewTab.TREND -> TrendPane(vm = vm, onDrillDown = ::drill)
                }

                Spacer(Modifier.height(100.dp))
            }
        }
    }

    if (showPeriodPicker) {
        PeriodPickerDialog(
            kind = kind,
            onDismiss = { showPeriodPicker = false },
            onPick = { k ->
                showPeriodPicker = false
                if (k == StatsPeriod.CUSTOM) showRange = true else vm.setPeriodKind(k)
            }
        )
    }
}

/**
 * v2.53.0 · 区间选择器（点顶栏那串「2026年11月」弹出）。
 *
 * 以前是页签上方一条 SegSmall（最近 7 天 / 按周 / 按月 / 按年 / 自定义），
 * 常驻占掉一行 —— 但它一个月只改一两次，把高频位置让给页签更划算。
 */
@Composable
private fun PeriodPickerDialog(
    kind: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit
) {
    val options = listOf(
        Triple(StatsPeriod.DAY, "最近 7 天", "按天看这一周的起伏"),
        Triple(StatsPeriod.WEEK, "按周", "周一算起，一整周"),
        Triple(StatsPeriod.MONTH, "按月", "整月合计，最常用"),
        Triple(StatsPeriod.YEAR, "按年", "全年 12 个月"),
        Triple(StatsPeriod.CUSTOM, "自定义", "自己选起止日期")
    )
    AppDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        shape = ContShapes.of(Radius.pill),
        title = {
            Text("统计区间", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
        },
        text = {
            Column {
                options.forEach { (k, title, desc) ->
                    val on = k == kind
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(ContShapes.of(Radius.md))
                            .then(if (on) Modifier.background(PrimaryBg) else Modifier)
                            .clickable { onPick(k) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                title,
                                fontSize = TypeScale.body,
                                fontWeight = FontWeight.SemiBold,
                                color = if (on) Primary else Ink
                            )
                            Text(desc, fontSize = TypeScale.caption, color = Sub)
                        }
                        if (on) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = Sub) }
        }
    )
}

// ---------------- 自定义时间跨度（N5） ----------------

/** 自定义区间选择：快捷区间 + 起止日期，确认后总览的统计与下钻都按这个区间 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RangePickerDialog(
    initialStart: java.time.LocalDate,
    initialEnd: java.time.LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (java.time.LocalDate, java.time.LocalDate) -> Unit
) {
    var start by remember { mutableStateOf(initialStart) }
    var end by remember { mutableStateOf(initialEnd) }
    var picking by remember { mutableIntStateOf(0) } // 0 关闭 1 选开始 2 选结束

    val today = java.time.LocalDate.now()
    val quarterStart = java.time.LocalDate.of(today.year, ((today.monthValue - 1) / 3) * 3 + 1, 1)
    val presets = listOf(
        "近 7 天" to (today.minusDays(6) to today),
        "近 30 天" to (today.minusDays(29) to today),
        "本季度" to (quarterStart to today),
        "今年" to (java.time.LocalDate.of(today.year, 1, 1) to today)
    )
    val dayCount = java.time.temporal.ChronoUnit.DAYS.between(
        if (start.isAfter(end)) end else start,
        if (start.isAfter(end)) start else end
    ) + 1

    AppDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        shape = ContShapes.of(Radius.pill),
        title = {
            Text("自定义时间跨度", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
        },
        text = {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (label, range) ->
                        Text(
                            label,
                            fontSize = TypeScale.sub,
                            color = Primary,
                            modifier = Modifier
                                .clip(ContShapes.of(Radius.pill))
                                .background(PrimaryBg)
                                .clickable {
                                    start = range.first
                                    end = range.second
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                RangeRow("开始日期", start) { picking = 1 }
                Spacer(Modifier.height(8.dp))
                RangeRow("结束日期", end) { picking = 2 }
                Spacer(Modifier.height(10.dp))
                Text(
                    "统计与下钻都按这个区间，含首尾两天，共 $dayCount 天",
                    fontSize = TypeScale.caption,
                    color = Sub
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(start, end) }) {
                Text("确定", color = Primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Sub) }
        }
    )

    if (picking != 0) {
        OneDatePickerDialog(
            initial = if (picking == 1) start else end,
            onDismiss = { picking = 0 },
            onPick = { d ->
                if (picking == 1) start = d else end = d
                picking = 0
            }
        )
    }
}

@Composable
private fun RangeRow(label: String, date: java.time.LocalDate, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.md))
            .background(FieldBgAlt)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = TypeScale.body, color = Sub)
        Spacer(Modifier.weight(1f))
        Text(
            DateFmt.isoDate(DateFmt.toMillis(date)),
            fontSize = TypeScale.body,
            fontWeight = FontWeight.SemiBold,
            color = Ink
        )
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Rounded.CalendarMonth, null, tint = Primary, modifier = Modifier.size(16.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OneDatePickerDialog(
    initial: java.time.LocalDate,
    onDismiss: () -> Unit,
    onPick: (java.time.LocalDate) -> Unit
) {
    val zone = java.time.ZoneId.systemDefault()
    val state = rememberDatePickerState(initialSelectedDateMillis = DateFmt.toMillis(initial))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(containerColor = CardWhite),
        confirmButton = {
            TextButton(onClick = {
                val d = state.selectedDateMillis
                    ?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                    ?: initial
                onPick(d)
            }) {
                Text("确定", color = Primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Sub) }
        }
    ) {
        DatePicker(
            state = state,
            showModeToggle = false,
            colors = DatePickerDefaults.colors(
                containerColor = CardWhite,
                selectedDayContainerColor = Primary,
                todayDateBorderColor = Primary,
                todayContentColor = Primary
            )
        )
    }
}

/** 环形 / 气泡 切换图标按钮（36dp 触摸区，图标仍旧 16dp —— v2.74.0 从 30 提上来） */
@Composable
internal fun ChartIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    on: Boolean,
    label: String,
    onClick: () -> Unit
) {
    val background by animateColorAsState(
        if (on) Primary else FieldBg,
        animationSpec = com.qingjizhang.app.ui.theme.LocalAppMotion.current.quick(140),
        label = "chartChoice"
    )
    Box(
        Modifier
            .size(36.dp)
            .clip(ContShapes.of(Radius.sm))
            .background(background)
            .selectable(selected = on, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (on) OnPrimary else Sub,
            modifier = Modifier.size(16.dp)
        )
    }
}
