package com.qingjizhang.app.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.layout.offset
import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.foundation.Canvas
import com.qingjizhang.app.data.AccountType
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.qingjizhang.app.ui.components.*
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.qingjizhang.app.ui.theme.LocalSubtitleStyle
import com.qingjizhang.app.ui.theme.LocalTitleStyle
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.KeySound
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.TxnListSpec
import com.qingjizhang.app.vm.applySavedSearch
import com.qingjizhang.app.vm.createDemoLedger
import com.qingjizhang.app.vm.dismissImportReport
import com.qingjizhang.app.vm.openTxnList
import com.qingjizhang.app.vm.purgeExpiredTrash
import com.qingjizhang.app.vm.reorderAccounts
import com.qingjizhang.app.vm.AppToast
import com.qingjizhang.app.vm.ToastAction
import com.qingjizhang.app.vm.ToastTone
import com.qingjizhang.app.vm.undoQuickAdd
import com.qingjizhang.app.vm.switchLedger
import com.qingjizhang.app.vm.toast
import com.qingjizhang.app.vm.undoDelete
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 鼓起 / 滑动 / 落回三段的时长（ms）。
 *
 * v2.19.5：落回变短（150→120）且曲线改成「一开始就动」。
 * 之前 FallEase 是 (0.45, 0, 0.25, 1) —— 前 40% 时间几乎不动，
 * 视觉上就是「珠子亮着杵在那，然后突然没了」，被感知成卡顿。
 * v2.19.6：落回回到 170ms —— 上次为了治「延迟感」压到 120，结果太赶，
 * 120ms 里要同时完成「缩小 + 染色 + 淡出」，每一帧都在变，反而像跳帧。
 */
private const val PILL_RISE_MS = 160
private const val PILL_SLIDE_MS = 230
private const val PILL_FALL_MS = 190

/** 鼓起：Material 的 emphasized-decelerate，起步利落、尾段极缓，不会「硬弹出来」 */
private val RiseEase = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
/** 滑动：同样的减速型，但更平缓——行程长，不需要前段那么急 */
private val SlideEase = CubicBezierEasing(0.2f, 0.9f, 0.24f, 1f)
/**
 * 落回：**快起、缓停**。
 * 选中块是被「按回槽里」的，动作起点应该利落（0.25 就已经走掉一半），
 * 尾段用 0.2 的缓出沉住。v2.19.6 用的 (0.35, 0, 0.22, 1) 是慢起型，
 * 那是按「淡出」设计的；现在改成几何塌陷，慢起就变成「先愣一下」。
 */
private val FallEase = CubicBezierEasing(0.25f, 0f, 0.2f, 1f)

object Routes {
    const val HOME = "home"
    const val ACCOUNTS = "accounts"
    const val OVERVIEW = "overview"
    const val SETTINGS = "settings"
    const val CATEGORIES = "categories"
    const val BACKUP = "backup"
    const val RECURRING = "recurring"
    const val LEDGERS = "ledgers"
    const val RECURRING_EDIT = "recurring_edit"
    const val DETAIL = "detail"
    const val SEARCH = "search"
    const val TXN_LIST = "txn_list"
    const val RECYCLE = "recycle"
    const val CSV_IMPORT = "csv_import"
    const val HELP = "help"

    /** v2.95.0：自启动 / 后台保活引导页 */
    const val AUTOSTART = "autostart"
    const val ACCOUNT_MONTHLY = "account_monthly"

    /** v2.76.0：投资理财账户详情（持仓视图），与逐月流水同一入口按账户类型分叉 */
    const val INVEST_ACCOUNT = "invest_account"

    /** v2.76.2：单只持仓详情（更新净值 / 分红 / 卖出） */
    const val HOLDING_DETAIL = "holding_detail"
    const val ACCOUNT_EDIT = "account_edit"
    const val ACCOUNT_SORT = "account_sort"

    /** v2.91.0：卡面页 —— 整页一叠卡，从账户页右上角第四颗按钮进 */
    const val ACCOUNT_CARDS = "account_cards"
    const val AR_AP = "ar_ap"
    /** v2.39.0 · §10：洞察全文页 */
    const val INSIGHT = "insight"
    /** v2.42.0 · §8.6：记账模板管理 */
    const val TEMPLATES = "templates"
    /** v2.62.0：预算中心（总预算 + 分类预算 + 时段预算） */
    const val BUDGET = "budget"

    /** v2.64.0：攒钱计划页 */
    const val SAVING = "saving"

    /** v2.69.0：报销管理（中心页 + 确认页） */
    const val REIMBURSE = "reimburse"
    const val REIMBURSE_NEW = "reimburse_new"

    /** v2.99.0：余额推演页（09 台账「余额推演图」，独立页） */
    const val FORECAST = "forecast"
}

private val mainRoutes = setOf(Routes.HOME, Routes.ACCOUNTS, Routes.OVERVIEW)

@Composable
fun AppRoot(
    vm: AppViewModel,
    /** 从通知 / 桌面小组件进来的动作：quick_add（记一笔）、recurring（周期记账）、budget（预算设置） */
    action: String? = null,
    /** 模板记账小组件带进来的分类 id（N34）：action = quick_add 时用它预选分类 */
    actionCategoryId: Long = 0L,
    /** v2.42.0：模板记账小组件带来的模板 id */
    actionTemplateId: Long = 0L,
    onActionHandled: () -> Unit = {}
) {

    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val showChrome = route in mainRoutes

    // v2.89.0：三个主 Tab 之间切换的唯一入口（底栏 + 首页右上箭头共用）。
    //
    // 出问题的是「首页 → 总览 → 点底栏回首页」：
    // 进总览走的是裸 `navigate(OVERVIEW)`，栈是 [HOME, OVERVIEW]；按底栏时
    // `popUpTo(HOME) { saveState }` 先把总览弹掉、再 push 一个首页。
    // 只要这条链上有一步的锚点不在栈上（从通知 / 小组件 / 二级页直接落到总览就会），
    // 导航就静默失败 —— 表现正是「底栏看得见，点了一点反应没有」。
    //
    // 现在反过来：**栈里已经有这一页就直接回退**（复用 entry，滚动位置和页面状态都在），
    // 没有才新建。popBackStack 找不到会返回 false，不必靠 try/catch 猜。
    val navToMainTab: (String) -> Unit = { target ->
        if (target != route) {
            val exists = runCatching { nav.getBackStackEntry(target) }.isSuccess
            if (exists) nav.popBackStack(target, inclusive = false)
            else nav.navigate(target) { launchSingleTop = true }
        }
    }

    val context = LocalContext.current

    // v2.86.1：App 挂在后台过夜、第二天回到前台时，把「今天」推进到新的一天。
    // 不做这件事的话，首页「今日支出」、总览区间、预算剩余天数会一直停在昨天，
    // 直到用户手动切一次区间或重启 App（见 AppViewModel.onAppResumed）。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.onAppResumed()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // N39：记一笔的「＋」按钮也带按键音，与记一笔页内的按键共用同一个开关
    val keySoundOn by vm.keySound.collectAsStateWithLifecycle()
    val keyDing = rememberKeySound(keySoundOn)

    // 首页（或导航栈已空）再按返回：走系统默认行为退出 App，避免把 home 也弹出导致白屏
    BackHandler(enabled = route == null || route == Routes.HOME) {
        (context as? Activity)?.finish()
    }

    /** 二级页统一返回：栈里还有就出栈；万一栈空了也稳定回到首页，不出现白屏 */
    fun safeBack() {
        if (!nav.popBackStack()) {
            nav.navigate(Routes.HOME) {
                popUpTo(nav.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    // v2.44.0 · IA 重整：抽屉已删除（见下方 ModalNavigationDrawer 处的说明）。
    // 原来这里的 drawerState 一并去掉，账本切换改由「点标题 → LedgerSwitchSheet」承担。
    // v2.17.1：底栏 / FAB 的液态玻璃采样源。挂在 NavHost 上（内容层），
    // 玻璃面用 drawBackdrop 从这块图层取景，做真正的折射（lens）。
    //
    // 先铺一层 Bg 再画内容：页面里透明的地方如果直接采样，玻璃里会出现「透明洞」。
    // 图层只记录 NavHost —— 底栏和 FAB 是它的兄弟节点、画在上面，所以不会自己采样自己
    // （玻璃套玻璃会让 RenderThread 崩）。
    val bgColor = Bg
    val backdrop = rememberLayerBackdrop {
        drawRect(bgColor)
        drawContent()
    }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // 液态玻璃总开关（v2.27.0）：关掉后全 App 的玻璃面统一切成实心卡片 = 普通界面
    val glassEnabled by vm.glassEnabled.collectAsStateWithLifecycle()
    // v2.28.0：底栏与卡片各自独立一格。底栏常驻（每帧采样），卡片只在你操作时存在，
    // 性能代价差得远，所以分开给开关
    val glassBar by vm.glassBar.collectAsStateWithLifecycle()
    val glassCard by vm.glassCard.collectAsStateWithLifecycle()
    // 动效档位（v2.30.0）：关闭 / 精简 / 标准 / 完整。老的「减少动效」布尔已在 VM 里迁移过来
    val motionLevel by vm.motionLevel.collectAsStateWithLifecycle()
    val reduceEffects by vm.reduceEffects.collectAsStateWithLifecycle()
    // v2.21.0：底栏选中态三档（0 互变 / 1 常驻玻璃珠 / 2 常驻淡阴影），设置 → 外观 里切换
    val beadMode by vm.bottomBeadMode.collectAsStateWithLifecycle()
    // v2.58.0：顶栏标题字体（经典 / 墨阶 / 流光 / 书刊），设置 → 外观 → 顶栏标题
    val titleStyle by vm.titleStyle.collectAsStateWithLifecycle()
    // v2.61.0：小标题写法（竖线 / 小标 / 衬线 / 胶囊），设置 → 外观 → 小标题
    val subtitleStyle by vm.subtitleStyle.collectAsStateWithLifecycle()

    // v2.9.0：全新安装的首启三屏引导（老用户 prefs 非空，直接跳过）
    val onboarded by vm.onboarded.collectAsStateWithLifecycle()
    if (!onboarded) {
        OnboardingScreen(
            onDone = { vm.finishOnboarding() },
            onTryDemo = {
                vm.createDemoLedger()
                vm.finishOnboarding()
            }
        )
        return
    }

    // v2.11.0：滚动状态由底栏（收缩）与顶栏（玻璃浮现）共用
    val chromeCollapsed = remember { mutableStateOf(false) }
    // v2.22.0 引入三档玻璃效果（Full / LensOff / Fake）；v2.25.0 改为「用户可选 + 自动兜底」，
    // 自动判定只在连续 24 秒持续掉帧时降一档，且不写盘（重启从完整档重试）。
    val glassPerf = rememberGlassPerfState()
    GlassPerfWatcher(glassPerf)
    // v2.26.0：跨页面弹「真折射」玻璃浮层的通道。
    // 页面只能通过 LocalGlassOverlay 说「弹这个」，真正绘制在下面 Box 里、NavHost 之后完成。
    // 原因见 GlassOverlay.kt 顶部：画在 NavHost 那块 layer 内部 = 自己采自己 = native 崩。
    val glassOverlay = remember { GlassOverlayController() }
    // v2.37.0：主窗口根 View。AppDialog / 删除确认这些「想走玻璃浮层」的弹窗拿它
    // 和自己所在的 rootView 比一下 —— 不一致说明自己在 ModalBottomSheet / Dialog 这类
    // 独立窗口里，浮层会被那个窗口盖住，必须落回系统 Dialog。
    val mainWindowRoot = LocalView.current.rootView
    // v2.99.0：主题色整页圆形扩散（09 台账 #9）。设置页只管发请求，
    // 抓旧主题快照 + 挖圆洞都在下面的 ThemeRevealHost 里做。
    val themeReveal = remember { ThemeRevealController() }
    CompositionLocalProvider(
        LocalMainWindowRoot provides mainWindowRoot,
        LocalGlassEnabled provides glassEnabled,
        // v2.28.0：两个「面」的独立开关。这里下发的是**合成值**（总开关 && 分开关），
        // 所以 liquidGlass 里只看这一个就行；设置页那两格显示的是分开关自己的原始值。
        //
        // v2.75.0：新拟态主题下**强制关闭卡片玻璃**。新拟态的卡片是「与底色同色的浮雕」，
        // 一旦叠上玻璃白膜就变成另一种材质，两种语言打架；底栏不受影响（它是悬浮胶囊）。
        LocalGlassBar provides (glassEnabled && glassBar),
        LocalGlassCard provides (glassEnabled && glassCard && !IsNeumorph),
        // v2.30.0：动效档位下发。所有自绘动画（按压 / 展开收起 / 箭头旋转）都从这里取 spec，
        // 所以设置页改一档，全站立刻跟着变。
        LocalAppMotion provides remember(motionLevel) { AppMotion(motionLevel) },
        LocalReduceEffects provides reduceEffects,
        LocalChromeCollapsed provides chromeCollapsed,
        // v2.58.0：顶栏标题样式。走 CompositionLocal 而不是给 TopBar 加参数 ——
        // 标题渲染点在 TopBar 内部，而 TopBar 有十来处调用点，全都只是「透传」
        LocalTitleStyle provides titleStyle,
        LocalSubtitleStyle provides subtitleStyle,
        // ⚠️ v2.22.1 血泪教训：**绝不能**把 `backdrop` 从这里 provide 出去。
        //
        // 这个 backdrop 采的正是 NavHost 自己那块图层（下面 `Modifier.layerBackdrop(backdrop)`）。
        // 页面内的控件画在这块图层**内部**，一旦通过 CompositionLocal 拿到它，就变成
        // 「图层里的东西去采样包含自己的图层」——采样递归，RenderThread 直接崩，
        // 而且崩在 native 层，logcat 抓不到 Java 堆栈，表现就是「切页闪退、没日志」。
        //
        // 所以 LocalGlassBackdrop 保持默认 null：真折射只给**图层外面**的浮层
        // （底栏 / FAB / 抽屉），页面内控件走仿制路径。想让页面内也有真折射，
        // 正确做法是给那一页单独套一层内部 layerBackdrop 再 provide 它，不能复用这个。
        LocalGlassPerf provides glassPerf.level,
        LocalGlassOverlay provides glassOverlay,
        LocalThemeReveal provides themeReveal
    ) {
    // v2.30.0：页面转场时长跟随动效档位（NavHost 的 enterTransition lambda 不是 Composable，
    // 所以必须在这里先取出来）
    val navMotion = LocalAppMotion.current

    // v2.98.0 · **全 App 唯一的通知出口**（见 AppToast）。
    //
    // 放哪儿弹由这里说了算，业务代码只说「发生了什么」：
    // · 首页 → 顶部液态玻璃胶囊（压在月结条那一行，不碰右上角三颗按钮）
    // · 其它页 → 底部提示条（顶上压一条会挡住人家正在看的东西）
    //
    // 底部那条用独立协程弹：`showSnackbar` 会挂起到用户点掉为止，
    // 直接在 collect 里调会把后面来的通知全堵在缓冲区里（连着删三笔会慢半拍）。
    val noticeScope = rememberCoroutineScope()
    var topToast by remember { mutableStateOf<AppToast?>(null) }
    /** 首页「月结条」那一行的顶（dp）。0 = 还没量到 */
    var toastAnchor by remember { mutableFloatStateOf(0f) }
    val routeNow by rememberUpdatedState(route)
    // 通知右侧那个动作：撤销删除 / 撤销随手记。两条路径各回各的库
    val runToastAction: (AppToast) -> Unit = { n ->
        when (val a = n.action) {
            is ToastAction.UndoDelete -> vm.undoDelete(a.ids)
            is ToastAction.UndoQuickAdd -> vm.undoQuickAdd(a.txnId)
            null -> Unit
        }
    }
    LaunchedEffect(Unit) {
        vm.toasts.collect { n ->
            if (routeNow == Routes.HOME) {
                topToast = n
            } else {
                noticeScope.launch {
                    // 新通知来了就把上一条顶掉，别让两条叠着排队
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val r = snackbarHostState.showSnackbar(
                        message = n.text,
                        actionLabel = if (n.hasAction) n.actionLabel else null,
                        withDismissAction = false,
                        duration = if (n.tone == ToastTone.Error) SnackbarDuration.Long else SnackbarDuration.Short
                    )
                    if (r == SnackbarResult.ActionPerformed) runToastAction(n)
                }
            }
        }
    }

    // 打开 App 时顺手清理回收站里超过 30 天的记录
    LaunchedEffect(Unit) { vm.purgeExpiredTrash() }

    // v2.11.0：换页面就复位滚动状态（否则从首页滚下去进设置，设置页顶栏也是玻璃）
    LaunchedEffect(backStackEntry) { chromeCollapsed.value = false }

    // 首帧之后才启动后台监听（构造期启动会读到还没赋值的 StateFlow）
    LaunchedEffect(Unit) { vm.startBackgroundObservers() }

    // v2.11.6：统一消费「打开账单明细」这类导航请求。
    // VM 只负责发（openTxnList 里 tryEmit），这里统一跳——调用方不用再自己 navigate。
    LaunchedEffect(Unit) {
        vm.navRequests.collect { route ->
            // 冷启动头几帧 NavHost 还没挂图，直接 navigate 会抛异常
            if (nav.currentDestination == null) nav.currentBackStackEntryFlow.first()
            nav.navigate(route) { launchSingleTop = true }
        }
    }

    // 自检版：确认首帧组合成功（写到「下载/Lumo日志」）
    LaunchedEffect(Unit) { com.qingjizhang.app.util.BootLog.log(context, "AppRoot 首帧组合成功") }

    var addSheet by remember { mutableStateOf<AddSheetRequest?>(null) }
    // v2.16.2：傻瓜模式（设置里开）与「补账户」面板
    val simpleModeOn by vm.simpleMode.collectAsStateWithLifecycle()
    var simpleSheet by remember { mutableStateOf(false) }
    var showUnassigned by remember { mutableStateOf(false) }
    // 记一笔的入口：傻瓜模式走极简页面，否则还是完整面板
    fun openEntry(type: TxnType) {
        if (simpleModeOn) simpleSheet = true else addSheet = AddSheetRequest(initialType = type)
    }
    var lastType by remember { mutableStateOf(com.qingjizhang.app.data.TxnType.EXPENSE) }
    // F56：首页账单多选时收起悬浮加号，否则会盖住底部操作栏的「完成」
    var homeMultiActive by remember { mutableStateOf(false) }
    // v2.8.0：一句话记账（Beta，默认关，需在「设置 → 高级功能」打开）
    val advArApOn by vm.advArAp.collectAsStateWithLifecycle()

    // 桌面小组件 / 通知 / 快捷方式进来的动作（v2.10.0 抽到 AppIntents.kt）
    WidgetActionsEffect(
        action = action,
        actionCategoryId = actionCategoryId,
        actionTemplateId = actionTemplateId,
        nav = nav,
        vm = vm,
        onQuickAdd = { cid, tid -> addSheet = AddSheetRequest(initialCategoryId = cid, initialTemplateId = tid) },
        onActionHandled = onActionHandled
    )

    // 导入结果：说清楚进来了几笔、哪几行没进来
    val importReport by vm.importReport.collectAsStateWithLifecycle()

    // 启动屏 / 深色模式是深底，状态栏图标要用白色；浅色主界面用深色图标
    LightStatusBar(light = !IsDarkTheme)


    /**
     * v2.44.0 · IA 重整（PRD §2.3）：**删掉侧边抽屉**。
     *
     * 理由（当时抽屉 6 项）：
     * - 账本切换 → 点首页标题就弹 [LedgerSwitchSheet]，抽屉里那份是重复的；
     * - 搜索 → 首页顶栏 🔍；
     * - 应收应付 → 首页顶栏那本「书」图标，后来挪到账户页「往来款」卡；
     * - 数据备份与恢复 → 设置 → 数据；
     * - 帮助与反馈 → 设置 → 关于。
     *
     * 也就是说抽屉里只有「设置」是独有的，而设置正是抽屉本身的出口 ——
     * 它是一层不新增任何东西的中间层。现在改成：底栏 3 Tab → 顶栏 3 按钮 → 设置页（唯一总目录）。
     * 「智能账单」（已存筛选）也跟着搬进搜索页，那里才是它语义上的家。
     */
    Box(Modifier.fillMaxSize()) {
        // P1 液态玻璃：底栏改成「悬浮胶囊 + 真实背景模糊」（对齐参考视频）。
        // 关键：底栏不再是 Scaffold 的 bottomBar —— 内容区延伸到屏幕最底部，
        // 列表滚动时内容会从胶囊底下穿过，毛玻璃才有东西可模糊；
        // 末尾留白交给各页面自己的 contentPadding / 底部 Spacer。
        Scaffold(
            containerColor = Bg,
            // v2.67.0 · **内容从屏幕最顶上开始（edge-to-edge 沉浸）**。
            //
            // 以前用默认的 systemBars 内边距，页面内容从状态栏下沿（32dp）才起笔：
            // 状态栏那 32dp 是 Scaffold 的纯底色，顶栏那一段是「模糊 + 雾」。
            // 两块即使同一个色值，模糊和雾的透明度差别也会在 32dp 处留一条横向接缝
            // —— 前两版一直在调雾的浓度 / 渐入曲线，方向就错了：**只要那里存在一个"交界"，
            // 就永远能调出一条线**。厘米记账的做法是不存在交界：顶栏材质从屏幕第一行就开始了。
            //
            // 所以这里只保留底部 inset（悬浮底栏 + FAB 要坐在导航栏上方，那块不能丢），
            // 顶部交给 [TopBar] / [BackTopBar] 自己吃状态栏高度（它们把雾和模糊一起铺到 y=0）。
            contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Bottom),
            // 全 App 统一的自定义提示条：容器/文字都取主题语义色，深浅两套主题下都不会再出现系统默认的黑底。
            // 浅色下 = 深墨底 + 白字；深色下 = 浅底 + 深墨字，两种都保证对比度，不会「黑底黑字」。
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = ContShapes.of(Radius.lg),
                        containerColor = Ink,
                        contentColor = CardWhite,
                        actionColor = Primary,
                        // v2.5.2：底栏是覆盖层，提示条要抬到它上面，否则被玻璃胶囊挡住
                        modifier = Modifier.padding(
                            bottom = if (showChrome && !homeMultiActive) FLOATING_BAR_HEIGHT else 0.dp
                        )
                    )
                }
            },
            floatingActionButton = {
                if (showChrome && !homeMultiActive) {
                    val fabTouch = rememberInteractiveGlass()
                    // 整个「小圆 + 加号」一摞一起上移，避开悬浮底栏。
                    // ⚠️ 偏移必须加在 Column 上：只给加号加偏移的话，加号会向上滑压住
                    // 小圆（v2.8.2 修复，用户截图反馈两者重合）。
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.offset(y = -(FLOATING_BAR_HEIGHT + 6.dp))
                    ) {
                        FloatingActionButton(
                            onClick = {
                                // N39：加号点击沿用「记一笔」音效
                                keyDing(KeySound.Scene.ENTER)
                                openEntry(lastType)
                            },
                            // v2.11.0：Thick 档玻璃——品牌色几乎实心，靠内高光与双层边缘表达厚度
                            containerColor = Color.Transparent,
                            contentColor = OnPrimary,
                            shape = CircleShape,
                            elevation = FloatingActionButtonDefaults.elevation(
                                defaultElevation = 0.dp,
                                pressedElevation = 0.dp,
                                focusedElevation = 0.dp,
                                hoveredElevation = 0.dp
                            ),
                            modifier = Modifier
                                // v2.18.0：按下时亮斑跟手（不消费事件，点击仍归 FAB）
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val d = awaitFirstDown(requireUnconsumed = false)
                                        fabTouch.down(d.position)
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            val ch = ev.changes.firstOrNull { it.id == d.id } ?: break
                                            if (!ch.pressed) break
                                            fabTouch.move(ch.position)
                                        }
                                        fabTouch.release()
                                    }
                                }
                                .liquidGlass(
                                    level = GlassLevel.Thick,
                                    shape = CircleShape,
                                    accent = Primary.copy(alpha = 0.82f),
                                    round = true,
                                    // v2.17.1：真折射 + 色散，边缘会带一圈极细的彩虹
                                    backdrop = backdrop,
                                    pointer = fabTouch,
                                    pointerLight = 0.26f,
                                    // v2.28.0：加号和底栏一起归「底栏玻璃」那个开关
                                    area = GlassArea.Bar
                                )
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "记一笔", modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }
        ) { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    // v2.11.4：底栏不再采样背景，这里也就不需要取样源了
                    // （保留注释方便以后想恢复真模糊时找回）
            ) {
                NavHost(
                    navController = nav,
                    startDestination = Routes.HOME,
                    // v2.17.1：内容层录成一块图层，底栏 / FAB 的玻璃从这里取景
                    modifier = Modifier.layerBackdrop(backdrop),
                    // M8：页面切换统一走快速过渡（默认是 700ms 渐隐，切页有明显等待感）
                    // v2.30.0：时长跟随动效档位，「关闭」档下时长为 0 = 直接切
                    enterTransition = { Motion.enter(navMotion) },
                    exitTransition = { Motion.exit(navMotion) },
                    popEnterTransition = { Motion.popEnter(navMotion) },
                    popExitTransition = { Motion.popExit(navMotion) }
                ) {
                    composable(Routes.HOME) {
                        HomeScreen(
                            vm = vm,
                            onAddEntry = { openEntry(lastType) },
                            onOpenUnassigned = { showUnassigned = true },
                            onOpenTxn = { nav.navigate(Routes.DETAIL + "/" + it) },
                            // v2.82.0：首页「更多明细」给的是**全部账单**（原来只给本月，
                            // 而旁边那句「共 N 笔」是整本账的总数，数字和列表对不上）
                            onOpenMonthTxns = {
                                vm.openTxnList(TxnListSpecs.all())
                            },
                            // v2.88.0：月度行右侧箭头 → 总览（底栏那颗 tab 的同一个目的地）
                            onOpenStats = { navToMainTab(Routes.OVERVIEW) },
                            // v2.88.0：日牌堆点卡面 → 那一天的账单明细
                            onOpenDay = { millis ->
                                vm.openTxnList(TxnListSpecs.day(DateFmt.dateOf(millis)))
                            },
                            onOpenSearch = { nav.navigate(Routes.SEARCH) },
                            onOpenRecurring = { nav.navigate(Routes.RECURRING) },
                            // v2.44.0 · IA：设为主页顶栏第三个图标，替代原来的「应收应付」（那个挪去账户页了）
                            onOpenSettings = { nav.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                            // 锚点菜单里的两条二级捷径（抽屉删掉后由它们补上）
                            onOpenBackup = { nav.navigate(Routes.BACKUP) { launchSingleTop = true } },
                            onOpenHelp = { nav.navigate(Routes.HELP) { launchSingleTop = true } },
                            // F56：多选时收起悬浮加号
                            onMultiActive = { homeMultiActive = it },
                            // v2.39.0 · §10：通知面板里的「看洞察」
                            onOpenInsight = { nav.navigate(Routes.INSIGHT) { launchSingleTop = true } },
                            // v2.49.0：通知里「往来款挂太久」直接进应收应付
                            onOpenArAp = { nav.navigate(Routes.AR_AP) { launchSingleTop = true } },
                            // v2.62.0：首页预算卡点进来是预算中心，不再直接跳设置
                            onOpenBudget = { nav.navigate(Routes.BUDGET) { launchSingleTop = true } },
                            onOpenSaving = { nav.navigate(Routes.SAVING) { launchSingleTop = true } },
                            // v2.67.0：模块带里的借贷卡 → 借贷明细（和账户页往来款卡同一个下钻）
                            onOpenLend = { vm.openTxnList(TxnListSpecs.lendAll()) },
                            // v2.69.0：模块带里的报销卡 → 报销管理
                            onOpenReimburse = { nav.navigate(Routes.REIMBURSE) { launchSingleTop = true } },
                            // v2.97.0：随手记「编辑 ›」→ 管理页（与设置里同一个入口，同一份数据）
                            onOpenQuickManage = { nav.navigate(Routes.TEMPLATES) { launchSingleTop = true } },
                            // v2.97.0：不能一键落库的随手记 → 打开面板并套用它，由用户补齐
                            onOpenTemplate = { id -> addSheet = AddSheetRequest(initialTemplateId = id) },
                            // v2.98.0：首页上报「月结条那一行」的顶 —— 顶部通知就落在这条线上，
                            // 不再压在标题上（那样会和右上角三颗玻璃按钮打架）
                            onToastAnchor = { toastAnchor = it }
                        )
                    }
                    composable(Routes.BUDGET) {
                        BudgetCenterScreen(
                            vm = vm,
                            onBack = { safeBack() },
                            // 预警线 / 超支提醒仍在设置里（它们属于提醒，不属于额度）
                            onOpenSettings = { nav.navigate(Routes.SETTINGS) { launchSingleTop = true } }
                        )
                    }
                    composable(Routes.SAVING) {
                        SavingScreen(vm = vm, onBack = { nav.popBackStack() })
                    }
                    composable(Routes.REIMBURSE) {
                        ReimburseScreen(
                            vm = vm,
                            onBack = { nav.popBackStack() },
                            onCreate = { nav.navigate(Routes.REIMBURSE_NEW) { launchSingleTop = true } },
                            onOpenTxn = { nav.navigate(Routes.DETAIL + "/" + it) }
                        )
                    }
                    composable(Routes.REIMBURSE_NEW) {
                        ReimburseConfirmScreen(
                            vm = vm,
                            onBack = { nav.popBackStack() },
                            onDone = { nav.popBackStack() }
                        )
                    }
                    composable(Routes.AR_AP) {
                        // N43 / 修正 1：记账本图案直接进入应收应付（临时预算规划已下线）
                        ArApScreen(
                            vm = vm,
                            onBack = { safeBack() },
                            // 修正 2：新增应收 / 应付复用「记一笔」页面，只是保存进应收应付表
                            onAddEntry = { dir ->
                                addSheet = AddSheetRequest(initialArAp = dir)
                            },
                            // F53：编辑已有应收 / 应付，同样复用「记一笔」页面
                            onEditEntry = { item ->
                                addSheet = AddSheetRequest(editingArAp = item)
                            }
                        )
                    }
                    composable(Routes.SEARCH) {
                        SearchScreen(
                            vm = vm,
                            onBack = { safeBack() },
                            onOpenTxn = { nav.navigate(Routes.DETAIL + "/" + it) },
                            // N54：搜索命中标签 → 该标签的账单列表
                        )
                    }
                    composable(Routes.TXN_LIST) {
                        TxnListScreen(
                            vm = vm,
                            onBack = { safeBack() },
                            onOpenTxn = { nav.navigate(Routes.DETAIL + "/" + it) }
                        )
                    }
                    composable(Routes.ACCOUNT_MONTHLY + "/{accountId}") { entry ->
                        val id = entry.arguments?.getString("accountId")?.toLongOrNull() ?: 0L
                        AccountMonthlyScreen(
                            vm = vm,
                            accountId = id,
                            onBack = { safeBack() },
                            onEdit = { nav.navigate(Routes.ACCOUNT_EDIT + "/" + id) },
                            onOpenTxn = { nav.navigate(Routes.DETAIL + "/" + it) }
                        )
                    }
                    composable(Routes.INVEST_ACCOUNT + "/{accountId}") { entry ->
                        val id = entry.arguments?.getString("accountId")?.toLongOrNull() ?: 0L
                        InvestAccountScreen(
                            vm = vm,
                            accountId = id,
                            onBack = { safeBack() },
                            onEditAccount = { nav.navigate(Routes.ACCOUNT_EDIT + "/" + id) },
                            // v2.76.1：持仓页顶栏留「账单」入口 —— 转账/买卖都记在逐月流水里，
                            // 万一账户被错分到这一页，用户也永远能找到自己的账单
                            onOpenMonthly = { nav.navigate(Routes.ACCOUNT_MONTHLY + "/" + id) },
                            // v2.76.2：点某只持仓 → 单只详情（更新净值 / 分红 / 卖出）
                            onOpenHolding = { nav.navigate(Routes.HOLDING_DETAIL + "/" + it) }
                        )
                    }
                    composable(Routes.HOLDING_DETAIL + "/{holdingId}") { entry ->
                        val id = entry.arguments?.getString("holdingId")?.toLongOrNull() ?: 0L
                        HoldingDetailScreen(
                            vm = vm,
                            holdingId = id,
                            onBack = { safeBack() }
                        )
                    }
                    composable(Routes.ACCOUNT_EDIT + "/{accountId}") { entry ->
                        val id = entry.arguments?.getString("accountId")?.toLongOrNull() ?: 0L
                        AccountEditScreen(
                            vm = vm,
                            accountId = id,
                            onBack = { safeBack() }
                        )
                    }
                    composable(Routes.ACCOUNT_SORT) {
                        val allAccounts by vm.accounts.collectAsStateWithLifecycle()
                        // A+A1：排序页按类型分组（顺序与账户页一致），所以要拿到本账本的类型列表
                        val typeList by vm.accountTypes.collectAsStateWithLifecycle()
                        val balances by vm.balances.collectAsStateWithLifecycle()
                        AccountSortScreen(
                            accounts = allAccounts,
                            accountTypes = typeList,
                            balanceOf = { id ->
                                balances.firstOrNull { it.account.id == id }?.balanceCents ?: 0L
                            },
                            onReorder = { vm.reorderAccounts(it) },
                            onBack = { safeBack() }
                        )
                    }
                    composable(Routes.ACCOUNTS) {
                        AccountsScreen(
                            vm = vm,
                            // v2.76.0：同一个入口按账户类型分叉——
                            // 投资理财账户进持仓视图，其余仍是逐月流水
                            onOpenAccount = { id ->
                                val acc = vm.accounts.value.firstOrNull { it.id == id }
                                    ?: vm.accountsUnfiltered.value.firstOrNull { it.id == id }
                                val route = if (acc != null && AccountType.isInvest(acc.type)) {
                                    Routes.INVEST_ACCOUNT
                                } else {
                                    Routes.ACCOUNT_MONTHLY
                                }
                                nav.navigate(route + "/" + id)
                            },
                            onEditAccount = { nav.navigate(Routes.ACCOUNT_EDIT + "/" + it) },
                            onAddAccount = { nav.navigate(Routes.ACCOUNT_EDIT + "/0") },
                            onSortAccounts = { nav.navigate(Routes.ACCOUNT_SORT) },
                            onOpenCards = { nav.navigate(Routes.ACCOUNT_CARDS) { launchSingleTop = true } },
                            onOpenForecast = { nav.navigate(Routes.FORECAST) { launchSingleTop = true } }
                        )
                    }
                    // v2.99.0：余额推演（09 台账「余额推演图」）。入口在账户页顶部一行
                    composable(Routes.FORECAST) {
                        BalanceForecastScreen(vm = vm, onBack = { safeBack() })
                    }
                    // v2.91.0：卡面页。账户页保持一行一个账户的简洁读法，
                    // 叠卡那套（整页一叠 / 点开抽出）挪到这一页，完全对标存根钱包页
                    composable(Routes.ACCOUNT_CARDS) {
                        AccountCardsScreen(
                            vm = vm,
                            onBack = { safeBack() },
                            onOpenAccount = { id ->
                                val acc = vm.accounts.value.firstOrNull { it.id == id }
                                    ?: vm.accountsUnfiltered.value.firstOrNull { it.id == id }
                                val route = if (acc != null && AccountType.isInvest(acc.type)) {
                                    Routes.INVEST_ACCOUNT
                                } else {
                                    Routes.ACCOUNT_MONTHLY
                                }
                                nav.navigate(route + "/" + id)
                            }
                        )
                    }
                    composable(Routes.OVERVIEW) {
                        OverviewScreen(
                            vm = vm,
                            onDrillDown = { spec -> vm.openTxnList(spec) },
                            // v2.40.0 · §5.4：下钻浮层里点某一笔 → 账单详情
                            onOpenTxn = { nav.navigate(Routes.DETAIL + "/" + it) },
                            onOpenRecurring = { nav.navigate(Routes.RECURRING) { launchSingleTop = true } },
                            onOpenInsight = { nav.navigate(Routes.INSIGHT) { launchSingleTop = true } }
                        )
                    }
                    composable(Routes.INSIGHT) {
                        InsightScreen(
                            vm = vm,
                            onBack = { safeBack() },
                            onDrillDown = { spec -> vm.openTxnList(spec) },
                            onOpenTxn = { nav.navigate(Routes.DETAIL + "/" + it) }
                        )
                    }
                    composable(Routes.HELP) {
                        HelpScreen(vm = vm, onBack = { safeBack() })
                    }
                    composable(Routes.AUTOSTART) {
                        AutostartGuideScreen(onBack = { safeBack() })
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            section = null,
                            onOpenSection = { key ->
                                nav.navigate(Routes.SETTINGS + "/" + key) { launchSingleTop = true }
                            },
                            vm = vm,
                            onBack = { safeBack() },
                            onOpenCategories = { nav.navigate(Routes.CATEGORIES) },
                            onOpenBackup = { nav.navigate(Routes.BACKUP) },
                            onOpenRecurring = { nav.navigate(Routes.RECURRING) },
                            onOpenTemplates = { nav.navigate(Routes.TEMPLATES) },
                            onOpenLedgers = { nav.navigate(Routes.LEDGERS) },
                            onOpenRecycle = { nav.navigate(Routes.RECYCLE) },
                            onOpenImportPreview = {
                                nav.navigate(Routes.CSV_IMPORT) { launchSingleTop = true }
                            },
                            onOpenHelp = { nav.navigate(Routes.HELP) { launchSingleTop = true } },
                            onOpenAutostart = { nav.navigate(Routes.AUTOSTART) { launchSingleTop = true } },
                            onOpenBudget = { nav.navigate(Routes.BUDGET) { launchSingleTop = true } },
                            onOpenSaving = { nav.navigate(Routes.SAVING) { launchSingleTop = true } },
                            onOpenReimburse = { nav.navigate(Routes.REIMBURSE) { launchSingleTop = true } },
                            // N54：标签管理里点标签 → 该标签的账单列表
                        )
                    }
                    composable(Routes.TEMPLATES) {
                        TemplateScreen(vm = vm, onBack = { safeBack() })
                    }
                    composable(Routes.RECYCLE) {
                        RecycleBinScreen(vm = vm, onBack = { safeBack() })
                    }
                    composable(Routes.CSV_IMPORT) {
                        CsvImportScreen(vm = vm, onBack = { safeBack() })
                    }
                    composable(Routes.SETTINGS + "/{section}") { entry ->
                        val key = entry.arguments?.getString("section")
                        SettingsScreen(
                            section = key,
                            onBack = { safeBack() },
                            vm = vm,
                            onOpenCategories = { nav.navigate(Routes.CATEGORIES) { launchSingleTop = true } },
                            onOpenBackup = { nav.navigate(Routes.BACKUP) { launchSingleTop = true } },
                            onOpenRecurring = { nav.navigate(Routes.RECURRING) { launchSingleTop = true } },
                            onOpenTemplates = { nav.navigate(Routes.TEMPLATES) { launchSingleTop = true } },
                            onOpenLedgers = { nav.navigate(Routes.LEDGERS) { launchSingleTop = true } },
                            onOpenRecycle = { nav.navigate(Routes.RECYCLE) { launchSingleTop = true } },
                            onOpenImportPreview = { nav.navigate(Routes.CSV_IMPORT) { launchSingleTop = true } },
                            onOpenHelp = { nav.navigate(Routes.HELP) { launchSingleTop = true } },
                            onOpenBudget = { nav.navigate(Routes.BUDGET) { launchSingleTop = true } },
                            onOpenSaving = { nav.navigate(Routes.SAVING) { launchSingleTop = true } },
                            onOpenReimburse = { nav.navigate(Routes.REIMBURSE) { launchSingleTop = true } },
                        )
                    }
                    composable(Routes.CATEGORIES) {
                        CategoryScreen(vm = vm, onBack = { safeBack() })
                    }
                    composable(Routes.BACKUP) {
                        BackupScreen(vm = vm, onBack = { safeBack() })
                    }
                    composable(Routes.RECURRING) {
                        RecurringListScreen(
                            vm = vm,
                            onBack = { safeBack() },
                            onEdit = { id -> nav.navigate(Routes.RECURRING_EDIT + "?ruleId=" + (id ?: -1L)) }
                        )
                    }
                    composable(Routes.LEDGERS) {
                        LedgersScreen(vm = vm, onBack = { safeBack() })
                    }
                    composable(Routes.RECURRING_EDIT + "?ruleId={ruleId}") { entry ->
                        val ruleId = entry.arguments?.getString("ruleId")?.toLongOrNull() ?: -1L
                        RecurringEditScreen(
                            vm = vm,
                            ruleId = ruleId.takeIf { it > 0L },
                            onBack = { safeBack() }
                        )
                    }
                    composable(Routes.DETAIL + "/{txnId}") { entry ->
                        val id = entry.arguments?.getString("txnId")?.toLongOrNull() ?: 0L
                        DetailScreen(vm = vm, txnId = id, onBack = { safeBack() })
                    }
                }
            }
        }
            // P1 液态玻璃：悬浮胶囊底栏画在内容之上（内容从它底下穿过 → 毛玻璃有东西可模糊）。
            // v2.5.2：多选时隐藏底栏——它现在是覆盖层，会把「已选 N 笔」操作条压住；
            // 多选本身是模态操作，隐藏导航栏更合理（加号也是同样的处理）
            if (showChrome && !homeMultiActive) {
                BottomBar(
                    current = route ?: Routes.HOME,
                    onSelect = { target -> navToMainTab(target) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                    backdrop = backdrop,
                    beadMode = beadMode
                )
            }
            // 玻璃浮层的绘制端：必须在 NavHost 之后（也就是它那块 layer 外面）。
            // 浮层要盖住底栏，所以放在这条语句之后。
            GlassOverlayHost(backdrop = backdrop, controller = glassOverlay)
            // v2.98.0 · 通知的绘制端：只在首页画，位置由首页上报的锚点决定（见 HomeScreen.onToastAnchor）。
            // 画在这里而不是页面里，是因为它要采 NavHost 那块图层 —— 画进去就是「自己采自己」= native 崩。
            if (route == Routes.HOME) {
                topToast?.let { n ->
                    key(n.id) {
                        Box(
                            Modifier
                                .align(Alignment.TopCenter)
                                // 锚点是月结条那一行的**中线**，胶囊按自己的高度上下居中压上去；
                                // 量不到（首页还没布局完）时退回状态栏下方
                                .padding(
                                    top = if (toastAnchor > 0f) toastAnchor.dp - GlassToastHeight / 2
                                    else 56.dp
                                )
                        ) {
                            GlassToast(
                                toast = n,
                                backdrop = backdrop,
                                // 点了动作就立刻收：撤销完还挂着一条「撤销」按钮是自相矛盾的
                                onAction = { runToastAction(n); topToast = null },
                                onDismiss = { topToast = null }
                            )
                        }
                    }
                }
            }
            // v2.99.0：主题色整页扩散的绘制端。**必须是根 Box 里的最后一句** ——
            // 它要盖住内容、底栏、玻璃浮层和通知，否则圆洞里露出来的会是旧主题的底栏。
            ThemeRevealHost(themeReveal)
        }   // Box：根容器（内容 + 悬浮底栏 + 玻璃浮层 + 通知 + 换肤扩散）

    if (simpleSheet) {
        SimpleEntryScreen(vm = vm, onDismiss = { simpleSheet = false })
    }
    if (showUnassigned) {
        UnassignedAccountScreen(vm = vm, onDismiss = { showUnassigned = false })
    }

    addSheet?.let { req ->
        AddEntrySheet(
            vm = vm,
            request = req,
            onDismiss = {
                lastType = req.editing?.type ?: req.initialType
                addSheet = null
            }
        )
    }

    // 导入结果：把「跳过的那几行 + 原因」直接摆出来，避免只看到「成功 0 笔」却不知道哪错了。
    //
    // v2.26.0：从系统 Dialog 换成玻璃浮层。它是纯展示 + 一个「知道了」，不弹键盘，
    // 正是 GlassOverlay 的适用范围（两者对比表见 GlassOverlay.kt）。
    // 换过来之后最大的区别：**玻璃边缘会把背后的账单列表吸进去**，
    // 而 AppDialog 那条路只能靠「窗口背景模糊 + 半透明白」，折射是假的。
    LaunchedEffect(importReport) {
        val r = importReport
        if (r == null) {
            glassOverlay.dismiss()
        } else {
            glassOverlay.show("import_report", onDismiss = { vm.dismissImportReport() }) {
                Text("导入结果", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(12.dp))
                Text(
                    if (r.skipped == 0) "成功导入 ${r.success} 笔账单。"
                    else "成功导入 ${r.success} 笔，跳过 ${r.skipped} 笔。",
                    fontSize = TypeScale.body,
                    color = Ink
                )
                if (r.details.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "没进来的原因：",
                        fontSize = TypeScale.sub,
                        color = Sub,
                        fontWeight = FontWeight.SemiBold
                    )
                    r.details.forEach { d ->
                        Text(
                            "· $d",
                            fontSize = TypeScale.sub,
                            color = Expense,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                if (r.skipped > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "提示：日期写成 2026-09-21，类型填 支出 / 收入 / 互转 / 借出 / 借入 即可；" +
                            "从 Excel 直接另存为 CSV 也行，GBK 编码、分号或 Tab 分隔都会自动识别。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        lineHeight = 17.sp
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    GlassButton("知道了", onClick = { vm.dismissImportReport() })
                }
            }
        }
    }
    }   // CompositionLocalProvider（P1 液态玻璃：减弱视觉效果）
}

@Composable
private fun LightStatusBar(light: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = light
        }
    }
}

/** 悬浮底栏总高度（胶囊 56 + 底部外边距）：FAB 抬升与页面留白都按它算 */
private val FLOATING_BAR_HEIGHT = 66.dp

/**
 * 悬浮液态玻璃底栏（P1，对齐参考视频）：
 * - **悬浮胶囊**：左右留 14dp、下方留 10dp（再叠系统导航栏 inset），四角全圆；
 * - **真折射玻璃**：内容从胶囊底下穿过，Backdrop 用 GPU 着色器采样后
 *   「着色 → 模糊 → 边缘向内挤压」，玻璃边缘会把背景吸进去（API 33+ 才有 lens，
 *   31/32 只有模糊；更低版本与「减弱视觉效果」时退化回不透明胶囊）；
 * - **选中态**（v2.18.0 第四步）：选中指示不再是「一层半透明色块」，而是一颗**独立的玻璃珠**——
 *   它采样 `combined(底栏玻璃, 页面内容)`，也就是折射「已经模糊过的底栏」，
 *   叠在玻璃上有真实的厚度与边缘挤压；手指按住时玻璃表面还会亮一团跟手的光；
 * - **拖动切换**：在底栏上左右滑，玻璃珠会追着手指走（高刚度 spring = 轻微滞后 = 阻尼感），
 *   松手吸附到最近的槽位并跳页；拖动时珠子会被拉宽 6%，像被手拽着。
 */
@Composable
private fun BottomBar(
    current: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = null,
    /** v2.21.0：选中态三档。0 = 阴影⇄玻璃珠互变（默认），1 = 常驻玻璃珠，2 = 常驻淡阴影 */
    beadMode: Int = 0
) {
    val items = listOf(
        Triple(Routes.HOME, "首页", Icons.Rounded.Home),
        Triple(Routes.ACCOUNTS, "账户", Icons.Rounded.AccountBalanceWallet),
        Triple(Routes.OVERVIEW, "总览", Icons.Rounded.PieChart)
    )
    // v2.11.0：滚动时收缩（56 → 50dp、内边距收紧），回到顶部再展开
    val collapsed by LocalChromeCollapsed.current
    val barHeight by animateDpAsState(
        targetValue = if (collapsed) 50.dp else 56.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "barHeight"
    )
    val barInset by animateDpAsState(
        targetValue = if (collapsed) 20.dp else 14.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "barInset"
    )
    val iconSize by animateDpAsState(
        targetValue = if (collapsed) 19.dp else 21.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "iconSize"
    )
    val pill = GlassShapes.Pill
    val dark = IsDarkTheme
    // 兜底（无折射）时的胶囊底色
    val pillColor = if (dark) Primary.copy(alpha = 0.22f) else PrimaryBg
    // 静止态那条「阴影」。
    // v2.19.6：从「14% 品牌色」改成**中性色**——浅色主题是淡黑，深色主题是淡白。
    // 原因是落回时最刺眼的一步不是「变大变小」，而是**色相突然出现**：
    // 珠子是透明的（透过它看到的是底栏的糊，近似无色），一落回就铺上一块品牌色，
    // 人眼对色相跳变极其敏感，无论时间轴怎么排都觉得「啪」一下子。
    // 换成中性色之后就只剩明度变化，看着是「影子淡出来」，而不是「颜色冒出来」；
    // 顺带静止态也不再像贴了一张彩色纸片，更像胶囊本身凹下去了一块。
    val shadeFill = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.055f)
    // v2.20.0：取消了那圈 1dp 描边。选中块现在是「一块压进玻璃里的影子」，
    // 描边会让它重新变成一张贴纸；影子的边界本来就该是虚的。
    // v2.11.6 对比度：选中态文字只有 11sp。直接用 Primary 时，
    // 蓝色约 3.6:1、绿色约 3.4:1（都不到 4.5），所以浅色往黑压 32%、深色往白提 32%。
    // v2.17.0：明黄主题亮度太高，压 32% 只有 3.9:1，改由主题层统一给出 PrimaryText（黄压 62%）。
    val selectedColor = PrimaryText

    // 手指在玻璃上的位置（跟手高光）
    val touch = rememberInteractiveGlass()

    // 珠子位置用 Animatable 自己管（不用 animateFloatAsState）：
    // 松手时 snapTo 到手指停下的位置再 animateTo 吸附；
    // 之前用 animateFloatAsState，手指每移动一帧就重启一次动画，跟手永远慢半拍。
    val pillX = remember { Animatable(0f) }
    // 拖动中的实时位置：拖动路径不走动画，直接写这个值（AwaitPointerEventScope 是
    // restricted 挂起作用域，不能在里面调用 Animatable.snapTo，只能写普通状态）
    val dragXPx = remember { mutableStateOf<Float?>(null) }
    // 是否正在横向拖动（驱动「跟手 / 吸附」两条路径切换）
    val dragging = remember { mutableStateOf(false) }
    // 松手后先锁到落点，等 current 真的变过来再释放，避免「先弹回原地再跳过去」
    var settleIdx by remember { mutableStateOf<Int?>(null) }
    // 换页过程中（珠子正在滑向目标栏）：这段时间珠子不能落回阴影
    var sliding by remember { mutableStateOf(false) }

    // v2.44.0：底栏惯性拉伸。
    //
    // 横向拖动时整条胶囊按速度「拉长 + 压扁」，松手弹回。这是厘米记账底栏最容易被
    // 感知到的细节 —— 没有它，拖动看起来只是「珠子在滑」，底栏本身是死的。
    //
    // 三条约束：
    // 1. **只在拖动中生效**（点击、滚动收缩一律不拉伸），否则静止时底栏会抖；
    // 2. 幅度上限 ±7%：胶囊宽度已经是内容宽度，再大就顶到屏幕边缘；
    // 3. 速度用 0.3 低通平滑。逐帧位移的噪声很大，直接映射会一帧一个样，看起来像抽搐。
    val stretchRaw = remember { mutableFloatStateOf(0f) }
    // 动效「关闭」档下不做拉伸：那是用户明确要求「别动」的场景
    val barMotionEnabled = LocalAppMotion.current.enabled
    // ⚠️ 名字**不能**叫 stretch：BoxWithConstraints 内还有一个同名 `stretch`
    // （珠子的横向拉长，静止时是 1.0），内层会遮蔽外层 —— v2.44.0 就因为这里被遮蔽，
    // scaleX 被算成 1+1=2、scaleY 被算成 1−1×0.7=0.3，整条底栏被拉宽压扁成一条灰线。
    // v2.56.0：追踪速度的弹簧改厘米同款 `spring(ζ=0.5, K=300)`（欠阻尼「速度通道」）。
    // 以前是 0.72 / 1500 —— 太硬，拖动一开始拉伸就到位、松手立刻归零，
    // 读起来像「突然变宽又突然变窄」，没有惯性。
    val barStretch = animateFloatAsState(
        targetValue = if (dragging.value && barMotionEnabled) stretchRaw.floatValue else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "barStretch"
    )

    // v2.19.0：选中块是常驻的，变的是它的「材质」。
    //   lift = 0 → 一条淡阴影，像玻璃上凹下去的一小块（这是静止态）
    //   lift = 1 → 一颗玻璃珠，凸出来
    // 点另一栏时不是「突然出现又消失」，而是：阴影鼓起成珠子 → 滑到目标栏 →
    // 到站再落回阴影。三段都在一条时间线上，所以看起来是同一个东西在变形。
    val lift = remember { Animatable(0f) }

    // 底栏玻璃自己录成一块图层：珠子的采样源 = 这块图层 + 页面内容。
    // 于是珠子折射的是「已经模糊过的底栏」，两层玻璃之间才有真实的堆叠感。
    val barLayer = rememberLayerBackdrop { drawContent() }
    // v2.28.0：底栏玻璃可以单独关掉。关掉之后底栏变实心卡片，
    // 珠子就不该再去采样那块实心底——直接退回「主题色胶囊」（pillBackdrop = null 那条路）。
    val barGlass = LocalGlassBar.current
    // 珠子只在「能真折射」时才有意义（API 33+ 才有 RuntimeShader 做 lens）：
    // 低版本退回纯色胶囊，跟以前一模一样。
    val pillBackdrop = if (backdrop != null && barGlass && Build.VERSION.SDK_INT >= 33) {
        rememberCombinedBackdrop(barLayer, backdrop)
    } else null

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = barInset, end = barInset, bottom = 10.dp)
            .height(barHeight)
    ) {
        val density = LocalDensity.current
        // 槽位宽度要和图标对齐：图标行左右各有 6dp 内边距（与玻璃胶囊的呼吸感一致）
        val slotPx = with(density) { (maxWidth - 12.dp).toPx() } / items.size
        val insetPx = with(density) { 6.dp.toPx() }
        val idx = items.indexOfFirst { it.first == current }.coerceAtLeast(0)
        val idxState = rememberUpdatedState(idx)
        val draggingState = dragging
        val pillBaseH = maxHeight - 12.dp
        // v2.20.1：选中块是**恒定尺寸**，不再有「鼓起后」的尺寸。
        // 上一版让它 44 ↔ 58 长高，实机看是「珠子在变大变小」，跟周围不协调。
        // pointerInput 的 block 是长期存活的，直接捕获 onSelect 会一直用**首次组合时**那个
        // lambda（里面捕获的还是当时的 route），于是「切到已经去过的页面」就被判成同一个页、
        // 静默不跳——这就是「珠子动了页面不动」的根因。必须走 rememberUpdatedState。
        val selectState = rememberUpdatedState(onSelect)

        // 位置只有一个出口：不在拖动时，永远吸到「落点 / 当前栏」。
        // 点击走 tween(PILL_SLIDE_MS) —— 整段动画里「移动」这一段，要看得见但不能拖；
        // 拖动松手走弹簧 —— 手刚松开时还有点速度，弹簧比匀速更贴手感。
        LaunchedEffect(draggingState.value, idx, settleIdx, slotPx) {
            if (draggingState.value) return@LaunchedEffect
            val hadDrag = dragXPx.value != null
            dragXPx.value?.let {
                pillX.snapTo(it)
                dragXPx.value = null
            }
            val target = slotPx * (settleIdx ?: idx)
            if (hadDrag) {
                pillX.animateTo(target, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
            } else {
                pillX.animateTo(target, tween(PILL_SLIDE_MS, easing = SlideEase))
            }
            // v2.19.5：位置**真的到位**才允许珠子落回，落回立刻开始。
            // 之前是另一个 effect 里 delay(300) 硬等——位置到了还得再站 300ms，
            // 用户感知就是「点了好久珠子才变回阴影」。
            sliding = false
        }
        // 首次组合把选中块直接放到位（不让它从 0 滑进来）
        LaunchedEffect(slotPx) {
            if (!draggingState.value) pillX.snapTo(slotPx * (settleIdx ?: idx))
        }
        // 兜底：拖回原栏时 idx 不变，LaunchedEffect(idx) 不会跑，落点锁要自己释放
        LaunchedEffect(settleIdx) {
            if (settleIdx != null) {
                delay(600)
                settleIdx = null
            }
        }

        // 拖动中按珠子当前位置算「预览选中项」——只有跨槽时才会变，不会每帧重绘三个 tab
        val activeIdx by remember(slotPx, items.size) {
            derivedStateOf {
                if (!draggingState.value) {
                    idxState.value
                } else {
                    val x = dragXPx.value ?: pillX.value
                    ((x + slotPx / 2f) / slotPx).roundToInt().coerceIn(0, items.size - 1)
                }
            }
        }
        // 拖动时把选中块横向拉一点，像被手指拽着（用 scaleX 表达，不走布局）
        val stretch = animateFloatAsState(
            targetValue = if (draggingState.value) 1.03f else 1f,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = 900f),
            label = "pillStretch"
        )
        // 按在哪一格（-1 = 没按）。用 derivedStateOf 兜着：手指移动时 pointer 每帧都变，
        // 但这里只在「跨槽」时才通知重组，拖动过程中不会带着三个 tab 一起重组。
        val pressedIdx by remember(slotPx, items.size) {
            derivedStateOf {
                touch.pointer?.let { ((it.x - insetPx) / slotPx).toInt().coerceIn(0, items.size - 1) } ?: -1
            }
        }
        // A. 珠子什么时候「亮着」：按住中 / 拖动中 / 换页滑动中。
        //    落回不由「抬手」直接触发，而是等这三件事都结束——所以一定是
        //    「滑到站才收」，不会像以前那样滑到一半就淡掉（看着一闪而过）。
        //
        //    这里只用一条 lift 曲线，不再拆「鼓起 / 落回」两段独立协程：
        //    两段各自 animateTo 同一颗 Animatable 会互相打断，落回时位置还在滑，
        //    于是出现「珠子先缩了、还没到站」的错位。
        //    v2.21.0：外面还压了一层用户设置——有人不喜欢「阴影⇄珠子」这套动画，
        //    所以 lit 直接被设置接管：常驻珠子恒亮、常驻阴影恒灭，只有「互变」才看手势。
        val lit = when (beadMode) {
            1 -> true
            2 -> false
            else -> pressedIdx >= 0 || draggingState.value || sliding
        }
        // 首次组合按当前档位直接到位：常驻珠子时不该看到它「从阴影长出来」那一下
        var liftBooted by remember { mutableStateOf(false) }
        LaunchedEffect(lit) {
            if (!liftBooted) {
                liftBooted = true
                lift.snapTo(if (lit) 1f else 0f)
                return@LaunchedEffect
            }
            if (lit) {
                lift.animateTo(1f, tween(PILL_RISE_MS, easing = RiseEase))
            } else {
                // 抬手到「点击生效」之间只有几帧，且在点击回调里就把 sliding 顶上了
                // （见下面 tab 的 clickable），所以这里不需要再等，直接落。
                lift.animateTo(0f, tween(PILL_FALL_MS, easing = FallEase))
            }
        }

        // B. 换页 / 松手吸附期间，珠子必须一直亮着。
        //    单独一个 effect 管「自动复位」：置 true 之后 300ms 自己放掉，
        //    这样即使 idx 没变（拖回原处）也不会卡在亮着不落的状态。
        var booted by remember { mutableStateOf(false) }
        LaunchedEffect(idx) {
            settleIdx = null
            if (!booted) {
                booted = true
                return@LaunchedEffect
            }
            sliding = true
        }
        LaunchedEffect(sliding) {
            if (sliding) {
                // 兜底：正常路径由「位置动画结束」释放（见上面的 pillX.animateTo 之后）。
                // 这里只防极端情况（动画被取消、永远不返回），时限要明显长于动画本身，
                // 不然会和真动画抢着放状态，提前把珠子熄灭。
                delay((PILL_SLIDE_MS + 500).toLong())
                sliding = false
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                // v2.44.0：惯性拉伸。原点放**底部中心** —— 胶囊贴着屏幕下沿，
                // 以中心为原点缩放会在上下各留一条缝，看起来整条飘起来了
                .graphicsLayer {
                    // v2.56.0：非对称映射（厘米 `LiquidBottomTabsKt:394-412`）
                    // X 用**除法**、Y 用**乘法**，且 X 幅度是 Y 的 3 倍 ——
                    // 于是不管往哪个方向甩，都有一股「被甩出去」的方向感；
                    // 而线性映射（1±s）在任何方向上读起来都是「同时变宽了一点」。
                    val (sx, sy) = barStretchAxes(barStretch.value)
                    scaleX = sx
                    scaleY = sy
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                // 只负责「横向拖动换页」；点击仍交给每格的 clickable（那条路最稳，
                // 之前把点击也塞进这里，出现过「珠子动了页面没动」）
                .pointerInput(items.size, slotPx) {
                    if (slotPx <= 0f) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        touch.down(down.position)
                        var moved = false
                        var lastX = down.position.x
                        var lastT = down.uptimeMillis
                        // v2.44.0：低通后的横向速度（px/ms），驱动惯性拉伸
                        var vel = 0f
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            val x = ch.position.x
                            if (!ch.pressed) break
                            if (!moved && abs(x - down.position.x) > viewConfiguration.touchSlop) {
                                moved = true
                                draggingState.value = true
                            }
                            if (moved) {
                                // 先算速度再更新 lastX —— 顺序反了 dx 恒为 0，拉伸永远不会出现
                                val dx = x - lastX
                                val dt = (ch.uptimeMillis - lastT).coerceAtLeast(1L)
                                vel = vel * 0.7f + (dx / dt) * 0.3f
                                // 0.09 而不是 0.055：X 走除法，同样的输入会再被放大一点
                                stretchRaw.floatValue = (vel * 0.09f).coerceIn(-0.09f, 0.09f)
                                touch.move(ch.position)
                                // 零延迟贴住手指：拖动路径不走动画，直接写实时位置
                                dragXPx.value = (x - insetPx - slotPx / 2f)
                                    .coerceIn(0f, slotPx * (items.size - 1))
                                ch.consume()
                            }
                            lastX = x
                            lastT = ch.uptimeMillis
                        }
                        touch.release()
                        // 松手先把拉伸目标清零：下一次拖动从 0 开始，不会带着上一次的残余
                        stretchRaw.floatValue = 0f
                        if (moved) {
                            val picked = ((lastX - insetPx) / slotPx).roundToInt()
                                .coerceIn(0, items.size - 1)
                            draggingState.value = false
                            // 松手后还有一段弹簧吸附，珠子要跟着亮到吸附结束
                            sliding = true
                            // 拖回原页就不用锁落点（否则要等兜底 600ms 珠子才退）
                            settleIdx = if (picked == idxState.value) null else picked
                            selectState.value(items[picked].first)
                        }
                    }
                }
        ) {
            // ① 玻璃底板：外层节点把「玻璃画出来的样子」录进 barLayer，供珠子采样
            Box(Modifier.matchParentSize().layerBackdrop(barLayer)) {
                Box(
                    Modifier
                        .matchParentSize()
                        .liquidGlass(
                            GlassLevel.Regular,
                            pill,
                            showShadow = false,
                            backdrop = backdrop,
                            pointer = touch,
                            // v2.28.0：底栏玻璃开关
                            area = GlassArea.Bar
                        )
                )
            }

            // ② 选中块：**一个节点、尺寸恒定**。
            //    v2.20.0 把「阴影 + 玻璃珠」两层合成了一层，方向对了；
            //    但那一版让它在 44 ↔ 58 之间长高来「鼓起来」，实机看就是「珠子在变大变小」，
            //    跟周围不协调。v2.20.1 把长高整个去掉：**尺寸、圆角、位置从头到尾一动不动**。
            //
            //    于是「阴影 ⇄ 珠子」只剩一件事：换材质（中性灰 ⇄ 透明玻璃）。
            //    两者严格同一块区域，交叉处没有任何「一个消失、一个出现」的缝，
            //    也没有尺寸变化可以露馅 —— 这是这套效果里最没有风险的做法。
            val pillW = slotPx
            Box(
                Modifier
                    .offset { IntOffset(((dragXPx.value ?: pillX.value) + insetPx).roundToInt(), 0) }
                    .width(with(density) { pillW.toDp() })
                    .height(pillBaseH)
                    .align(Alignment.CenterStart)
                    .drawBehind {
                        val l = lift.value
                        val r = CornerRadius(size.height / 2f)
                        // 静止时它是阴影；lift 上去就退，和玻璃的淡入严格互补（smoothstep 正反）
                        val a = 1f - l * l * (3f - 2f * l)
                        drawRoundRect(shadeFill.copy(alpha = shadeFill.alpha * a), cornerRadius = r)
                        // 没有真折射的机器（API < 33 / 减弱视觉效果）：
                        // 珠子就是一块主题色，按 lift 淡入，不再「啪」地跳出来
                        if (pillBackdrop == null) {
                            drawRoundRect(pillColor.copy(alpha = pillColor.alpha * l), cornerRadius = r)
                        }
                    }
            ) {
                // 玻璃层：和染色块**同尺寸重合**，只有 alpha（和拖动拉长）在动。
                // 尺寸恒定 ⇒ drawBackdrop 的采样层不会重建（v2.19.4 卡顿的根因）。
                val glassMod = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        // 与阴影的退出严格反向：任何时刻「阴影浓度 + 玻璃浓度」恒定，
                        // 所以交接处既不会变浓也不会变淡
                        val l = lift.value
                        alpha = l * l * (3f - 2f * l)
                        // 拖动时的横向拉长（1.03；再大圆角就明显变扁了）。
                        // 只作用在玻璃上：拖动时 lift 恒为 1，阴影本来就不在。
                        scaleX = stretch.value
                    }
                if (pillBackdrop != null) {
                    Box(
                        glassMod.liquidGlass(
                            GlassLevel.Regular,
                            pill,
                            showShadow = false,
                            backdrop = pillBackdrop,
                            // 珠子太小，不开色散（彩虹边在 100dp 宽的胶囊上会显脏）
                            dispersion = false,
                            pointerLight = 0.22f,
                            // 纯透明：不铺色膜、不描边，只留折射 + 边缘光
                            clear = true,
                            // 22dp 在动画里每帧采样太重会掉帧；12dp 视觉上够「糊」了
                            blurOverride = 12.dp,
                            // v2.28.0：珠子跟底栏同一个开关
                            area = GlassArea.Bar
                        )
                    )
                }
            }

            // ③ 图标 + 文字（纯展示，点击交给上面那层手势）
            Row(
                Modifier.fillMaxSize().padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { i, (route, label, icon) ->
                    val on = i == activeIdx
                    val pressOn = i == pressedIdx
                    val scale by animateFloatAsState(
                        targetValue = when {
                            pressOn -> 1.14f        // 按下去先鼓一下
                            on -> 1.06f
                            else -> 1f
                        },
                        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                        label = "iconScale$i"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            // v2.18.1：点击走标准 clickable——之前把它并进外层手势，
                            // 出现过「珠子动了、页面不切」。外层只保留横向拖动。
                            // 不要涟漪：玻璃底上半透明的波纹会糊成一块灰
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                // v2.19.5：点别的栏时**立刻**点亮珠子。
                                // 抬手到页面切换之间有几帧空隙，这里不顶住的话 lit 会先变
                                // false、珠子缩一下再鼓起来，看着像卡了一下。
                                if (route != current) sliding = true
                                onSelect(route)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                icon,
                                contentDescription = label,
                                // v2.11.1 对比度：未选中用 Sub2 而不是 Muted2
                                // （Muted2 在浅色玻璃上只有约 2.2:1，低于图标 3:1 的底线）
                                tint = if (on) selectedColor else Sub2,
                                modifier = Modifier
                                    .size(iconSize)
                                    .graphicsLayer { scaleX = scale; scaleY = scale }
                            )
                            Spacer(Modifier.height(2.dp))
                            // v2.74.0：底栏高度写死 50~56dp，系统字体放大后标签会被裁
                            ClampedFontScale {
                                Text(
                                    label,
                                    fontSize = TypeScale.caption,
                                    color = if (on) selectedColor else Sub2,
                                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 底栏拖动时的惯性拉伸（v2.56.0），照厘米 `LiquidBottomTabsKt:394-412`。
 *
 * 输入 `s` 是归一化速度（-0.09 ~ 0.09，由横向拖动位移低通得到）。
 *
 * 关键在于**两条轴用不同的运算**：
 * - X：`1 / (1 - 0.75s)` —— 除法，越接近 1 放得越猛，是「被甩出去」的加速感；
 * - Y：`1 - 0.25s` —— 乘法，反向收一点，制造体积守恒的错觉。
 *
 * 系数 0.75 vs 0.25 是 3:1（厘米原值）：底栏主要横向滑动，拉伸就该主要发生在横向。
 * 以前两条轴都是线性 `1±s`，方向感出不来 —— 因为「变宽」和「压扁」的速率一样，
 * 读起来只是「整体放大了一点」。
 *
 * 提取成纯函数是为了能单测：返回的两条轴在任何输入下都必须为正
 * （`scaleX <= 0` 会让整个底栏消失，`scaleY` 为负会上下翻转）。
 */
internal fun barStretchAxes(s: Float): Pair<Float, Float> {
    val v = s.coerceIn(-0.2f, 0.2f)
    val sx = 1f / (1f - 0.75f * v)
    val sy = 1f - 0.25f * v
    return sx to sy
}
