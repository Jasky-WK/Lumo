package com.qingjizhang.app.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.zIndex
import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.*
import com.qingjizhang.app.data.Direction
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.KeySound
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.DeckAheadDays
import com.qingjizhang.app.vm.DeckBackDays
import com.qingjizhang.app.vm.NoticeAction
import com.qingjizhang.app.vm.deleteTxn
import com.qingjizhang.app.vm.dismissCatchUpNotice
import com.qingjizhang.app.vm.openTxnList
import com.qingjizhang.app.vm.quickAddFromTemplate
import com.qingjizhang.app.vm.switchLedger
import com.qingjizhang.app.vm.isCategoryBudget
import com.qingjizhang.app.vm.setHomeModulesOpen
import com.qingjizhang.app.vm.toast
import com.qingjizhang.app.vm.undoCatchUp
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.qingjizhang.app.ui.theme.ContShapes

/** 首页只显示最近几笔账单（v2.7.0） */
private const val HOME_RECENT_LIMIT = 5

@Composable
fun HomeScreen(
    vm: AppViewModel,
    onAddEntry: () -> Unit,
    onOpenTxn: (Long) -> Unit,
    onOpenMonthTxns: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenRecurring: () -> Unit,
    /**
     * v2.44.0 · IA：右上角第三个图标改成「设置」。
     *
     * 原来是「应收应付」（N43），但它一个月也用不上几次，却和铃铛、搜索平起平坐占着顶栏；
     * 而且抽屉里、总览概览里各还有一份 —— 同一个功能三个入口。
     * 现在应收应付并到账户页的「往来款」卡，这个位置让给设置：
     * 抽屉删掉之后，设置成为唯一的「总目录」，必须给它一个常驻入口。
     */
    onOpenSettings: () -> Unit,
    /** v2.44.0：设置锚点菜单里的二级入口 */
    onOpenBackup: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
    /** F56：多选模式变化上报，宿主据此隐藏悬浮加号，避免遮住底部「完成」 */
    onMultiActive: (Boolean) -> Unit = {},
    /** v2.16.2：傻瓜模式记的账没指定账户时，点提醒进来补 */
    onOpenUnassigned: () -> Unit = {},
    /** v2.39.0 · §10：通知面板里的「看洞察」 */
    onOpenInsight: () -> Unit = {},
    /** v2.49.0：通知里「往来款挂太久」→ 应收应付列表 */
    onOpenArAp: () -> Unit = {},
    /** v2.62.0：首页预算卡 → 预算中心 */
    onOpenBudget: () -> Unit = {},
    /** v2.64.0：首页攒钱卡 → 攒钱计划页 */
    onOpenSaving: () -> Unit = {},
    /** v2.67.0：首页模块带里的借贷卡 → 借贷明细列表 */
    onOpenLend: () -> Unit = {},
    /** v2.69.0：首页报销卡 → 报销管理 */
    onOpenReimburse: () -> Unit = {},
    /** v2.88.0：月度行右侧箭头 → 总览 */
    onOpenStats: () -> Unit = {},
    /** v2.88.0：点日牌堆的卡面 → 那一天的账单明细 */
    onOpenDay: (Long) -> Unit = {},
    /** v2.97.0：随手记标题行右侧「编辑 ›」→ 随手记管理页（与设置里同一个入口） */
    onOpenQuickManage: () -> Unit = {},
    /** v2.97.0：随手记点到的模板不能一键落库（金额 / 分类 / 账户缺一）→ 打开面板套用它 */
    onOpenTemplate: (Long) -> Unit = {},
    /**
     * v2.98.0：上报「月结条那一行」的顶（dp），顶部通知就落在这条线上。
     *
     * 为什么不用常量：顶栏高度 = 状态栏 + TopBar + 渐隐带，三段都会随系统 / 字号变，
     * 写死一个 56dp 过两个月就压回标题上。量出来的是**这一行真正在哪**。
     */
    onToastAnchor: (Float) -> Unit = {}
) {
    val ledger by vm.currentLedger.collectAsStateWithLifecycle()
    // v2.49.0：首页只订阅最近 8 笔（以前订阅全量），见 AppViewModel.homeRecentTxns
    val txns by vm.homeRecentTxns.collectAsStateWithLifecycle()
    val txnCount by vm.txnCount.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val monthStats by vm.monthStats.collectAsStateWithLifecycle()
    val budgetUsed by vm.budgetUsedCents.collectAsStateWithLifecycle()
    // v2.68.0：预算卡恢复卡内翻页（本月总额 → 每个分类预算 → 每个时段预算），
    // 所以要各预算自己的进度。只给这一张卡用，别的模块不碰。
    val customs by vm.budgetProgress.collectAsStateWithLifecycle()
    // v2.64.0：攒钱计划（首页那张绿卡显示所有进行中计划的合计）
    val saving by vm.savingProgress.collectAsStateWithLifecycle()
    // v2.69.0：报销管理（本月已报 + 累计）
    val reimbursements by vm.reimbursements.collectAsStateWithLifecycle()
    // v2.67.0：模块带要画六张卡，数据分别来自周期 / 往来款 / 借贷 / 预算 / 攒钱
    val rules by vm.rules.collectAsStateWithLifecycle()
    val lendSummary by vm.lendSummary.collectAsStateWithLifecycle()
    val arAps by vm.arAps.collectAsStateWithLifecycle()
    val advLend by vm.advLend.collectAsStateWithLifecycle()
    val advArAp by vm.advArAp.collectAsStateWithLifecycle()
    val moduleOrder by vm.homeModuleOrder.collectAsStateWithLifecycle()
    val moduleHidden by vm.homeModuleHidden.collectAsStateWithLifecycle()
    val modulesOpen by vm.homeModulesOpen.collectAsStateWithLifecycle()
    // v2.68.0：排序改成面板（竖排 + 上下箭头），首页不再有编辑态
    var moduleSheet by remember { mutableStateOf(false) }
    // 预算卡翻到第几页放在这一层：LazyRow 会把滑出屏幕的卡销毁，
    // pager 自己记的话滑回来就跳回第 1 页了
    var budgetPage by rememberSaveable { mutableStateOf(0) }
    // 排序面板只列「功能开着」的模块：应收应付 / 借贷被开关关掉时首页本来就没有这两张卡，
    // 列在面板里点上下箭头也看不出效果
    val moduleAmong = remember(advArAp, advLend) {
        buildSet {
            add(HomeModule.BUDGET.id)
            add(HomeModule.SAVING.id)
            add(HomeModule.RECURRING.id)
            add(HomeModule.REIMBURSE.id)
            if (advArAp) add(HomeModule.ARAP.id)
            if (advLend) add(HomeModule.LEND.id)
        }
    }
    val pending by vm.pendingRecurring.collectAsStateWithLifecycle()
    // N20：不计入净资产的账户不参与统计口径（列表照常展示，只是表头汇总不含它们）
    val statsExcluded by vm.statsExcludedAccountIds.collectAsStateWithLifecycle()
    // N38：账单标签（账单 id -> 标签名），列表副标题末尾展示
    val tagMap by vm.txnTagMap.collectAsStateWithLifecycle()
    // N39：空态里的「记一笔」按钮沿用「记一笔」音效
    val soundOn by vm.keySound.collectAsStateWithLifecycle()
    // v2.39.0 · §9 通知中心：铃铛角标与面板条目
    val notices by vm.notices.collectAsStateWithLifecycle()
    val noticeBadge by vm.noticeBadge.collectAsStateWithLifecycle()
    val keyDing = rememberKeySound(soundOn)
    // v2.44.0：切账本过渡的动效档位（关闭档直接跳变，不做淡入）
    val motion = LocalAppMotion.current

    // v2.88.0 · 日牌堆
    //
    // 窗口 = 今天前 45 天 ~ 后 10 天，和 `vm.homeDeckDays` 的取数范围严格一致：
    // 尺子上拖得到的每一天，牌堆里都有数据。窗口外的日子不存在（索引越界直接跳过）。
    val today by vm.today.collectAsStateWithLifecycle()
    val deckDays by vm.homeDeckDays.collectAsStateWithLifecycle()
    val deckWindow = remember(today) {
        val first = today.minusDays(DeckBackDays.toLong())
        (0..(DeckBackDays + DeckAheadDays)).map { first.plusDays(it.toLong()) }
    }
    // 初始停在「今天」
    val scrub = rememberDeckScrubState(deckWindow.size, DeckBackDays)
    val scrubScope = rememberCoroutineScope()

    val catById = remember(categories) { categories.associateBy { it.id } }
    // v2.53.0：含回收站账户，已删账户显示「名字（已删除）」而不是一句「已删除账户」
    val accById by vm.accountById.collectAsStateWithLifecycle()

    // v2.97.0 · 随手记（= 记账模板在首页的出口）
    val templates by vm.templates.collectAsStateWithLifecycle()
    val liveAccounts by vm.accounts.collectAsStateWithLifecycle()
    /** 能一键落库的那几条：三样齐全才算，缺一样点下去是打开面板 */
    val quickReadyIds = remember(templates, categories, liveAccounts) {
        val catIds = categories.mapTo(mutableSetOf()) { it.id }
        val accIds = liveAccounts.mapTo(mutableSetOf()) { it.id }
        // 标签不影响「能不能一键记」，这里只判资格，所以第三个集合传空
        templates.filter { it.quickEntryOrNull(catIds, accIds, emptySet()) != null }
            .mapTo(mutableSetOf()) { it.id }
    }
    val quickScope = rememberCoroutineScope()

    var pendingDelete by remember { mutableStateOf<Txn?>(null) }
    var editing by remember { mutableStateOf<Txn?>(null) }
    var showReceipt by remember { mutableStateOf(false) }
    var showLedgerSwitch by remember { mutableStateOf(false) }
    // v2.39.0 · §9：通知面板
    var showNotices by remember { mutableStateOf(false) }

    // v2.44.0 · 锚点面板：窗口矩形（`boundsInRoot`）。
    // v2.46.0 起面板画在**浮层**上（AppRoot 根 Box），坐标系就是主 Window，
    // 所以这个矩形直接拿来当锚点，不再需要减根 Box 的偏移。
    //
    // v2.51.0：锚点是**整颗胶囊**，不是某一颗图标 —— 面板是「胶囊自己长成的」。
    var pillRect by remember { mutableStateOf(Rect.Zero) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    // 面板展开时胶囊让位（见 actions 里的说明）
    val panelOpen = showNotices || showSettingsMenu
    // v2.51.0 · 胶囊「长成」面板，不是「一个消失、一个出现」。
    //
    // 之前是两套独立动画：胶囊自己缩下去淡掉（200~240ms），面板同时从**某一颗图标**
    // 里长出来 —— 两个东西各走各的，看着就是「胶囊没了、面板来了」两件事。
    // 厘米记账是**同一块材料被拉成面板**：起点就是胶囊自己的矩形（位置、尺寸、
    // 胶囊圆角全部重合），然后这块材料一边长大一边滑到最终落点。
    //
    // 所以现在：
    // ① 面板锚点 = 整颗胶囊（`pillRect`），q=0 时与胶囊完全重合 —— 视觉上是同一块材料；
    // ② 胶囊只做 90ms 快淡让位：面板画在浮层上、正好盖在胶囊正上方，这 90ms 里
    //    两者几何完全重合，读起来是「材料换了一层」而不是两个东西交接。
    //    **不做缩放/下沉** —— 那是第二种退场动作，会把「一个变形」重新拆回「一个消失」。
    //
    // v2.51.1 · 收回是展开的镜像：面板缩回胶囊的**尾段**（onClosing）就把胶囊
    // 提前亮回来（90ms 淡入压在最后一程收缩上，胶囊在玻璃底下渐渐显形），
    // 面板摘掉那刻胶囊已经是亮的。之前要等 onDismiss 之后才开始淡入 ——
    // 面板先没了、胶囊还透明，中间空一帧，就是用户说的「收回去卡顿一帧」。
    var earlyPillReturn by remember { mutableStateOf(false) }
    val pillTucked = panelOpen && !earlyPillReturn
    val pillAlpha by animateFloatAsState(
        targetValue = if (pillTucked) 0f else 1f,
        // 展开淡出让位 90ms；收起分两种：
        // · 尾段提前回（earlyPillReturn）—— 同样 90ms 淡入，压在交接上；
        // · 状态直接翻（菜单项点了就走、瞬时 dismiss）—— **snap 立即亮回**，
        //   绝不淡入：淡入会让面板摘掉那帧胶囊还是 0，又回到「卡一帧」。
        animationSpec = if (panelOpen) tween(durationMillis = 90) else snap(),
        label = "homePillAlpha"
    )

    // v2.45.0：通知面板也从铃铛长出来（与设置菜单同一套 morph），
    // 所以需要一块「屏幕范围」来算面板尺寸：宽不超过 360dp，高不超过屏高 58% ——
    // 再高就会盖住底栏，也不再像「从按钮里长出来」而像一整页弹窗。
    val conf = LocalConfiguration.current
    val noticeW = minOf(360.dp, conf.screenWidthDp.dp - 32.dp)
    val noticeH = minOf(520.dp, conf.screenHeightDp.dp * 0.58f)

    if (showLedgerSwitch) {
        LedgerSwitchSheet(vm = vm, onDismiss = { showLedgerSwitch = false })
    }
    // v2.68.0：首页模块的排序 / 显隐面板（替代原来的长按拖动）
    if (moduleSheet) {
        HomeModuleSheet(vm = vm, among = moduleAmong, onDismiss = { moduleSheet = false })
    }
    if (showReceipt) {
        ReceiptSheet(vm = vm, onDismiss = { showReceipt = false })
    }

    // v2.61.0：攒钱计划的入口先立住，功能下个版本到。
    // 不写成「敬请期待」而是把做法讲清楚 —— 用户点进去至少知道这东西要干什么
    if (editing != null) {
        AddEntrySheet(vm = vm, request = AddSheetRequest(editing = editing), onDismiss = { editing = null })
    }
    pendingDelete?.let { t ->
        TxnDeleteDialog(
            summary = DateFmt.isoDate(t.dateMillis) + " · " + Money.withSymbol(t.amountCents),
            onConfirm = { keep ->
                vm.deleteTxn(t, keepBalance = keep)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }

    // v2.7.0：首页只放最近 5 笔（原来把全部账单按日期全量铺开，越用越长）。
    // 想看更早的点底部「查看全部账单」进明细页。
    //
    // v2.26.0：去掉这里的 `sortedByDescending` —— `txns` 这条 Flow 的 SQL 本身已经
    // `ORDER BY dateMillis DESC, id DESC`，再排一次是全量 O(n log n) 的纯浪费。
    // 以后要是有别的地方把顺序打乱了，改那条查询，不要在这里补排序。
    val recentTxns = remember(txns) {
        txns.take(HOME_RECENT_LIMIT)
    }

    // v2.89.0：最近五笔恢复「按日分组」。
    //
    // v2.88 把它拍平了（日期塞进每笔的副标题），理由是「跨日」。但拍平之后
    // 五笔长得一模一样，看不出「哪几笔是同一天记的」—— 而那正是用户扫一眼就想知道的事。
    // 现在组头写日期，组内是那天的笔数。
    //
    // ⚠️ 是「最近 5 **笔**再分组」，不是「最近 5 天」：一天记 20 笔时，
    // 前者这 5 笔全在同一天（只有一个组头），后者会拉出 5 天的空组。
    val recentGroups = remember(recentTxns) {
        recentTxns.groupBy { DateFmt.dateOf(it.dateMillis) }
            .toList()
            .sortedByDescending { it.first }
    }

    // 顶栏固定在列表之外，不随滚动移动；长按标题回到顶部
    val listState = rememberLazyListState()
    val homeScope = rememberCoroutineScope()
    // N28：长按账单进入多选
    val multi = remember { TxnMultiSelectState() }
    // F56：多选时把状态告诉宿主（AppRoot），它会隐藏右下角的悬浮加号；
    // 离开首页时恢复，保证加号不会一直消失
    LaunchedEffect(multi.active) { onMultiActive(multi.active) }
    DisposableEffect(Unit) { onDispose { onMultiActive(false) } }
    // F20：左滑展开项由列表统一托管，滚动列表时自动收起，且同一时间只展开一行
    val swipe = rememberSwipeOpenState(listState.isScrollInProgress)

    Box(
        Modifier.fillMaxSize()
    ) {
    // v2.55.0 · 内容层与顶栏层并列：顶栏那颗玻璃胶囊要有真折射可采。
    // ① 列表自己录一块 backdrop（不含顶栏）；② 顶栏浮在上面，列表滚动时内容从玻璃下面穿过。
    // ⚠️ LocalBarGlassBackdrop 只 provide 给顶栏那一层 —— provide 到列表所在子树就是自己采自己（native 崩）。
    val bgColor = Bg
    // v2.60.0：玻璃关掉 / 性能降档时返回 null —— 这层全屏离屏图层就不录了
    val pageBackdrop = rememberPageGlassBackdrop(bgColor)
    // v2.59.0：chrome 层多出一段 [TopChromeFade] 的透明渐隐带 —— 模糊和雾在那一段淡到 0，
    // 内容从「糊」到「清」是渐变。所以初始值要比可见的顶栏高度多一段（56 + 20）。
    // v2.67.0：页面从屏幕顶起笔，chrome 含状态栏高度 —— 初始值直接算上它，
    // 否则第一帧内容会少让 32dp、被 onSizeChanged 修正时抖一下
    val statusInsets = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var chromeHeight by remember { mutableStateOf(statusInsets + 76.dp) }
    val density = LocalDensity.current
    /** v2.98.0：上次上报给宿主的通知锚点（dp）。只用来去抖，值本身不参与布局 */
    var lastToastAnchor by remember { mutableFloatStateOf(0f) }
    CompositionLocalProvider(LocalBarGlassBackdrop provides pageBackdrop) {
    // 模糊带整条盖住 chrome（含下沿渐隐带）；顶栏自己不再画模糊，见 TopBar 注释
    Box(
        Modifier
            .fillMaxWidth()
            .zIndex(1f)
            .onSizeChanged { chromeHeight = with(density) { it.height.toDp() } }
    ) {
    Box(Modifier.matchParentSize().topBarBlur())
    Column(Modifier.fillMaxWidth()) {
    TopBar(
        title = ledger?.name ?: "账本",
        // 标题就是账本名 + ∨（唯一切换入口），长按回顶
        caret = true,
        onTitleLongPress = { homeScope.launch { listState.animateScrollToItem(0) } },
        onTitleClick = { showLedgerSwitch = true },
        // v2.47.0：左上角不再放按钮 —— 那段留白交给「标题做得像标题」去撑。
        // 设置、通知、搜索三颗收进右上角**同一颗椭圆胶囊**里（对齐厘米记账的做法）。
        // 三颗并排的圆钮在顶上会占掉 130dp 宽、还各带一圈边界，看着碎；
        // 一颗胶囊是一块连续的材料，视线是整的。
        actions = {
            // v2.49.0 · bug 1：面板长出来的时候，触发它的那三颗必须**消失**。
            // v2.51.0：消失不再是「自己缩下去淡掉」—— 面板直接从**整颗胶囊**的矩形
            // 长出来（q=0 与胶囊完全重合），胶囊只做 90ms 快淡让位，
            // 视觉上是「胶囊变成面板」这一件事，不是「胶囊消失 + 面板出现」两件事。
            GlassPillGroup(
                modifier = Modifier
                    .onGloballyPositioned { pillRect = it.boundsInRoot() }
                    .graphicsLayer { alpha = pillAlpha }
            ) {
                // 设置在最左：它点开的是一张目录，不是「跳走」，放边上不挡高频入口。
                // 点它不跳页，先让图标「长成」三项目录（设置 / 备份与恢复 / 帮助与反馈）。
                GlassPillItem(
                    icon = Icons.Rounded.Settings,
                    onClick = {
                        earlyPillReturn = false // 新一轮展开，清掉上一轮收起尾段的标记
                        showSettingsMenu = true
                    },
                    contentDescription = "设置"
                )
                // 铃铛 + 角标。角标只算「待办 + 提醒」，「发现」不计，
                // 否则角标常年红着，用户就学会无视它了。
                GlassPillItem(
                    icon = Icons.Rounded.NotificationsNone,
                    onClick = {
                        earlyPillReturn = false
                        showNotices = true
                    },
                    contentDescription = "通知"
                ) {
                    CountBadge(noticeBadge)
                }
                GlassPillItem(
                    icon = Icons.Rounded.Search,
                    onClick = onOpenSearch,
                    contentDescription = "搜索"
                )
            }
        }
    )
    // 渐隐带：顶栏下面这段是**透明留白**，模糊与雾在这里线性淡出。
    // 高度必须等于 [TopChromeFade]，否则模糊带和内容层的留白对不上，
    // 下沿又会切出一条线（v2.59.0）
    Spacer(Modifier.height(TopChromeFade))
    }
    }
    }
    // v2.15.19：列表首屏逐条淡入的触发。只在这里（Composable 作用域）能声明状态，
    // 放进 LazyColumn 的 content 里会报「@Composable 只能在 Composable 里调用」
    var listIntro by remember { mutableStateOf(false) }
    LaunchedEffect(recentTxns) {
        listIntro = false
        kotlinx.coroutines.delay(40)
        listIntro = true
    }

    // v2.44.0：切账本过渡。账本一切，首页从金额到最近 5 笔全换掉，
    // 直接跳变像「点错了」；这里整块内容做一次 340ms 的「浮上来」：
    // 透明度 0.35 → 1、缩放 0.985 → 1。
    //
    // ⚠️ 必须跳过首次进入：`currentLedgerId` 初始化（0 → 真实 id）也会触发这个 Effect，
    // 那会让冷启动多一次莫名其妙的淡入，和 listIntro 的逐条淡入叠在一起像卡了两下。
    val swapIn = remember { Animatable(1f) }
    val ledgerKey = ledger?.id ?: 0L
    var lastLedgerKey by remember { mutableStateOf(ledgerKey) }
    LaunchedEffect(ledgerKey) {
        if (ledgerKey == lastLedgerKey) return@LaunchedEffect
        lastLedgerKey = ledgerKey
        if (!motion.enabled) {
            swapIn.snapTo(1f)
            return@LaunchedEffect
        }
        swapIn.snapTo(0f)
        swapIn.animateTo(1f, tween(durationMillis = 340, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }

    LazyColumn(
        state = listState,
        // v2.11.0：滚动驱动底栏收缩与顶栏玻璃浮现
        modifier = Modifier
            .fillMaxSize()
            // 列表内容录成一层：顶栏那颗玻璃胶囊的采样源（v2.55.0）
            .pageBackdropLayer(pageBackdrop)
            .chromeCollapseOnScroll()
            .graphicsLayer {
                alpha = 0.35f + 0.65f * swapIn.value
                scaleX = 0.985f + 0.015f * swapIn.value
                scaleY = scaleX
            },
        // 首屏让开顶栏高度；滚动之后内容画进这段留白 = 从玻璃下面穿过
        contentPadding = PaddingValues(
            top = chromeHeight,
            bottom = if (multi.active) 200.dp else 140.dp
        )
    ) {
        // v2.39.0 · §9：原来这里堆着三块全宽卡片（周期补记 / 未选账户 / 异常账单），
        // 启动后第一眼看到的是它们，结余被推到两屏以下。现在统一收进右上角铃铛的面板里，
        // 首屏只留账本本身；角标只算待办 + 提醒，「发现」类不计。
        item {
            Column(Modifier.padding(horizontal = 14.dp)) {
                // ═══ v2.88.0 首页重排 ═══
                // 顺序：月度一行 → 日牌堆 → 最近五笔 → 全部账单 → 我的模块。
                //
                // 挪了三处，理由都是「先看今天，再看这个月，最后才是偶尔翻一次的东西」：
                // ① 原来第一屏是一张蓝 hero 大卡（180dp），它把真正的流水推到第二屏。
                //    现在压成一行字：结余 / 收 / 支 / 预算剩一条不少，只是不再成「卡」。
                // ② 我的模块从第二位挪到最末 —— 预算 / 攒钱 / 周期是「每周看一次」的东西。
                // ③ 最近五笔回到按日分组（v2.89 装机反馈：拍平后看不出哪几笔是同一天）。
                //
                // 长按月度行仍然进小票模式（入口从卡面移到这行，功能不变）。
                //
                // v2.98.0：这一行同时是**顶部通知的落点**。上报它的垂直中线，
                // AppRoot 把胶囊压在同一条线上（而不是压在标题上跟右上角按钮打架）。
                // 只在列表停在顶部时上报 —— 滚走之后那一行不在屏幕上了，通知不该跟着内容跑。
                Box(
                    Modifier.onGloballyPositioned { c ->
                        if (listState.firstVisibleItemIndex == 0 &&
                            listState.firstVisibleItemScrollOffset == 0
                        ) {
                            val mid = with(density) { c.boundsInRoot().center.y.toDp().value }
                            if (kotlin.math.abs(mid - lastToastAnchor) > 0.5f) {
                                lastToastAnchor = mid
                                onToastAnchor(mid)
                            }
                        }
                    }
                ) {
                    MonthLine(
                        monthLabel = today.monthValue.toString() + "月结余",
                        balanceCents = monthStats.first - monthStats.second,
                        incomeCents = monthStats.first,
                        expenseCents = monthStats.second,
                        budgetLeftCents = (ledger?.monthlyBudgetCents ?: 0L) - budgetUsed,
                        hasBudget = (ledger?.monthlyBudgetCents ?: 0L) > 0L,
                        onLongPress = { showReceipt = true },
                        onOpen = onOpenStats
                    )
                }
                Spacer(Modifier.height(4.dp))
                HomeDeck(
                    days = deckWindow,
                    dayMap = deckDays,
                    scrub = scrub,
                    today = today,
                    titleOf = { txnTitle(it, catById) },
                    onOpenDay = { onOpenDay(DateFmt.toMillis(it)) },
                    onScrubEnd = {
                        scrubScope.launch {
                            androidx.compose.animation.core.animate(
                                initialValue = scrub.float,
                                targetValue = scrub.index.toFloat(),
                                animationSpec = motion.deck()
                            ) { v, _ -> scrub.float = v }
                        }
                    }
                )
            }
        }

        // ── 随手记（v2.97.0：日牌堆下方、最近五笔上方，用户 12-09 指定的位置） ──
        item(key = "quick-entry") {
            Column(Modifier.padding(top = 10.dp, bottom = 6.dp)) {
                QuickEntryStrip(
                    templates = templates,
                    catById = catById,
                    accById = accById,
                    quickReadyIds = quickReadyIds,
                    onQuickAdd = { t ->
                        quickScope.launch {
                            // 不能一键记的（金额 / 分类 / 账户缺一）退回面板，由用户补齐
                            if (!vm.quickAddFromTemplate(t)) onOpenTemplate(t.id)
                        }
                    },
                    onOpenManage = onOpenQuickManage
                )
            }
        }

        // ── 最近五笔（v2.89.0：恢复按日分组，组头写日期） ──────────────────
        if (recentTxns.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "还没有账单",
                    hint = "点右下角 ＋ 记第一笔；也可以到「设置 → 数据」生成一份示例账本先看看",
                    action = {
                        Surface(
                            shape = ContShapes.of(Radius.lg),
                            color = Primary,
                            modifier = Modifier.clickable {
                                keyDing(KeySound.Scene.ENTER)
                                onAddEntry()
                            }
                        ) {
                            Text(
                                "记一笔",
                                color = OnPrimary,
                                fontSize = TypeScale.body,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
                            )
                        }
                    }
                )
            }
        } else {
            // 逐条淡入用的全局序号：跨组连续，否则每组第一笔都会重新从 0 开始延迟
            var introIdx = 0
            recentGroups.forEach { (date, dayList) ->
                item(key = "h-" + date.toString()) {
                    // 组头不显示收/支汇总：这 5 笔是「最近 5 笔」，不是当天全量，
                    // 汇总出来的数字会比那天真实收支小，反而是错的
                    DayHeader(date = date, list = dayList, showSummary = false)
                }
                dayList.forEach { t ->
                    val idx = introIdx++
                    item(key = t.id) {
                        val itemAlpha by animateFloatAsState(
                            targetValue = if (listIntro) 1f else 0f,
                            animationSpec = tween(
                                durationMillis = 240,
                                delayMillis = (idx * 26).coerceAtMost(260),
                                easing = FastOutSlowInEasing
                            ),
                            label = "fadeIn$idx"
                        )
                        Box(
                            Modifier
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                .alpha(itemAlpha)
                        ) {
                            TxnSelectableRow(
                                state = multi,
                                id = t.id,
                                onTap = { onOpenTxn(t.id) },
                                onLongPress = { multi.start(t.id) },
                                onEdit = { editing = t },
                                onDelete = { pendingDelete = t },
                                swipeState = swipe
                            ) {
                                TxnRowContent(
                                    title = txnTitle(t, catById),
                                    // 日期已经由组头承担，副标题回到纯「分类 · 账户 · 标签」
                                    subtitle = txnSubtitle(t, accById, tagMap[t.id].orEmpty()),
                                    amountCents = displayAmount(t),
                                    amountColor = amountColor(t),
                                    bottomRight = txnBottomRight(t, accById),
                                    tag = txnTag(t),
                                    badge = { TxnBadge(t, catById) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── 全部账单（原来是一行居中小字，现在是个 58dp 的入口） ──────────
        item {
            AllBillsCard(count = txnCount, onClick = onOpenMonthTxns)
        }

        // ── 我的模块（v2.88.0：从第二位挪到最末） ──────────────────────
        item {
            Column(Modifier.padding(horizontal = 14.dp)) {
                // v2.67.0：**六个模块一条带子**（预算 / 攒钱 / 周期 / 应收应付 / 借贷 / 报销 Beta）。
                //
                // 以前是「预算半宽卡 + 攒钱半宽卡」并排，剩下的模块只能在别处找；
                // 现在照厘米「电子账户」的做法横着滑，一屏两张、第三张探边。
                // 顺序和显隐由用户自己定（点标题行「排序」进面板），存在 prefs 里。
                val budget = ledger?.monthlyBudgetCents ?: 0L

                // 预算卡的每一页。翻页只认卡右上角的 ‹ 1/4 ›（手势留给外层带子），
                // 但内容就是旧半宽卡那一套：本月总额 → 分类预算 → 时段预算，全翻不合并。
                val budgetPages = buildList {
                    if (budget > 0L) {
                        val pct = (budgetUsed.toFloat() / budget * 100).toInt().coerceAtLeast(0)
                        add(
                            ModulePage(
                                title = "本月预算",
                                amount = "¥" + amountText(budgetUsed),
                                sub = if (budgetUsed > budget) {
                                    "超 " + amountText(budgetUsed - budget)
                                } else {
                                    pct.toString() + "% · 剩 " + amountText(budget - budgetUsed)
                                },
                                progress = budgetUsed.toFloat() / budget,
                                over = budgetUsed > budget
                            )
                        )
                    }
                    // 只翻「启用且还没结束」的：已结束 / 暂停的翻出来只有一行零进度，没有决策价值
                    val live = customs.filter { it.budget.enabled && it.phase != 2 }
                    live.filter { it.budget.isCategoryBudget() }.forEach { b ->
                        add(
                            ModulePage(
                                title = b.budget.name,
                                amount = "¥" + amountText(b.usedCents),
                                // 分类预算是月度总额里划出来的一块，这一行说明它和总额的关系
                                sub = (if (budget > 0L) "占月度 · " else "独立上限 · ") +
                                    budgetLeftText(b.usedCents, b.totalCents),
                                progress = if (b.totalCents > 0L) b.usedCents.toFloat() / b.totalCents else 0f,
                                over = b.usedCents > b.totalCents
                            )
                        )
                    }
                    live.filterNot { it.budget.isCategoryBudget() }.forEach { b ->
                        add(
                            ModulePage(
                                title = b.budget.name,
                                amount = "¥" + amountText(b.usedCents),
                                sub = "独立 · " + budgetLeftText(b.usedCents, b.totalCents),
                                progress = if (b.totalCents > 0L) b.usedCents.toFloat() / b.totalCents else 0f,
                                over = b.usedCents > b.totalCents
                            )
                        )
                    }
                }

                val moduleCards = buildList {
                    // ① 本月预算：没有预算时还是那张「未设置」的浅卡，不进翻页
                    add(
                        if (budgetPages.isEmpty()) {
                            ModuleCard(
                                module = HomeModule.BUDGET,
                                amount = "未设置",
                                sub = "点这里设个月度上限"
                            )
                        } else {
                            val first = budgetPages.first()
                            ModuleCard(
                                module = HomeModule.BUDGET,
                                amount = first.amount,
                                sub = first.sub,
                                progress = first.progress,
                                over = first.over,
                                // 只有一页就别给翻页控件
                                pages = budgetPages.takeIf { it.size > 1 }
                            )
                        }
                    )
                    // ② 攒钱计划：所有进行中计划的合计进度
                    run {
                        val active = saving.filter { !it.plan.done }
                        val target = active.sumOf { it.targetCents }
                        val saved = active.sumOf { it.savedCents }
                        add(
                            ModuleCard(
                                module = HomeModule.SAVING,
                                amount = "¥" + amountText(saved),
                                sub = if (target > 0L) {
                                    (saved * 100 / target).toString() + "% · 目标 " + amountText(target)
                                } else "开始攒第一笔",
                                progress = if (target > 0L) (saved.toFloat() / target) else null
                            )
                        )
                    }
                    // ③ 周期记账：规则条数 + 最近一次的日期
                    run {
                        val live = rules.filter { it.enabled }
                        val now = System.currentTimeMillis()
                        val next = live.mapNotNull { RecurringEngine.nextRun(it, now) }.minOrNull()
                        add(
                            ModuleCard(
                                module = HomeModule.RECURRING,
                                amount = "¥" + amountText(live.sumOf { it.amountCents }),
                                sub = when {
                                    live.isEmpty() -> "还没有周期规则"
                                    next == null -> live.size.toString() + " 条规则 · 已全部结束"
                                    else -> live.size.toString() + " 条 · 下次 " +
                                        DateFmt.dayHeader(next).substringBefore(" ")
                                }
                            )
                        )
                    }
                    // ④ 应收应付 / ⑤ 借贷：功能关掉就整块不出现（不是显示 0）
                    if (advArAp) {
                        val recv = arAps.filter { it.direction == ArApDirection.RECEIVABLE }
                        val pay = arAps.filter { it.direction == ArApDirection.PAYABLE }
                        val recvPending = recv.sumOf { (it.amountCents - it.settledCents).coerceAtLeast(0L) }
                        val payPending = pay.sumOf { (it.amountCents - it.settledCents).coerceAtLeast(0L) }
                        add(
                            ModuleCard(
                                module = HomeModule.ARAP,
                                amount = "¥" + amountText(recvPending),
                                sub = "应收 " + recv.size + " 笔 · 应付 " + amountText(payPending)
                            )
                        )
                    }
                    if (advLend) {
                        add(
                            ModuleCard(
                                module = HomeModule.LEND,
                                amount = "¥" + amountText(lendSummary.first),
                                sub = "待还 " + amountText(lendSummary.second)
                            )
                        )
                    }
                    // ⑥ 报销管理（v2.69.0）：本月已报 + 累计。没报过就显示「—」，不编数字
                    run {
                        val (ms, me) = DateFmt.monthRange(java.time.LocalDate.now())
                        val thisMonth = reimbursements.filter { it.dateMillis >= ms && it.dateMillis < me }
                        add(
                            ModuleCard(
                                module = HomeModule.REIMBURSE,
                                amount = if (reimbursements.isEmpty()) "—"
                                else "¥" + amountText(thisMonth.sumOf { it.amountCents }),
                                sub = if (reimbursements.isEmpty()) "勾几笔账单一起报"
                                else thisMonth.size.toString() + " 单 · 累计 " +
                                    amountText(reimbursements.sumOf { it.amountCents })
                            )
                        )
                    }
                }
                val shownModules = sortModuleCards(moduleOrder, moduleCards)

                Spacer(Modifier.height(13.dp))
                HomeModuleStrip(
                    cards = shownModules,
                    hidden = moduleHidden,
                    open = modulesOpen,
                    onOpenChange = { vm.setHomeModulesOpen(it) },
                    // 排序面板只列「这次真的画得出来」的模块；功能关掉的不进列表
                    onOpenEditor = { moduleSheet = true },
                    onOpen = { m ->
                        when (m) {
                            HomeModule.BUDGET -> onOpenBudget()
                            HomeModule.SAVING -> onOpenSaving()
                            HomeModule.RECURRING -> onOpenRecurring()
                            HomeModule.ARAP -> onOpenArAp()
                            HomeModule.LEND -> onOpenLend()
                            HomeModule.REIMBURSE -> onOpenReimburse()
                        }
                    },
                    budgetPage = budgetPage,
                    onBudgetPageChange = { budgetPage = it }
                )

                // 周期账单待生成
                if (pending > 0) {
                    Spacer(Modifier.height(11.dp))
                    TipBanner(
                        text = "本月有 $pending 笔周期账单待生成",
                        icon = Icons.Rounded.ErrorOutline,
                        bg = WarnBg,
                        fg = WarnFg,
                        // v2.95.0：一行混排（存根 07·3.8）——「笔数」这一小段加粗加深，
                        // 两头压淡。眼睛先落在数字上，再读这句话在讲什么，比整句一个色快。
                        richText = buildAnnotatedString {
                            withStyle(SpanStyle(color = WarnFg.copy(alpha = 0.72f))) {
                                append("本月有 ")
                            }
                            withStyle(SpanStyle(color = WarnFg, fontWeight = FontWeight.Bold)) {
                                append("$pending 笔")
                            }
                            withStyle(SpanStyle(color = WarnFg.copy(alpha = 0.72f))) {
                                append(" 周期账单待生成")
                            }
                        },
                        showIcon = false,
                        action = {
                            Surface(
                                shape = ContShapes.of(Radius.sm),
                                color = WarnIcon,
                                modifier = Modifier.clickable { onOpenRecurring() }
                            ) {
                                Text(
                                    "一键入账",
                                    fontSize = TypeScale.sub,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                )
                            }
                        }
                    )
                }
            }
        }

    }
        // N28：多选操作栏 + 批量弹窗（未进入多选时不渲染）
        TxnBatchHost(
            vm = vm,
            state = multi,
            allTxns = txns,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        // v2.46.0 · 锚点面板搬到**浮层**上（画在 AppRoot 根 Box、NavHost 那块 layer 外面）。
        //
        // 为什么必须搬：面板原先画在这个页面根 Box 里，页面内的 `LocalGlassBackdrop` 恒为 null
        // （采样递归会崩 RenderThread），只能出「仿制玻璃」—— 一层半透明白膜。
        // 和「删除账单」那个真折射弹窗并排看，一眼就能看出偏薄、偏透明。
        // 交给 GlassOverlayHost 之后拿得到 backdrop，于是和 GlassOverlay 用**同一组参数**：
        // Thin 档 + 真折射 + 0.22 遮罩。删除账单长什么样，这两块面板就长什么样。
        //
        // 坐标系：浮层根 = 主 Window，所以 `boundsInRoot` 的矩形直接就是锚点，
        // 不需要再减页面根 Box 的偏移（v2.45 之前那套 `rel()` 已删）。
        val paneOv = LocalGlassOverlay.current
        val noticeKey = "home-notices"
        val menuKey = "home-settings-menu"

        // 通知：从**整颗胶囊**长出来（v2.51.0：面板是胶囊自己长成的，不是从铃铛冒出来的）；
        // 尺寸按屏幕算（宽 ≤360dp、高 ≤58% 屏高），内容可滚。
        val noticeSpec = remember(pillRect, noticeW, noticeH) {
            GlassPanelSpec(pillRect, noticeW, noticeH, AnchorSide.End)
        }
        // 设置：胶囊长成三项目录。**右对齐** —— 胶囊贴着屏幕右缘，
        // 左对齐会让 200dp 的面板朝右长、直接顶出屏幕右缘，被 clamp 后凭空往左跳一段。
        // 右对齐则是「钉住胶囊右边缘朝左长」，全程都在屏内。
        val menuSpec = remember(pillRect) {
            GlassPanelSpec(pillRect, 200.dp, 46.dp * 3 + 8.dp * 2, AnchorSide.End)
        }
        val settingsItems = listOf(
            AnchorMenuItem(Icons.Rounded.Settings, "设置") {
                showSettingsMenu = false
                onOpenSettings()
            },
            AnchorMenuItem(Icons.Rounded.Restore, "数据备份与恢复") {
                showSettingsMenu = false
                onOpenBackup()
            },
            AnchorMenuItem(Icons.Rounded.HelpOutline, "帮助与反馈") {
                showSettingsMenu = false
                onOpenHelp()
            }
        )

        val noticeBody: @Composable ColumnScope.() -> Unit = {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                NotificationPanelBody(
                    notices = notices,
                    unreadCount = noticeBadge,
                    onAction = { n ->
                        when (n.actionCode) {
                            NoticeAction.CATCHUP_UNDO -> { vm.undoCatchUp(); showNotices = false }
                            NoticeAction.CATCHUP_DISMISS -> { vm.dismissCatchUpNotice(); showNotices = false }
                            NoticeAction.UNASSIGNED -> { showNotices = false; onOpenUnassigned() }
                            NoticeAction.ANOMALY_VIEW -> {
                                showNotices = false
                                if (n.txnId != 0L) onOpenTxn(n.txnId)
                            }
                            NoticeAction.RECURRING -> { showNotices = false; onOpenRecurring() }
                            NoticeAction.INSIGHT -> { showNotices = false; onOpenInsight() }
                            // v2.43.0：月末结账 → 本月账单（补空档的那几天）
                            NoticeAction.MONTH_CLOSE -> {
                                showNotices = false
                                vm.openTxnList(TxnListSpecs.month(0, "本月 1 号以来"))
                            }
                            // v2.49.0：往来款挂太久 → 账户页的应收应付
                            NoticeAction.ARAP_DUE -> { showNotices = false; onOpenArAp() }
                            // 体检异常 / 还没配预算 → 设置页（诊断项与预算项都在那里）
                            NoticeAction.SETUP, NoticeAction.INTEGRITY -> {
                                showNotices = false
                                onOpenSettings()
                            }
                        }
                    },
                    onSecondary = { n ->
                        when (n.secondaryCode) {
                            NoticeAction.CATCHUP_DISMISS -> vm.dismissCatchUpNotice()
                            NoticeAction.ANOMALY_IGNORE -> vm.ignoreAnomaly(n.anomalyKey)
                        }
                    },
                    onAckAll = { vm.ackAllNotices() },
                    onClose = { showNotices = false }
                )
            }
        }

        // 挂载 / 摘除。key 里带 spec：图标位置量出来之后要重新推一次，
        // 否则面板会从锚点为空时退回的屏幕角落长出来。
        LaunchedEffect(showNotices, noticeSpec) {
            if (paneOv == null) return@LaunchedEffect
            if (showNotices) {
                paneOv.showPanel(
                    noticeKey, noticeSpec,
                    onDismiss = { showNotices = false },
                    onClosing = { earlyPillReturn = true },
                    render = noticeBody
                )
            } else if (paneOv.isShowingKey(noticeKey)) {
                paneOv.dismiss()
            }
        }
        LaunchedEffect(showSettingsMenu, menuSpec) {
            if (paneOv == null) return@LaunchedEffect
            if (showSettingsMenu) {
                paneOv.showPanel(
                    menuKey, menuSpec,
                    onDismiss = { showSettingsMenu = false },
                    onClosing = { earlyPillReturn = true }
                ) {
                    AnchorMenuItems(settingsItems)
                }
            } else if (paneOv.isShowingKey(menuKey)) {
                paneOv.dismiss()
            }
        }
        // 之后每次重组把最新内容推上去：通知列表、角标这些是状态，不推的话浮层上
        // 会一直显示第一次那份（和 AppDialog 的 SideEffect 同一条理由）。
        SideEffect {
            if (paneOv == null) return@SideEffect
            if (showNotices && paneOv.isShowingKey(noticeKey)) {
                paneOv.updatePanel(noticeKey, noticeSpec, noticeBody)
            }
            if (showSettingsMenu && paneOv.isShowingKey(menuKey)) {
                paneOv.updatePanel(menuKey, menuSpec) { AnchorMenuItems(settingsItems) }
            }
        }
        // 离开首页（比如从菜单点进设置页）时把面板收掉：
        // 浮层归 AppRoot 管，页面走了它不会自己消失，会挂在下一个页面上。
        DisposableEffect(Unit) {
            onDispose {
                paneOv?.let { ov ->
                    if (ov.isShowingKey(noticeKey) || ov.isShowingKey(menuKey)) ov.dismiss()
                }
            }
        }
    }
}

@Composable
fun BudgetBar(used: Long, budget: Long) {
    val p = (used.toFloat() / budget.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val over = used > budget
    Column(Modifier.padding(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Flag, null, tint = Sub2, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("本月预算", fontSize = TypeScale.sub, color = Sub2, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(
                if (over) "已超支" else "已用 " + (p * 100).toInt() + "%",
                fontSize = TypeScale.sub,
                color = if (over) Expense else Sub
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(ContShapes.of(Radius.xs))
                .background(FieldBg)
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(p)
                    .clip(ContShapes.of(Radius.xs))
                    .background(if (over) Expense else Primary)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("已用 ¥" + Money.text(used), fontSize = TypeScale.caption, color = Sub)
            Text("预算 ¥" + Money.text(budget), fontSize = TypeScale.caption, color = Sub)
            Text(
                (if (over) "超出 ¥" else "剩余 ¥") + Money.text(Math.abs(budget - used)),
                fontSize = TypeScale.caption,
                color = if (over) Expense else Sub
            )
        }
    }
}

/**
 * 月度一行（v2.88.0）：替代原来的蓝 hero 大卡。
 *
 * 删的是**卡**，不是信息：本月结余 / 收 / 支 / 预算剩都还在，长按仍然进小票模式。
 * 原卡 180dp，现在 34dp —— 省下来的高度给了牌堆。
 *
 * 为什么不再用渐变 hero：一屏里同时出现「蓝色渐变卡」和「白色扇形牌堆」，
 * 视线会先被渐变色抓走，而真正要看的「今天花了多少」在下面。
 */
@Composable
private fun MonthLine(
    monthLabel: String,
    balanceCents: Long,
    incomeCents: Long,
    expenseCents: Long,
    budgetLeftCents: Long,
    hasBudget: Boolean,
    onLongPress: () -> Unit,
    onOpen: () -> Unit
) {
    val sub = Sub
    val detail = buildAnnotatedString {
        append("收 ")
        withStyle(androidx.compose.ui.text.SpanStyle(color = Income)) {
            append(if (incomeCents > 0) "+" + Money.text(incomeCents) else "0.00")
        }
        append(" · 支 ")
        withStyle(androidx.compose.ui.text.SpanStyle(color = Expense)) {
            append("-" + Money.text(expenseCents))
        }
        if (hasBudget) {
            append(" · 预算剩 ")
            append(amountText(budgetLeftCents.coerceAtLeast(0L)))
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.sm))
            // key 带上回调：否则组合一次后一直用旧闭包
            .pointerInput(onOpen, onLongPress) {
                detectTapGestures(onTap = { onOpen() }, onLongPress = { onLongPress() })
            }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(monthLabel, fontSize = TypeScale.caption, color = sub)
        Spacer(Modifier.width(6.dp))
        AmountText(balanceCents, color = Ink, fontSize = TypeScale.title)
        Spacer(Modifier.width(8.dp))
        Text(
            text = detail,
            fontSize = TypeScale.caption,
            color = sub,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(Modifier.weight(1f))
        Icon(
            Icons.Rounded.KeyboardArrowRight,
            contentDescription = "查看总览",
            tint = Chevron,
            modifier = Modifier.size(15.dp)
        )
    }
}

/**
 * 全部账单入口（v2.88.0）：58dp 白卡，替换原来那行居中灰字。
 *
 * 原来那行字是本页**唯一的低频入口**，却用最弱的视觉（居中、灰色、无边界），
 * 用户滚到底才知道它能点。它是一张入口卡，就该长成入口的样子。
 */
@Composable
private fun AllBillsCard(count: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .height(58.dp)
            .clip(ContShapes.of(Radius.row))
            .background(CardWhite)
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(ContShapes.of(Radius.cell))
                .background(PrimaryBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.FormatListBulleted,
                contentDescription = null,
                tint = Primary,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(Modifier.width(11.dp))
        Column {
            Text(
                "全部账单",
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            )
            // v2.89.0：「可切类型与排序」删掉 —— 那是说明书写给新手的，挂在首页像提示条
            Text("共 $count 笔", fontSize = TypeScale.caption, color = Sub)
        }
        Spacer(Modifier.weight(1f))
        Icon(
            Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Chevron,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
internal fun DayHeader(
    date: LocalDate,
    list: List<Txn>,
    excludedAccountIds: Set<Long> = emptySet(),
    /**
     * 右侧的「收 / 支」要不要写。
     *
     * 首页「最近 5 笔」传 false —— 那里的 list 只是最近 5 笔，**不是当天全量**，
     * 汇出来的数字会比那天真实收支小，写上去就是错的。
     */
    showSummary: Boolean = true
) {
    // N20：「不计入净资产」的账户不参与统计口径，表头的收支汇总先按账户范围过滤（下面的流水列表照常展示）
    val counted = list.filter { Repository.inStatsAccountScope(it, excludedAccountIds) }
    val inc = counted.filter { it.type == TxnType.INCOME }.sumOf { Repository.effectiveCents(it) }
    val exp = counted.filter { it.type == TxnType.EXPENSE }.sumOf { Repository.effectiveCents(it) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(ContShapes.of(Radius.sm))
                .background(PrimaryBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.CalendarMonth, null, tint = Primary, modifier = Modifier.size(13.dp))
        }
        Spacer(Modifier.width(7.dp))
        Text(
            DateFmt.dayHeader(DateFmt.toMillis(date)),
            fontSize = TypeScale.body,
            fontWeight = FontWeight.Bold,
            color = Ink
        )
        Spacer(Modifier.weight(1f))
        if (showSummary) {
            Text("收 " + Money.text(inc), fontSize = TypeScale.sub, color = Income, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(12.dp))
            Text("支 " + Money.text(exp), fontSize = TypeScale.sub, color = Expense, fontWeight = FontWeight.SemiBold)
        } else {
            Text("${list.size} 笔", fontSize = TypeScale.sub, color = Sub)
        }
    }
}

@Composable
internal fun TxnBadge(t: Txn, catById: Map<Long, Category>) {
    when (t.type) {
        TxnType.TRANSFER -> IconBadge(Icons.Rounded.SwapHoriz, Primary)
        TxnType.LEND_BORROW -> IconBadge(
            if (t.direction == Direction.LEND) Icons.Rounded.UploadFile else Icons.Rounded.Download,
            if (t.direction == Direction.LEND) Expense else Income
        )
        else -> {
            val cat = catById[t.categoryId]
            val parent = cat?.let { c -> if (c.parentId == 0L) c else catById[c.parentId] }
            val fallback = if (t.type == TxnType.INCOME) "其他收入" else "其他支出"
            val icon = categoryIcon(parent, fallback) ?: Icons.Rounded.Label
            IconBadge(icon, categoryColor(parent, fallback))
        }
    }
}

/** 账单上的统计口径标记（两个都勾时优先显示「不计收支」） */
internal fun txnTag(t: Txn): String? = when {
    t.excludeFromStats -> "不计收支"
    t.excludeFromBudget -> "不计预算"
    else -> null
}

internal fun txnTitle(t: Txn, catById: Map<Long, Category>): String = when (t.type) {
    // 互转的子类型（N26）直接当标题显示：还款 / 理财买入 / 理财赎回，普通互转仍是「账户互转」
    TxnType.TRANSFER -> when (t.transferKind) {
        TransferKind.REPAY -> "还款"
        TransferKind.INVEST_BUY -> "理财买入"
        TransferKind.INVEST_SELL -> "理财赎回"
        TransferKind.COMMON -> "账户互转"
        else -> t.transferKind
    }
    TxnType.LEND_BORROW -> lendTitle(t)
    else -> catTitleName(catById[t.categoryId], catById)
        ?: catById[catById[t.categoryId]?.parentId ?: 0L]?.name
        ?: if (t.type == TxnType.INCOME) "收入" else "支出"
}

internal fun txnSubtitle(
    t: Txn,
    accById: Map<Long, Account>,
    /** N38：这笔账单的标签名（列表统一从 vm.txnTagMap 取，默认空表示不展示标签） */
    tags: List<String> = emptyList()
): String {
    val time = DateFmt.friendly(t.dateMillis)
    // v2.37.0：商家紧跟在时间后面 —— 「几点、在哪家店」是同一类上下文，
    // 备注排在它后面（备注最多、也最不重要）
    val head = if (t.merchant.isNotBlank()) "$time · ${t.merchant}" else time
    val base = if (t.note.isNotBlank()) "$head · ${t.note}" else head
    // 有报销 / 退款时，把原价与退款额也写在副标题里（列表金额显示的是实计）
    val withRefund = if (Repository.hasRefund(t)) {
        base + " · 原价 ¥" + Money.text(t.amountCents) + " 退款 ¥" + Money.text(t.refundCents)
    } else base
    // 标签追加在最后（单行省略号已在列表里，最长只显示 3 个）
    val trail = Repository.tagTrail(tags)
    return if (trail.isEmpty()) withRefund else "$withRefund · $trail"
}

/**
 * 账户名占位（N35）：账户被删除但账单选择「保留」时，账单里的 accountId 仍然保留，
 * 这时查不到账户对象，统一显示「已删除账户」而不是空白，避免看起来像「凭空消失」。
 *
 * v2.53.0：账户是软删，名字其实一直在库里 —— 传入的 [accById] 现在含回收站账户
 * （`vm.accountsWithDeleted`），命中软删的渲染成「工资卡（已删除）」。
 * 只有 id 真的悬空（老数据 / 手工改库）才落回「已删除账户」。
 */
internal fun accountLabel(accById: Map<Long, Account>, id: Long): String = when {
    id == 0L -> ""
    else -> accById[id]?.let { if (it.deletedAt > 0L) it.name + "（已删除）" else it.name }
        ?: "已删除账户"
}

internal fun txnBottomRight(t: Txn, accById: Map<Long, Account>): String = when (t.type) {
    TxnType.TRANSFER ->
        accountLabel(accById, t.accountId).ifBlank { "?" } + " → " +
            accountLabel(accById, t.transferToAccountId).ifBlank { "?" }
    // v2.16.2：傻瓜模式记的账没有账户，别显示成空白
    else -> if (t.accountId == 0L) "未指定账户" else accountLabel(accById, t.accountId)
}

internal fun displayAmount(t: Txn): Long = when (t.type) {
    TxnType.EXPENSE -> -Repository.effectiveCents(t)
    TxnType.INCOME -> Repository.effectiveCents(t)
    TxnType.TRANSFER -> t.amountCents
    TxnType.LEND_BORROW -> if (t.direction == Direction.LEND) -t.amountCents else t.amountCents
}

// M10：账单金额颜色统一走 CatStyle.kt 的共享函数 amountColor(t)（不计入收支 → 灰色）。

/**
 * 账本切换（首页左上角账本名 / ∨）：选中即切换，首页账本名、结余与账单列表都会重新按新账本查，
 * 选择会持久化（重启后仍是这个账本）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LedgerSwitchSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val ledgers by vm.ledgers.collectAsStateWithLifecycle()
    val currentId by vm.currentLedgerId.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun close() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardWhite
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Text("切换账本", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text("各账本的账单、账户、分类与周期规则完全隔离", fontSize = TypeScale.caption, color = Sub)
            Spacer(Modifier.height(10.dp))
            ledgers.forEach { l ->
                val on = l.id == currentId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(ContShapes.of(Radius.md))
                        .background(if (on) PrimaryBg else Color.Transparent)
                        .clickable {
                            vm.switchLedger(l.id)
                            close()
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        l.name,
                        fontSize = TypeScale.body,
                        color = if (on) Primary else Sub2,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                    )
                    Spacer(Modifier.weight(1f))
                    if (on) {
                        Icon(Icons.Rounded.Check, null, tint = Primary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/**
 * 预算卡里「还剩 / 超了」那半句。
 *
 * 分类预算与时段预算页共用：`占月度 · 剩 320` / `独立 · 超 120`。
 * 为什么不写成整句：卡宽只有 160dp，11sp 下这句再长就会把数字挤成省略号。
 */
private fun budgetLeftText(used: Long, total: Long): String =
    if (used > total) "超 " + amountText(used - total) else "剩 " + amountText(total - used)
