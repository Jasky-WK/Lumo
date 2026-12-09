package com.qingjizhang.app.vm

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qingjizhang.app.data.*
import com.qingjizhang.app.ui.autoIconKeyFor
import com.qingjizhang.app.ui.components.DonutSlice
import com.qingjizhang.app.ui.theme.AppMotionLevel
import com.qingjizhang.app.ui.theme.Palette
import com.qingjizhang.app.ui.theme.ThemeColor
import com.qingjizhang.app.ui.theme.SubtitleStyle
import com.qingjizhang.app.ui.theme.TitleStyle
import com.qingjizhang.app.ui.theme.ThemeMode
import com.qingjizhang.app.ui.theme.resolveMotionLevel
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.ReportCat
import com.qingjizhang.app.util.ReportMonth
import com.qingjizhang.app.util.ReportStats
import com.qingjizhang.app.util.ReceiptStore
import com.qingjizhang.app.util.UserError
import com.qingjizhang.app.widget.WidgetRefresh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

/** 总览页的统计结果 */
data class PeriodStats(
    val incomeCents: Long = 0L,
    val expenseCents: Long = 0L,
    val balanceCents: Long = 0L,
    val txnCount: Int = 0,
    val slices: List<DonutSlice> = emptyList(),
    val trendValues: List<Long> = emptyList(),
    val trendLabels: List<String> = emptyList(),
    val trendTitle: String = "支出趋势",
    val legend: String = "",
    /** 图表口径文案（F15）：支出 / 收入 */
    val flowLabel: String = "支出",
    /** 图表口径对应的总金额（饼图中心与图例分母） */
    val flowCents: Long = 0L
)

data class BackupUi(val name: String, val sizeText: String, val timeText: String, val file: File)

/**
 * 自定义预算的进度（N30）：由后台线程算好后直接给界面用。
 * 已用金额的口径见 Repository.matchesBudget（与月度预算同一套）。
 */
data class BudgetProgress(
    val budget: Budget,
    val usedCents: Long,
    /** 0 未开始，1 进行中，2 已结束 */
    val phase: Int,
    /**
     * v2.41.0 · §8.2：上期结转进来的额度（0 = 没开结转 / 不循环 / 上期用完了）。
     * 结转只加到「可用总额」上，[Budget.amountCents] 本身不动 —— 改额度会让历史对比失真。
     */
    val carriedCents: Long = 0L
) {
    /** 本期可用总额 = 设置额度 + 上期结转 */
    val totalCents: Long get() = budget.amountCents + carriedCents
    val remainingCents: Long get() = (totalCents - usedCents).coerceAtLeast(0L)
    val overspentCents: Long get() = (usedCents - totalCents).coerceAtLeast(0L)
    val overspent: Boolean get() = usedCents > totalCents

    /** 进度条比例（超支封顶 100%） */
    val ratio: Float
        get() = if (totalCents <= 0L) 0f
        else (usedCents.toFloat() / totalCents).coerceIn(0f, 1f)

    val phaseLabel: String
        get() = when (phase) {
            0 -> "未开始"
            2 -> "已结束"
            else -> "进行中"
        }

    /**
     * v2.10.0：距结束还剩几天（含今天）；已结束返回 0。
     * v2.41.0：循环预算的结束日是「本期结束」，由 [BudgetPeriod] 现算，不再读库里的 endMillis。
     */
    val daysLeft: Int
        get() = daysLeftInclusive(
            BudgetPeriod.rangeOf(budget, java.time.LocalDate.now()).second - 1
        )

    /**
     * v2.10.0：日均可用——剩余预算摊到剩余天数上。
     * 只在「进行中且没超支」时给数字，其余情况返回 0（UI 不显示）。
     */
    val dailyAllowanceCents: Long
        get() = if (phase != 1 || overspent) 0L else dailyAllowance(remainingCents, daysLeft)
}

/**
 * 剩余天数（含今天）：结束当天本身还能花，所以是 +1。
 * 用 LocalDate 而不是毫秒差，避免「23:59 到 00:00 算 0.0006 天」这类误差。
 */
internal fun daysLeftInclusive(endMillis: Long, today: java.time.LocalDate = java.time.LocalDate.now()): Int {
    val days = java.time.temporal.ChronoUnit.DAYS.between(today, DateFmt.dateOf(endMillis)) + 1
    return days.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
}

/** 日均可用：剩余 ÷ 剩余天数，向下取整（少算不多算）；没有剩余或没有天数时 0 */
internal fun dailyAllowance(remainingCents: Long, daysLeft: Int): Long =
    if (daysLeft <= 0 || remainingCents <= 0L) 0L else remainingCents / daysLeft

/**
 * v2.10.0：首页「已自动补记 N 笔」提示。
 * [txnIds] 用于撤销时删账单，[snapshots] 用于把周期规则退回补记前的状态。
 */
data class CatchUpNotice(
    val count: Int,
    val txnIds: List<Long>,
    val snapshots: List<RecurringRule>
)

/** 净资产 = 总资产 - 总负债（只统计「计入净资产」的账户） */
data class NetWorth(
    val assetsCents: Long = 0L,
    val debtsCents: Long = 0L,
    /** 被排除在净资产之外的账户数 */
    val excludedCount: Int = 0
) {
    val netCents: Long get() = assetsCents - debtsCents
}

/** 搜索结果：命中的账单 + 命中原因（金额 / 备注 / 类型 / 分类 / 账户） */
data class SearchHit(val txn: Txn, val reasons: List<String>)

/** 日历里的一格：某一天的收支情况 */
data class DayStat(
    val day: Int,
    val incomeCents: Long = 0L,
    val expenseCents: Long = 0L,
    /** 互转 / 借贷的笔数（不计入收支，只在格子里提示有几笔） */
    val otherCount: Int = 0,
    /** 当天账单总笔数 */
    val count: Int = 0
) {
    val hasData: Boolean get() = count > 0
}

/** 导入结果：告诉用户到底进来了几笔、哪几行没进来、为什么 */
data class ImportReport(val success: Int, val skipped: Int, val details: List<String>)

/** 报表区间（N9） */

/**
 * 下钻时的「分类范围」（v2.86.1）。
 *
 * 以前只靠 `categoryId`，而 0 既是「未分类」的桶 id、又是「没有分类条件」的默认值，
 * 于是排行里点「未分类」既不按未分类过滤、也不是完全不过滤；「未细分」那一行
 * 带的是**一级分类 id**，一过滤就把它的二级分类全带上了 —— 金额比那一行大。
 * 三种语义必须分开表达。
 */
object TxnCategoryScope {
    /** 默认：这个分类 + 它下面的二级（一级分类下钻用，「餐饮」= 整个餐饮） */
    const val TREE = 0

    /** 只要「这个一级分类没细分」的部分：直接挂在一级上的账 + 占位「无」上的账 */
    const val UNREFINED = 1

    /** 未分类：`categoryId` 为 0，或指向已经删掉的分类（悬空） */
    const val UNCATEGORIZED = 2
}

/** 通用账单明细页的筛选规格（首页更多明细 / 总览各栏目下钻都用它） */
data class TxnListSpec(
    /** v2.8.0：分类名兜底过滤用（id 反查失败时按名字匹配，保证下钻一定有结果） */
    val categoryName: String = "",
    val title: String = "本月账单",
    val subtitle: String = "",
    /** 0 全部 1 支出 2 收入 3 互转 */
    val filter: Int = 0,
    val categoryId: Long = 0L,
    /** v2.86.1：分类过滤的范围，见 [TxnCategoryScope] */
    val categoryScope: Int = TxnCategoryScope.TREE,
    /** 按账户过滤（F17）：>0 时只显示该账户的账单（图例「账户」口径下钻用） */
    val accountId: Long = 0L,
    val lendOnly: Boolean = false,
    /** N54：按标签名过滤（标签账单页用）；空 = 不按标签过滤 */
    val tagName: String = "",
    /** v2.39.0：按商家过滤（排行 · 商家维度下钻用）；空 = 不按商家过滤 */
    val merchantName: String = "",
    val monthStart: Long = 0L,
    val monthEnd: Long = Long.MAX_VALUE
)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(internal val app: Application) : AndroidViewModel(app) {

    /**
     * 数据库实例（S1：启动优化）。
     * 初始为 null——开库（升级首启要跑完整迁移链）放到 IO 线程做，不再占主线程；
     * 启动屏通过 [AppDatabase.isReady] 等它就绪。所有查询 Flow 都挂在 [dbReady] 上，
     * 库就绪前只发初始空值，就绪后自动订阅。
     */
    internal val dbFlow = MutableStateFlow<AppDatabase?>(null)

    /** 库就绪后的实例流（查询 Flow 统一挂这里） */
    private val dbReady: Flow<AppDatabase> = dbFlow.filterNotNull()

    /** 命令类调用（写库 / 一次性查询）取库：已就绪直接用，没就绪就地开（这些路径都在用户操作后） */
    internal fun requireDb(): AppDatabase = dbFlow.value ?: AppDatabase.get(app)

    internal val _currentLedgerId = MutableStateFlow(0L)
    val currentLedgerId: StateFlow<Long> = _currentLedgerId

    internal val _snack = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snack: SharedFlow<String> = _snack

    /**
     * v2.40.0 · §8.7：可撤销的删除事件。
     *
     * 和 [snack] 分开是因为它要多带一个「撤销」动作 —— 普通 snack 只是通知，
     * 这条要由 AppRoot 用 `showSnackbar(actionLabel = "撤销")` 渲染，用户点了才回调 [undoDelete]。
     */
    internal val _undoEvent = MutableSharedFlow<com.qingjizhang.app.vm.UndoDelete>(extraBufferCapacity = 4)
    val undoEvent: SharedFlow<com.qingjizhang.app.vm.UndoDelete> = _undoEvent

    /**
     * v2.97.0：**刚记完一笔**的事件（顶部液态玻璃提示的唯一出口）。
     *
     * 与 [snack] 分开的原因：这条要按「记了什么」拼文案（金额 / 分类 / 账户），
     * 还要带上「能不能撤销」（只有随手记给撤销），普通 snack 只有一句字符串。
     *
     * AppRoot 收到后自己判断当前在哪一页：首页 → 顶部玻璃胶囊；其它页 → 退回底部 snackbar，
     * 这样既不会在别的页面顶上凭空冒一条，也不会丢掉反馈。
     */
    internal val _savedEntry = MutableSharedFlow<com.qingjizhang.app.vm.SavedEntryEvent>(extraBufferCapacity = 4)
    val savedEntry: SharedFlow<com.qingjizhang.app.vm.SavedEntryEvent> = _savedEntry

    internal val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    internal val _periodKind = MutableStateFlow(1) // 0 日 1 月 2 年 3 自定义区间
    val periodKind: StateFlow<Int> = _periodKind

    internal val _anchor = MutableStateFlow(LocalDate.now())
    val anchor: StateFlow<LocalDate> = _anchor

    /**
     * v2.86.1：「今天」的缓存。
     *
     * 以前只有 [_anchor]（App 启动那一刻的日期），App 一直挂在后台过夜、第二天回到前台时
     * 它还是昨天：首页那条「今日支出」、总览的区间、预算剩余天数全部停在昨天，
     * 直到用户手动切一次区间或重启。界面观察这个流（[onAppResumed] 推进它），
     * 依赖「今天」的派生数据才会跟着重算。
     */
    internal val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today

    /**
     * v2.86.1：回到前台时对齐「今天」（AppRoot 在 ON_RESUME 调）。
     *
     * 只在用户**还停留在跟着今天走的视图**时才推进区间：
     * - 按日：选中的就是旧今天 → 跟到新今天；
     * - 按月：选中的还是旧今天那个月 → 跟到新今天那个月（跨月时尤其重要）；
     * - 按年：选中的还是旧今天那一年 → 跟上；
     * - 自定义区间 / 用户手动翻到的历史月份 → 不动，不能把正在看的数据翻走。
     */
    fun onAppResumed() {
        val now = LocalDate.now()
        val old = _today.value
        if (now == old) return
        _today.value = now
        val a = _anchor.value
        val follow = when (_periodKind.value) {
            0 -> a == old
            1 -> a.year == old.year && a.monthValue == old.monthValue
            2 -> a.year == old.year
            else -> false
        }
        if (follow) _anchor.value = now
    }

    // 自定义区间（periodKind == 3 时生效，含首尾两天）
    internal val _rangeStart = MutableStateFlow(LocalDate.now().withDayOfMonth(1))
    val rangeStart: StateFlow<LocalDate> = _rangeStart

    internal val _rangeEnd = MutableStateFlow(LocalDate.now())
    val rangeEnd: StateFlow<LocalDate> = _rangeEnd

    internal val _catMode = MutableStateFlow(0) // 0 大类 1 小类 2 账户
    val catMode: StateFlow<Int> = _catMode

    /** 总览图表口径（F15）：0 = 支出（分类饼图 / 趋势折线都按支出），1 = 收入 */
    internal val _flowMode = MutableStateFlow(0)
    val flowMode: StateFlow<Int> = _flowMode

    /**
     * v2.32.0：总览页的视图段 —— 0 概览 / 1 日历 / 2 排行 / 3 趋势。
     *
     * 只放内存不落盘：冷启动回到「概览」是正确默认（用户第一眼要看全貌）。
     * 切底栏 Tab 时 AppViewModel 不重建，所以来回切页仍记得上次停在哪个视图。
     */
    internal val _overviewView = MutableStateFlow(0)
    val overviewView: StateFlow<Int> = _overviewView

    /** v2.39.0 · §5.3：排行维度 0 分类 / 1 标签 / 2 账户 / 3 商家（只存内存，冷启动回分类） */
    internal val _rankDim = MutableStateFlow(0)
    val rankDim: StateFlow<Int> = _rankDim

    fun setRankDim(dim: Int) {
        _rankDim.value = dim.coerceIn(0, 3)
    }

    /**
     * v2.39.0 · §5.1 退款口径：false = 冲减支出（默认，老行为）/ true = 计入收入。
     *
     * **只影响统计**，不影响账户余额（余额永远按真实现金流走）。两种口径的结余恒等，
     * 只是收入 / 支出的分解不同，详见 [StatsCaliber]。
     *
     * ⚠️ 这里先给 false 占位、稍后在 prefs 就绪处（[prefs] 声明之后）用 init 覆盖：
     * 本属性必须声明在 [statsBundle] **之前**，而 [prefs] 声明在它后面，
     * 直接在这里读 prefs 会命中「Variable must be initialized」。
     */
    private val _refundAsIncome = MutableStateFlow(false)
    val refundAsIncome: StateFlow<Boolean> = _refundAsIncome

    fun setRefundAsIncome(on: Boolean) {
        prefs.edit().putBoolean("refund_as_income", on).apply()
        _refundAsIncome.value = on
    }

    /**
     * v2.49.0 · 色弱友好配色（总清单 §8.11）。
     *
     * 开关本身只是一个布尔，真正干活的是 `ui/theme/Theme.kt` 里的 [ColorAccessibility]：
     * 它让 [com.qingjizhang.app.ui.theme.Expense] / `Income` 在取值时切换成
     * 「朱橙 / 深蓝」这对色盲安全色。这里存 prefs 并在启动时回灌。
     */
    private val _colorBlind = MutableStateFlow(false)
    val colorBlind: StateFlow<Boolean> = _colorBlind

    fun setColorBlind(on: Boolean) {
        prefs.edit().putBoolean("color_blind", on).apply()
        _colorBlind.value = on
        com.qingjizhang.app.ui.theme.ColorAccessibility.restore(on)
    }

    internal val _backups = MutableStateFlow<List<BackupUi>>(emptyList())
    val backups: StateFlow<List<BackupUi>> = _backups

    internal val _lastBackupText = MutableStateFlow("")
    val lastBackupText: StateFlow<String> = _lastBackupText

    /** v2.9.0：公开目录里的「每月自动备份」列表（Documents/Lumo/自动备份） */
    internal val _autoBackups = MutableStateFlow<List<AutoBackup.Entry>>(emptyList())
    val autoBackups: StateFlow<List<AutoBackup.Entry>> = _autoBackups

    /** 账户页是否临时显示隐藏账户（长按总览卡切换） */
    internal val _showHiddenAccounts = MutableStateFlow(false)
    val showHiddenAccounts: StateFlow<Boolean> = _showHiddenAccounts

    internal val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    /** v2.10.0：搜索的组合筛选条件（时间 / 账户 / 分类 / 金额区间） */
    /**
     * 一次性导航请求（值 = 路由字符串），由 AppRoot 统一消费。
     *
     * v2.11.6：以前 `openTxnList(spec)` 只写规格、不跳页，每个调用方都要自己补一句
     * `nav.navigate(Routes.TXN_LIST)`——报表页就漏了四处，点了没反应。
     * 现在「写规格」和「跳页面」合成一个动作，调用方只管调这个函数。
     */
    internal val _navRequests = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val navRequests: SharedFlow<String> = _navRequests

    internal val _searchFilter = MutableStateFlow(SearchFilter.EMPTY)
    val searchFilter: StateFlow<SearchFilter> = _searchFilter

    /**
     * v2.40.0 · §8.1：保存下来的「智能账单」（筛选组合）。
     *
     * 这里只放初始空表，真正的读取在 init 里做 —— [prefs] 是 lazy 的，
     * 在这里的 initializer 里读它会踩到「属性还没轮到初始化」。
     */
    internal val _savedSearches = MutableStateFlow<List<SavedSearch>>(emptyList())
    val savedSearches: StateFlow<List<SavedSearch>> = _savedSearches

    /**
     * v2.10.0：本次启动补记的周期账单（首页给一条可撤销的提示）。
     * 放在 init 之前声明——init 里的启动补记会写它（参见 InitOrderTest）。
     */
    internal val _catchUpNotice = MutableStateFlow<CatchUpNotice?>(null)
    val catchUpNotice: StateFlow<CatchUpNotice?> = _catchUpNotice

    /** v2.10.0：最近一次导出 Excel 的文件路径，报表页据此显示「分享」入口 */
    internal val _lastExcelPath = MutableStateFlow<String?>(null)
    val lastExcelPath: StateFlow<String?> = _lastExcelPath

    /** CSV 导入结果（导入完弹一个明细，说明哪几行没进来） */
    internal val _importReport = MutableStateFlow<ImportReport?>(null)
    val importReport: StateFlow<ImportReport?> = _importReport


    /** 通用账单明细页的规格 */
    internal val _txnListSpec = MutableStateFlow(TxnListSpec())
    val txnListSpec: StateFlow<TxnListSpec> = _txnListSpec


    internal fun repo(): Repository = Repository(requireDb())

    /** 用户是否已经自己选过账本：异步初始化不允许覆盖用户的选择 */
    internal var ledgerPickedByUser = false

    /** v2.73.0：小组件刷新的去抖 Job（连续记账时只保留最后一次） */
    private var widgetRefreshJob: Job? = null

    init {
        bootLog("AppViewModel 初始化开始")
        // v2.40.0 · §8.1：智能账单存 prefs，构造期同步读一次（就十几条，不占启动时间）
        runCatching { _savedSearches.value = loadSavedSearches() }
        viewModelScope.launch {
            runCatching {
                // S1：开库放 IO 线程（升级后的首次启动要跑完整迁移链，不能占主线程），
                // 启动屏靠 AppDatabase.isReady 等着；就绪前界面展示空态，不卡顿
                val db = withContext(Dispatchers.IO) { AppDatabase.get(app) }
                dbFlow.value = db
                // P0-2：记一笔「数据库就绪」耗时（升级首启含整条迁移链），进诊断日志
                com.qingjizhang.app.util.StartupTrace.markDbReady(app)
                Seed.initIfEmpty(db)
                // v2.15.25：给每个一级分类补一个「无」二级（缺了才补，不动已有分类）
                runCatching {
                    db.ledgerDao().all().forEach { l -> repo().ensurePlaceholderChildren(l.id) }
                }
                val first = db.ledgerDao().all().firstOrNull()
                // 初始化跑在协程里（Seed 要读写数据库），期间用户可能已经点了别的账本，
                // 这时不能再把账本改回默认账本，否则看起来就是「点了没反应」
                if (first != null && !ledgerPickedByUser) {
                    _currentLedgerId.value = prefs.getLong("current_ledger_id", 0L)
                        .takeIf { id -> id > 0L && db.ledgerDao().byId(id) != null }
                        ?: first.id
                    prefs.edit().putLong("current_ledger_id", _currentLedgerId.value).apply()
                }
                // v2.10.0：补记结果带上 id 与规则快照，首页据此给「已补记 N 笔 · 撤销」
                val catchUp = RecurringEngine.catchUp(db)
                if (catchUp.count > 0) {
                    _catchUpNotice.value = CatchUpNotice(
                        count = catchUp.count,
                        txnIds = catchUp.txnIds,
                        snapshots = catchUp.ruleSnapshots
                    )
                    _snack.emit("已自动补记 ${catchUp.count} 笔周期账单")
                }
                // v2.77.0：定投补跑。纯本地记账没有常驻后台，关掉 App 那几天到期的
                // 期数在这里一次补齐（和周期账单补记同一时机，不会重复扣）。
                runCatching {
                    val ran = repo().runDueAutoInvest()
                    if (ran > 0) _snack.emit("已补扣 $ran 期定投")
                }.onFailure { bootLog("定投补跑失败：${it.message}") }
            }
            refreshBackups()
        }
        bootLog("AppViewModel 初始化完成")
    }

    /**
     * 启动后台监听：周期提醒重排 + 桌面小组件刷新。
     *
     * ⚠️ 必须由界面首帧之后调用（AppRoot 里），**不能放在 init 块里**：
     * viewModelScope 用的是 Main.immediate，在主线程会同步执行协程体，
     * 而此时 rules / txns 这些声明在后面的 StateFlow 还没赋值，会直接 NPE。
     */
    private var observersStarted = false

    fun startBackgroundObservers() {
        if (observersStarted) return
        observersStarted = true
        bootLog("启动后台监听（提醒重排 + 小组件刷新）")
        // 周期提醒（N8）：规则有变动就重排下一次本地提醒
        viewModelScope.launch {
            rules.collect { list -> runCatching { RecurringReminder.schedule(app, list) } }
        }
        // 信用卡还款提醒（N52）：账户（还款日 / 提醒开关）有变动就重排下一次本地提醒。
        // N59：账本软删除后，它名下账户的还款提醒也停（过滤到存活账本）
        viewModelScope.launch {
            combine(
                dbReady.flatMapLatest { it.accountDao().observeAll() },
                ledgers
            ) { accs, ls ->
                val live = ls.map { it.id }.toSet()
                accs.filter { it.ledgerIds.any { id -> id in live } }
            }.collect { list -> runCatching { CreditReminder.schedule(app, list) } }
        }
        // 预算超支提醒（N57）：每次启动排一次每日检查（开关关着时不排）
        runCatching { BudgetReminder.scheduleNext(app) }
        // v2.9.1v1 提醒可靠性：每次启动重排一次本地闹钟。
        // 国产 ROM 清理后台时可能把 AlarmManager 里的闹钟一起清掉；只靠「数据变化才重排」
        // 的话，用户可能永远收不到提醒。这里直接读库（不依赖还没订阅的 Flow）。
        viewModelScope.launch {
            runCatching {
                val db = AppDatabase.get(app)
                RecurringReminder.schedule(app, db.ruleDao().enabledRulesOfLiveLedgers())
                val liveLedgerIds = db.ledgerDao().all().filter { it.deletedAt == 0L }.map { it.id }.toSet()
                CreditReminder.schedule(
                    app,
                    db.accountDao().all().filter { a -> a.ledgerIds.any { it in liveLedgerIds } }
                )
                BudgetReminder.scheduleNext(app)
            }
        }
        // 每月自动备份检查（v2.9.0：距上次 ≥30 天才真正执行，静默、失败不打扰）
        viewModelScope.launch { runCatching { maybeAutoBackup() } }
        // 桌面小组件（N10）：账单一变就顺手刷新今日数据
        // v2.73.0：加 300ms 去抖 —— 连续记账 / 批量改账会让 txns 连着变好几次，
        // 原来每次都要把「今日 + 本月 + 常用分类」三组查询再跑一遍，白烧 IO
        viewModelScope.launch {
            txns.collect {
                widgetRefreshJob?.cancel()
                widgetRefreshJob = viewModelScope.launch {
                    delay(300)
                    runCatching { WidgetRefresh.refresh(app) }
                }
            }
        }
    }

    /** 自检版打点（正式发版时 BootLog 内部会直接跳过，不写文件） */
    internal fun bootLog(step: String) = com.qingjizhang.app.util.BootLog.log(app, "VM: " + step)

    /**
     * 统计聚合统一放到后台线程算（N16）。
     *
     * 账单量大时，全量遍历 + 分组 + 排序如果留在主线程（viewModelScope 用的是 Main.immediate），
     * 一进报表/总览或切一次周期就会明显卡顿。StateFlow 的值可以从任意线程发出，
     * Compose 侧照常在主线程收集，口径与结果完全不变。
     */
    private fun <T> Flow<T>.stateInShared(initial: T): StateFlow<T> =
        flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    /**
     * S3：非首屏 Flow 用「有人看才算」——5 秒宽限，切 Tab / 弹面板都不会触发重算，
     * 但进了回收站 / 报表 / 搜索这些页面之前不占启动时的 IO 与 CPU。
     */
    private fun <T> Flow<T>.stateInLazy(initial: T): StateFlow<T> =
        flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    // ---------------- 周期提醒（N8） ----------------

    internal val _reminderEnabled = MutableStateFlow(RecurringReminder.isEnabled(app))
    val reminderEnabled: StateFlow<Boolean> = _reminderEnabled


    // ---------------- 预算超支提醒（N57） ----------------

    internal val _budgetRemindEnabled = MutableStateFlow(BudgetReminder.isEnabled(app))
    val budgetRemindEnabled: StateFlow<Boolean> = _budgetRemindEnabled

    /** 预算预警线（百分比，默认 80）：到达它就先提醒一次，超支再提醒一次（各自每月一条） */
    private val _warnPercent = MutableStateFlow(BudgetReminder.warnPercent(app))
    val warnPercent: StateFlow<Int> = _warnPercent

    fun setWarnPercent(percent: Int) {
        BudgetReminder.setWarnPercent(app, percent)
        _warnPercent.value = percent.coerceIn(50, 100)
        viewModelScope.launch { _snack.emit("预算预警线已设为 ${_warnPercent.value}%") }
    }


    // ---------------- 基础数据 ----------------

    val ledgers: StateFlow<List<Ledger>> =
        dbReady.flatMapLatest { it.ledgerDao().observeAll() }
            .stateInShared(emptyList())

    private val key = combine(dbReady, _currentLedgerId) { db, id -> db to id }

    /**
     * 首页专用：**只读最近几笔**（v2.49.0 · 性能）。
     *
     * 首页的账单区只显示 5 笔，之前却订阅全量 [txns]。账本越大，
     * 冷启动与每次保存的重读越慢，而 99% 的行根本没上屏。
     */
    internal val homeRecentTxns: StateFlow<List<Txn>> =
        key.flatMapLatest { (db, id) -> db.txnDao().observeRecent(id, 8) }
            .stateInLazy(emptyList())

    /** 当前账本账单总数（首页「更多明细（共 N 笔）」用，只查 COUNT） */
    val txnCount: StateFlow<Int> =
        key.flatMapLatest { (db, id) -> db.txnDao().observeCount(id) }
            .stateInLazy(0)

    /** 当前账本能用到的账户（账户可跨账本共用，P2-2 起走 account_ledgers 关系表） */
    val accounts: StateFlow<List<Account>> =
        key.flatMapLatest { (db, id) -> db.accountDao().observeForLedger(id) }
            .stateInShared(emptyList())

    /**
     * v2.13.1step 兜底：不经过账本关联表的全部账户。
     *
     * 账户编辑页 / 逐月流水页用它做 fallback：万一关联表真的缺了行，
     * 这两个页面也应该显示「不在当前账本」，而不是「账户不存在」。
     */
    val accountsUnfiltered: StateFlow<List<Account>> =
        dbReady.flatMapLatest { it.accountDao().observeAll() }.stateInShared(emptyList())

    /**
     * v2.53.0：**含回收站**的全量账户，只给「显示名字」用。
     *
     * 账户删除是软删（`deletedAt`），名字一直在库里；但所有常规查询都带 `deletedAt = 0`，
     * 于是被删账户的账单只能显示「已删除账户」—— 名字明明在，只是没去取。
     * 现在统一走这份列表：`accountLabel` 命中软删账户时渲染成「工资卡（已删除）」。
     *
     * ⚠️ 只读用途：别拿它做选择器 / 余额 / 统计口径，那些仍走 [accounts]。
     */
    val accountsWithDeleted: StateFlow<List<Account>> =
        dbReady.flatMapLatest { db ->
            combine(db.accountDao().observeAll(), db.accountDao().observeTrash()) { live, trash ->
                live + trash
            }
        }.stateInShared(emptyList())

    /**
     * v2.53.0：`id → 账户`（含回收站），列表行 / 下钻 / 备份预览统一读这份做名字解析。
     * 与 [accountsWithDeleted] 同一份数据，只是预先建成 Map，省掉每个屏各自 associateBy。
     */
    val accountById: StateFlow<Map<Long, Account>> =
        accountsWithDeleted.map { list -> list.associateBy { it.id } }.stateInShared(emptyMap())

    /** 账户页显示用：默认过滤掉隐藏账户 */
    val visibleAccounts: StateFlow<List<Account>> =
        combine(accounts, _showHiddenAccounts) { list, show ->
            if (show) list else list.filter { !it.hidden }
        }.stateInLazy(emptyList())

    val categories: StateFlow<List<Category>> =
        key.flatMapLatest { (db, id) -> db.categoryDao().observeByLedger(id) }
            .stateInShared(emptyList())

    /** 当前账本的账户类型（N19 自定义分组）：切换账本时随之切换 */
    val accountTypes: StateFlow<List<AccountTypeEntity>> =
        key.flatMapLatest { (db, id) ->
            db.accountTypeDao().observeByLedger(id).map { list ->
                // 兜底：一个类型都没有（老库升级异常 / 从旧备份恢复）时补上预设类型，保证界面不空
                if (list.isEmpty() && id > 0L) {
                    db.accountTypeDao().insertAll(Seed.presetAccountTypes(id))
                }
                list
            }
        }.stateInLazy(emptyList())

    /** 当前账本的互转类型（N26 自定义互转胶囊）：切换账本时随之切换 */
    val transferKinds: StateFlow<List<TransferKindEntity>> =
        key.flatMapLatest { (db, id) ->
            db.transferKindDao().observeByLedger(id).map { list ->
                // 兜底：一个都没有（老库升级异常 / 从旧备份恢复）时补上预设，保证胶囊不空
                if (list.isEmpty() && id > 0L) {
                    db.transferKindDao().insertAll(Seed.presetTransferKinds(id))
                }
                list
            }
        }.stateInLazy(emptyList())

    /** 当前账本的自定义标签（N38）：不作预设播种，用户用到才新建 */
    val tags: StateFlow<List<TagEntity>> =
        key.flatMapLatest { (db, id) -> db.tagDao().observeByLedger(id) }
            .stateInLazy(emptyList())

    /**
     * 当前账本的记账模板（v2.42.0 · §8.6）。
     *
     * 排序在 SQL 里做完（置顶 → 用得多的 → 新建的），这里不再排一遍 ——
     * 面板横条和模板管理页用的是同一份顺序，避免两处各排一套导致「管理页里第一，
     * 面板里第三」这种对不上的情况。
     */
    val templates: StateFlow<List<BillTemplate>> =
        key.flatMapLatest { (db, id) -> db.templateDao().observeByLedger(id) }
            .stateInLazy(emptyList())

    /**
     * 当前账本的应收应付（N44）：**不计入余额、不进主页账单流**（余额只统计 txn 表），
     * 只在上方「记账本」入口内的应收应付模块里展示。
     */
    val arAps: StateFlow<List<ArAp>> =
        key.flatMapLatest { (db, id) -> db.arApDao().observeByLedger(id) }
            .stateInLazy(emptyList())

    /**
     * 当前账本「账单 id -> 标签名」映射（N38）：列表 / 详情展示用。
     * 由数据库一次 JOIN 取回后按 txnId 分组，避免列表逐行查询（与借贷未结金额同一思路）。
     */
    val txnTagMap: StateFlow<Map<Long, List<String>>> =
        key.flatMapLatest { (db, id) -> db.tagDao().observeTagNamesByLedger(id) }
            .map { list -> list.groupBy({ it.txnId }, { it.name }) }
            .stateInShared(emptyMap())

    /** v2.40.0 · §8.1：账单 → 标签 id（搜索的标签筛选用，按 id 判不按名字） */
    val txnTagIds: StateFlow<Map<Long, List<Long>>> =
        key.flatMapLatest { (db, id) -> db.tagDao().observeTagIdsByLedger(id) }
            .map { list -> list.groupBy({ it.txnId }, { it.tagId }) }
            .stateInShared(emptyMap())

    /**
     * 当前查看的账单的小票照片（N56）：详情页进入时用 [openReceipts] 设好 txnId，
     * 增删照片后列表实时刷新；没有小票时自然为空列表。
     */
    internal val _receiptTxnId = MutableStateFlow(0L)
    val receiptPhotos: StateFlow<List<ReceiptPhoto>> =
        _receiptTxnId.flatMapLatest { id ->
            if (id <= 0L) flowOf(emptyList())
            else dbReady.flatMapLatest { it.receiptPhotoDao().observeByTxn(id) }
        }.stateInLazy(emptyList())


    val txns: StateFlow<List<Txn>> =
        key.flatMapLatest { (db, id) -> db.txnDao().observeByLedger(id) }
            // 内容没变就不往下走，避免整页跟着重算（Room 失效回调可能重复触发）
            .distinctUntilChanged()
            .stateInShared(emptyList())

    /**
     * 备注记忆（N22）：当前账本里用过的备注，去重后按「最近使用 → 使用次数」排序。
     *
     * v2.26.0：从「在全量账单上 groupBy」改成 SQL 聚合（GROUP BY note）。
     * 原来每保存一笔都要把整本账扫一遍，才换来几十条候选；现在由 SQLite 处理，
     * 而且账单 Flow 变动不再带着这个列表一起重算。排序语义不变。
     */
    val noteHistory: StateFlow<List<String>> =
        key.flatMapLatest { (db, id) -> db.txnDao().observeNoteHistory(id, NOTE_HISTORY_LIMIT) }
            .map { list -> list.map { it.note } }
            .stateInLazy(emptyList())

    /**
     * 商家记忆（v2.37.0）：当前账本里用过的商家，去重后按「最近使用 → 使用次数」排序。
     *
     * 与 [noteHistory] 完全同构（同一个 SQL 聚合套路，列换成 merchant）：
     * 记一笔点「商家」胶囊时给候选，同一家店不用每次重打。
     */
    val merchantHistory: StateFlow<List<String>> =
        key.flatMapLatest { (db, id) -> db.txnDao().observeMerchantHistory(id, NOTE_HISTORY_LIMIT) }
            .map { list -> list.map { it.merchant } }
            .stateInLazy(emptyList())

    val rules: StateFlow<List<RecurringRule>> =
        key.flatMapLatest { (db, id) -> db.ruleDao().observeByLedger(id) }
            .stateInShared(emptyList())

    val currentLedger: StateFlow<Ledger?> =
        combine(ledgers, _currentLedgerId) { list, id -> list.firstOrNull { it.id == id } }
            .stateInShared(null)

    /**
     * 当前账本的投资理财持仓（v2.76.0 / 口径改于 v2.76.1）。
     *
     * 持仓**不参与** [balances]：余额永远是「初始余额 + 流水」，所以从别的账户转进来
     * 的钱一定在账上。持仓只表示「这笔钱分配给了哪些产品」，未分配额度由
     * `InvestLogic.unallocatedCents(余额, 已分配)` 现算。
     */
    val holdings: StateFlow<List<Holding>> =
        key.flatMapLatest { (db, id) -> db.holdingDao().observeByLedger(id) }
            .stateInShared(emptyList())

    /**
     * 当前账本的定投计划（v2.77.0）。
     *
     * 只做展示与开关；真正的扣款在 `Repository.runDueAutoInvest`，由 [runDueAutoInvest]
     * 在 App 启动时调一次（纯本地记账不常驻后台）。
     */
    val autoInvests: StateFlow<List<AutoInvest>> =
        key.flatMapLatest { (db, id) -> db.autoInvestDao().observeByLedger(id) }
            .stateInShared(emptyList())

    /**
     * 当前账本的子账户流水（v2.78.0）。
     *
     * 每只持仓（子账户）点进去看到的那份时间线：建仓 / 加仓 / 定投 / 卖出 / 分红 /
     * 红利再投 / 更新净值。⚠️ 这是流水不是账单，**不参与余额计算**；
     * 真正动钱的那几笔同时也写进了 txn，账单页照样能看到。
     */
    val holdingLogs: StateFlow<List<HoldingLog>> =
        key.flatMapLatest { (db, id) -> db.holdingLogDao().observeByLedger(id) }
            .stateInShared(emptyList())

    /**
     * 当前账本的基金分组（v2.79.0）—— 和账户类型同构，纯展示用。
     *
     * 理财账户页把子账户按它分段：「指数基金」「债基」「黄金」……
     * 不影响余额 / 市值 / 盈亏任何口径。
     */
    val holdingGroups: StateFlow<List<HoldingGroup>> =
        key.flatMapLatest { (db, id) -> db.holdingGroupDao().observeByLedger(id) }
            .stateInShared(emptyList())

    val balances: StateFlow<List<AccountBalance>> =
        combine(accounts, txns) { a, t -> repo().balancesOf(a, t) }
            .stateInLazy(emptyList())

    val netWorth: StateFlow<NetWorth> =
        combine(balances, accounts) { list, accs ->
            // N20：净资产 / 总资产 / 总负债只统计「计入净资产」的账户（余额展示不受影响）
            val counted = accs.filter { it.countInNetWorth }.map { it.id }.toSet()
            val included = list.filter { counted.contains(it.account.id) }
            NetWorth(
                assetsCents = included.filter { it.balanceCents > 0 }.sumOf { it.balanceCents },
                debtsCents = included.filter { it.balanceCents < 0 }.sumOf { -it.balanceCents },
                excludedCount = list.size - included.size
            )
        }.stateInLazy(NetWorth())

    // ---------------- 统计 ----------------

    /**
     * N20：当前账本下「不计入净资产」的账户 id 集合。
     * 这些账户的余额与流水照常展示、可以记账、可以看流水，但不参与任何统计口径。
     * 界面层自己做的汇总（首页每日表头、明细页摘要、小票、桌面小组件）也用它过滤。
     * v2.86.1：**数据源必须是含回收站的那份**（`accountsWithDeleted`）。
     *
     * 以前读的是 `accounts`（只含活着的账户）。「删除账户但保留账单」时账户进回收站、
     * 账单留在流水里 —— 活账户集合里再也读不到它的 `countInNetWorth`，
     * 于是一个本来「不计入净资产」的账户被删掉之后，它名下那些账单**重新回到了统计里**，
     * 分类排行 / 支出合计当场变大。删除只该改变「账户本身在不在列表里」，不该改变账单口径。
     */
    val statsExcludedAccountIds: StateFlow<Set<Long>> =
        accountsWithDeleted.map { Repository.statsExcludedAccountIds(it) }
            .stateInShared(emptySet())

    /**
     * v2.88.0：首页日牌堆的取数窗口。
     *
     * 牌堆一次铺 9 张（锚点 ±4），尺子能拖到「今天 −45 天 ~ 今天 +10 天」。
     * 窗口按这个范围**一次订阅**：拖动只改 UI 层的 `dayFloat`，不再每跨一天查一次库；
     * 记账后 Flow 一变，整叠牌和月度条同时刷新。
     *
     * 口径走 [buildDeckDays]（内部复用统计口径），和总览、明细页表头必须一致。
     */
    val homeDeckDays: StateFlow<Map<LocalDate, DeckDay>> =
        combine(_currentLedgerId, _today, statsExcludedAccountIds) { id, today, excluded ->
            Triple(id, today, excluded)
        }.flatMapLatest { (id, today, excluded) ->
            dbReady.flatMapLatest { db ->
                db.txnDao().observeByLedgerBetween(
                    id,
                    DateFmt.toMillis(today.minusDays(DeckBackDays.toLong())),
                    DateFmt.toMillis(today.plusDays(DeckAheadDays.toLong() + 1))
                ).map { list -> buildDeckDays(list, excluded) }
            }
        }.stateInLazy(emptyMap())

    /**
     * v2.31.0：**统计区间的唯一真相**。
     *
     * 总览、报表、日历、下钻明细全部由它派生（见 [StatsPeriod]）。
     * 以前「这段时间算哪几天」在五处各写一遍，其中三处算错：
     * 报表的环比去查上一期时账单不在取数窗口里（自定义区间恒为 0）、
     * 分类逐月趋势要回看 12 个月但窗口只给了 6 个月、日历拿全表且没过「不计入净资产」口径。
     */
    val statsPeriod: StateFlow<StatsPeriod> =
        combine(_periodKind, _anchor, _rangeStart, _rangeEnd) { kind, anchor, rs, re ->
            StatsPeriod.of(kind, anchor, rs, re)
        }.stateInShared(StatsPeriod.month(LocalDate.now()))

    /**
     * N20 + N60：统计页用的账单——按 [StatsPeriod.fetchRange] 从库里取
     * （不再全量读内存），再按「不计入净资产」账户过滤（口径见 [statsExcludedAccountIds]）。
     *
     * v2.31.0：窗口从「只看趋势」扩到「趋势 + 上一期 + 12 个月分类趋势」。
     * 以前窗口只按趋势开，环比和分类趋势就去查根本不存在的账单，结果恒为 0。
     * 账户余额（balances）、账单列表、编辑删除等仍用完整的 [txns]，不受影响。
     */
    private val statsTxns: StateFlow<List<Txn>> =
        combine(statsPeriod, _currentLedgerId, statsExcludedAccountIds) { period, id, excluded ->
            Triple(period, id, excluded)
        }.flatMapLatest { (period, id, excluded) ->
            val (windowStart, windowEnd) = period.fetchRange
            dbReady.flatMapLatest { db ->
                db.txnDao().observeByLedgerBetween(id, windowStart, windowEnd)
                    .map { list ->
                        if (excluded.isEmpty()) list
                        else list.filter { Repository.inStatsAccountScope(it, excluded) }
                    }
            }
        }.stateInLazy(emptyList())

    /**
     * 当月收支（首页用）。N60：改 SQL 聚合（TxnDao.observeMonthIncomeExpense），
     * 口径与原来的 Kotlin 实现逐条对齐：只算收入 / 支出、排除「不计入收支」、
     * 按实计金额（金额−退款−优惠+手续费，下限 0）、排除「不计入净资产」账户的流水。
     * 勾了「不计入收支」的账单不计入，但它仍会改变账户余额。
     */
    val monthStats: StateFlow<Pair<Long, Long>> =
        combine(accounts, _anchor, _currentLedgerId) { accs, a, id -> Triple(accs, a, id) }
            .flatMapLatest { (accs, a, id) ->
                val (s, e) = DateFmt.monthRange(a)
                // 空集合传哨兵 -1：NOT IN (-1) 恒真，等价于「没有排除账户」
                val excluded = Repository.statsExcludedAccountIds(accs)
                    .let { if (it.isEmpty()) setOf(-1L) else it }
                dbReady.flatMapLatest {
                    it.txnDao().observeMonthIncomeExpense(id, s, e, excluded)
                        .map { sum -> sum.incomeCents to sum.expenseCents }
                }
            }.stateInShared(0L to 0L)

    /**
     * 当月预算口径的支出（不含「不计入预算」的账单）。
     * 预算不含这类账单，但收入 / 支出统计仍然算它。N60：改 SQL 聚合。
     */
    val budgetUsedCents: StateFlow<Long> =
        combine(accounts, _anchor, _currentLedgerId) { accs, a, id -> Triple(accs, a, id) }
            .flatMapLatest { (accs, a, id) ->
                val (s, e) = DateFmt.monthRange(a)
                val excluded = Repository.statsExcludedAccountIds(accs)
                    .let { if (it.isEmpty()) setOf(-1L) else it }
                dbReady.flatMapLatest { it.txnDao().observeBudgetUsedCents(id, s, e, excluded) }
            }.stateInShared(0L)

    // ---------------- 自定义预算（N30） ----------------

    /** 当前账本的自定义预算定义（含已暂停的） */
    val budgets: StateFlow<List<Budget>> =
        key.flatMapLatest { (db, id) -> db.budgetDao().observeByLedger(id) }
            .stateInShared(emptyList())

    /**
     * 自定义预算的进度：已用金额走后台线程算（账单量大时也不会卡主线程）。
     *
     * 已用口径与月度预算完全一致：区间内 + 匹配绑定条件（分类 / 账户 / 关键词）
     * + 口径（支出用 countsInBudget，收入用对称判定）+ 实计金额 effectiveCents
     * + N20「不计入净资产」账户的流水不计入（inStatsAccountScope）。
     *
     * v2.63.1：把分类树一起喂进去 —— 绑一级分类的预算要把它下面所有二级也算进来，
     * 否则「餐饮」预算在只记二级分类的用户那儿永远是 0。
     */
    val budgetProgress: StateFlow<List<BudgetProgress>> =
        combine(budgets, txns, statsExcludedAccountIds, categories) { list, all, excluded, cats ->
            val today = LocalDate.now()
            val parents = Repository.categoryParents(cats)
            list.map { b ->
                BudgetProgress(
                    budget = b,
                    usedCents = Repository.budgetUsedCents(b, all, excluded, today, parents),
                    phase = Repository.budgetPhase(b, today),
                    carriedCents = BudgetPeriod.carryOverCents(b, all, excluded, today, parents)
                )
            }
        }.stateInShared(emptyList())

    // ---------------- 攒钱计划（v2.64.0） ----------------
    /** 当前账本的攒钱计划（未完成在前） */
    val savingPlans: StateFlow<List<SavingPlan>> =
        key.flatMapLatest { (db, id) -> db.savingPlanDao().observeByLedger(id) }
            .stateInShared(emptyList())

    /**
     * 攒钱计划的进度：与预算一样在后台线程算。
     *
     * 口径见 [SavingLogic]：来源之间是「或」，分类绑一级含其二级，
     * 时段内 + 排除「不计入净资产」账户 + 实计金额。
     */
    val savingProgress: StateFlow<List<SavingProgress>> =
        combine(savingPlans, txns, statsExcludedAccountIds, categories) { plans, all, excluded, cats ->
            SavingLogic.progressOf(plans, all, excluded, Repository.categoryParents(cats))
        }.stateInShared(emptyList())

    // ---------------- 报销管理（v2.69.0） ----------------

    /** 当前账本的报销单（按报销日期倒序） */
    val reimbursements: StateFlow<List<Reimburse>> =
        key.flatMapLatest { (db, id) -> db.reimburseDao().observeByLedger(id) }
            .stateInShared(emptyList())

    /** 全部报销成员明细：列表页显示「N 笔」时一次性取完，不逐单查 */
    val reimburseItems: StateFlow<List<ReimburseItem>> =
        dbReady.flatMapLatest { db -> db.reimburseDao().observeAllItems() }
            .stateInShared(emptyList())

    /** 要提交的报销草稿：勾选中的账单 id（跨「待报销列表 → 确认页」传参） */
    internal val _reimburseDraft = MutableStateFlow<Set<Long>>(emptySet())
    val reimburseDraft: StateFlow<Set<Long>> = _reimburseDraft

    /** 刚提交成功：回到中心页时自动切到「报销记录」，不用用户自己去翻 */
    internal val _reimburseDone = MutableStateFlow(false)
    val reimburseDone: StateFlow<Boolean> = _reimburseDone

    fun consumeReimburseDone() {
        _reimburseDone.value = false
    }



    /**
     * v2.31.0：**一次扫描算出全部聚合**（见 [StatsBundle]）。
     *
     * 总览页和报表页以前各扫一遍同一批账单、各自算一套数字，日历页扫第三遍，
     * 所以同一段时间能给出三种结果。现在三个页面读的是同一个 bundle 的不同投影。
     */
    internal val statsBundle: StateFlow<StatsBundle> =
        combine(
            // v2.53.0：名字查询用「含回收站」的全量账户，否则已删账户会被并成同一个
            // 「未知账户」—— 排行里几个已删账户的金额挤在一起，还分不清是哪个
            combine(statsTxns, categories, accountsWithDeleted) { t, c, a -> Triple(t, c, a) },
            // v2.39.0：标签排行要标签映射，口径开关要一起参与重组
            combine(statsPeriod, _flowMode, _catMode, txnTagMap) { p, f, m, tags ->
                Triple(p, f, m) to tags
            },
            combine(currentLedger, _refundAsIncome) { l, r -> l to r }
        ) { (txns, cats, accs), rest, ledgerCal ->
            val (period, flow, catMode) = rest.first
            buildStatsBundle(
                list = txns,
                cats = cats,
                accs = accs,
                period = period,
                flow = flow,
                catMode = catMode,
                nowMs = System.currentTimeMillis(),
                monthlyBudgetCents = ledgerCal.first?.monthlyBudgetCents ?: 0L,
                ledgerName = ledgerCal.first?.name ?: "账本",
                tagMap = rest.second,
                caliber = StatsCaliber(ledgerCal.second)
            )
        }.stateInLazy(StatsBundle.empty())

    /** 总览页要的形状（数字 / 环形图 / 趋势） */
    val periodStats: StateFlow<PeriodStats> =
        statsBundle.map { it.toPeriodStats() }.stateInLazy(PeriodStats())

    // ---------------- 收支日历（v2.32.0：并入总览页「日历」视图段） ----------------

    /**
     * 当月每天的收支（按日序排列，索引 0 = 1 号）。
     *
     * v2.15.3：不能用 [statsTxns]——后者的取数窗口跟着「按日 / 按月 / 按年」变，
     * 切到更早的月份时一条都取不到，日历就变成全零。
     * v2.31.0：改成查「日历自己那一月」的窗口，再走统一的 [buildDayStats]。
     * 老实现是拿**全表**扫一遍，而且没过「不计入净资产」账户的口径 ——
     * 同一个月的「本月合计」能和总览差出几千块（这正是三页对不上账的来源之一）。
     * v2.32.0：月份跟着统一锚点 [_anchor] 走，**不再有自己的 `_calAnchor`**——
     * 四个视图共用一条区间条，翻月就是翻区间（按日模式翻 7 天、按月翻月、按年翻年）。
     */
    private val calTxns: StateFlow<List<Txn>> =
        combine(_anchor, _currentLedgerId, statsExcludedAccountIds) { anchor, id, excluded ->
            Triple(anchor, id, excluded)
        }.flatMapLatest { (anchor, id, excluded) ->
            val period = StatsPeriod.month(anchor)
            dbReady.flatMapLatest { db ->
                db.txnDao().observeByLedgerBetween(id, period.startMs, period.endMs)
                    .map { list ->
                        if (excluded.isEmpty()) list
                        else list.filter { Repository.inStatsAccountScope(it, excluded) }
                    }
            }
        }.stateInLazy(emptyList())

    val calDays: StateFlow<List<DayStat>> =
        combine(calTxns, _anchor) { list, anchor -> buildDayStats(list, StatsPeriod.month(anchor)) }
            .stateInLazy(emptyList())


    /**
     * 借贷汇总：待收回 / 待归还（已扣除收回 / 还出的部分）。
     *
     * F16：这里刻意用**完整的 [txns]**，不走 [statsTxns] —— 借贷汇总独立于「是否计入净资产」口径。
     * 否则只要把借贷账户（或资金账户）勾成「不计入净资产」，整笔借贷就会被排除，汇总恒为 0。
     * 也与借贷下钻列表（走完整 txns）保持一致。
     */
    val lendSummary: StateFlow<Pair<Long, Long>> =
        txns.map { list -> Repository.lendTotals(list.filter { it.type == TxnType.LEND_BORROW }) }
            .stateInLazy(0L to 0L)

    val pendingRecurring: StateFlow<Int> =
        rules.map { list ->
            val now = System.currentTimeMillis()
            list.filter { it.enabled }.sumOf { RecurringEngine.pendingCount(it, now) }
        }.stateInShared(0)

    // ---------------- 报表（N9） ----------------

    /**
     * v2.7.1：报表与总览**共用同一份时间范围**（periodKind / anchor / rangeStart / rangeEnd），
     * 所以两页切期是同步的，导出的图片也跟随这个范围。
     *
     * v2.31.0：不再自己扫一遍账单，直接投影 [statsBundle] —— 两个页面的数字从此不可能不一致。
     */
    val reportStats: StateFlow<ReportStats> =
        statsBundle.map { it.toReportStats() }
            .stateInLazy(ReportStats("", "", emptyList(), 0, 0, 0, emptyList(), emptyList()))

    /**
     * v2.24：一年记账热力图。
     *
     * **不能用 [statsTxns]**：那个 Flow 的取数窗口跟着「按日 / 按月 / 按年」变
     * （按日只取 7 天），拿它铺 365 天会在「按日」模式下变成一片空白。
     * 这里单独按「今天往前一年多」查一次，与页面上的时间选择无关。
     *
     * 口径仍与统计一致：排除「不计入净资产」账户的账单，再交给 [HeatmapData] 过滤
     * 不计收支 / 回收站 / 未来日期。
     */
    val heatmap: StateFlow<HeatmapModel> =
        combine(_currentLedgerId, statsExcludedAccountIds) { id, excluded -> id to excluded }
            .flatMapLatest { (ledgerId, excluded) ->
                dbReady.flatMapLatest { db ->
                    val today = java.time.LocalDate.now()
                    // 多取一周，让 build 自己把首列对齐到周一，不会因为起点差几天丢格子
                    val fromMs = DateFmt.toMillis(today.minusDays(HeatmapData.DAYS.toLong() + 7))
                    val toMs = DateFmt.toMillis(today.plusDays(1))
                    db.txnDao().observeByLedgerBetween(ledgerId, fromMs, toMs).map { list ->
                        val scoped = if (excluded.isEmpty()) list
                        else list.filter { Repository.inStatsAccountScope(it, excluded) }
                        HeatmapData.build(scoped, today)
                    }
                }
            }
            .stateInLazy(HeatmapModel())

    // ---------------- 本地设置（主题、账户记忆） ----------------

    // ---------------- 高级功能开关（v2.8.0） ----------------
    // 默认全开（不改变现有用法）；一句话记帐是 Beta，默认关，需在「设置 → 高级功能」手动打开。
    //
    // ⚠️ 声明顺序：_prefsTick / prefs 必须在下面 boolFlow 的调用之前完成初始化。
    // Kotlin 属性按声明顺序赋值，放在后面会让 combine(dbReady, _prefsTick) 收到 null，
    // 启动时 combine 内部为每个源 flow 起的收集协程对 null 调 collect，直接 NPE 闪退
    // （v2.8.1 修复：日志 DefaultDispatcher-worker-7 · CombineKt$combineInternal$2$1）。
    // InitOrderTest 会静态守住这个顺序，改动这里时注意别把它挪到后面。
    internal val _prefsTick = MutableStateFlow(0L)
    internal val prefs by lazy {
        app.getSharedPreferences("bookkeeping_prefs", android.content.Context.MODE_PRIVATE)
    }

    /**
     * v2.66.0 · **账户页分组展开状态**（分组名 → 是否展开）。
     *
     * 以前 UI 每次重组都直接 `prefs.getStringSet(...)` 现读：读的值不进快照，
     * 组合只知道「这次算出来是 true/false」，写回却要靠点击那一刻的闭包 ——
     * 一旦闭包过期（分区重组 / 组名列表异步到位）就会写回一个**旧值**，
     * 表现成「不管我怎么点，下次进来还是老样子」。
     *
     * 现在只有一份真相：这个 map。UI 只读它，点击只改它，落盘是它的一件副产物。
     * 内存里立刻生效（哪怕落盘失败，本次会话也是对的），冷启动由 [init] 从 prefs 灌回来。
     */
    internal val _accountGroupsOpen = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val accountGroupsOpen: StateFlow<Map<String, Boolean>> = _accountGroupsOpen

    /**
     * v2.67.0 · **首页模块带**的顺序与显隐。
     *
     * 和 [accountGroupsOpen] 同一套思路：只有这一份真相，UI 只读、操作只改它，落盘是副产物。
     * 存的是模块 id 字符串而不是下标 —— 以后加模块、删模块，老数据不会错位。
     */
    internal val _homeModuleOrder = MutableStateFlow(HOME_MODULE_DEFAULT)
    val homeModuleOrder: StateFlow<List<String>> = _homeModuleOrder

    internal val _homeModuleHidden = MutableStateFlow<Set<String>>(emptySet())
    val homeModuleHidden: StateFlow<Set<String>> = _homeModuleHidden

    /**
     * v2.68.0 · **首页模块带是否展开**（折叠收纳）。
     *
     * 同 [accountGroupsOpen]：首页那条带子占 114dp + 标题行，不想天天看的人把它收起来，
     * 只留一行摘要。状态只有这一份，UI 只读、点击改它，落盘是副产物。
     */
    internal val _homeModulesOpen = MutableStateFlow(true)
    val homeModulesOpen: StateFlow<Boolean> = _homeModulesOpen

    // v2.39.0：口径开关的真实值只能在这里读（prefs 刚初始化完），见 _refundAsIncome 的注释
    init {
        _accountGroupsOpen.value = readAccountGroupsOpen()
        _homeModuleOrder.value = readHomeModuleOrder()
        _homeModuleHidden.value = readHomeModuleHidden()
        _homeModulesOpen.value = prefs.getBoolean("home_modules_open", true)
        _refundAsIncome.value = prefs.getBoolean("refund_as_income", false)
        // v2.49.0：色弱配色要在第一帧之前生效，否则冷启动会先闪一下红绿再变蓝橙
        val cb = prefs.getBoolean("color_blind", false)
        _colorBlind.value = cb
        com.qingjizhang.app.ui.theme.ColorAccessibility.restore(cb)
    }

    /**
     * v2.9.0：首启引导是否已完成。
     *
     * 区分新老用户的方式：全新安装的 prefs 是空的且没有 `onboarded` 键 → 显示引导；
     * 老安装已经有一堆设置但没有这个键 → 视为已完成，**不补看引导**（升级用户不该被打扰）。
     */
    internal val _onboarded = MutableStateFlow(prefs.getBoolean("onboarded", prefs.all.isNotEmpty()))
    val onboarded: StateFlow<Boolean> = _onboarded

    /**
     * v2.10.0：上次「校验备份」的时间（备份预览成功即算校验过一次），0 = 从未校验。
     *
     * 为什么要记：多数人从没试过恢复，等换手机那天才发现备份是坏的。
     * 备份页据此提示「多久没确认过备份能打开」。
     */
    internal val _lastVerifyAt = MutableStateFlow(prefs.getLong("backup_last_verify", 0L))
    val lastVerifyAt: StateFlow<Long> = _lastVerifyAt

    /** v2.10.0：预览成功 → 记一次校验时间 */
    fun markBackupVerified() {
        val now = System.currentTimeMillis()
        prefs.edit().putLong("backup_last_verify", now).apply()
        _lastVerifyAt.value = now
    }

    fun finishOnboarding() {
        prefs.edit().putBoolean("onboarded", true).apply()
        _onboarded.value = true
    }

    private fun boolFlow(key: String, default: Boolean): StateFlow<Boolean> =
        combine(dbReady, _prefsTick) { _, _ ->
            prefs.getBoolean(key, default)
        }.stateInLazy(default)

    val advArAp: StateFlow<Boolean> = boolFlow("adv_arap", true)
    val advLend: StateFlow<Boolean> = boolFlow("adv_lend", true)
    val advCustomBudget: StateFlow<Boolean> = boolFlow("adv_custom_budget", true)
    val advTags: StateFlow<Boolean> = boolFlow("adv_tags", true)

    /**
     * v2.15.2：账户卡面颜色是否映射到列表（账户列表页 + 记一笔选账户）。
     * 关掉后列表沿用「按账户类型着色」的老样子。
     */
    val cardColorInList: StateFlow<Boolean> = boolFlow("ui_card_color_in_list", true)
    val advReceipt: StateFlow<Boolean> = boolFlow("adv_receipt", true)


    /** v2.9.0：每月自动备份开关（默认开；数据安全是核心卖点，默认替用户兜住） */
    val autoBackupOn: StateFlow<Boolean> = boolFlow("auto_backup_on", true)

    fun setAdv(key: String, on: Boolean) {
        prefs.edit().putBoolean(key, on).apply()
        _prefsTick.value++
    }

    // ---------------- 记账建议（P0-1） / 减弱视觉效果（P1） / 异常检测（P1-3） ----------------
    // 这三个都直接读 prefs，所以声明放在 prefs 之后（Kotlin 属性按声明顺序初始化）

    /** 液态玻璃总开关（v2.27.0）：关掉后全 App 的玻璃退成实心卡片，即「普通界面」 */
    private val _glassEnabled = MutableStateFlow(resolveGlassEnabled(prefs))
    val glassEnabled: StateFlow<Boolean> = _glassEnabled

    fun setGlassEnabled(on: Boolean) {
        prefs.edit().putBoolean("ui_glass", on).apply()
        _glassEnabled.value = on
        viewModelScope.launch {
            _snack.emit(if (on) "已开启液态玻璃" else "已关闭液态玻璃，改为普通界面")
        }
    }

    /**
     * 底栏玻璃（v2.28.0）：底栏胶囊 / 悬浮加号 / 选中珠。
     *
     * 底栏是常驻控件，每帧都在采样背景；卡片只在你操作时存在。所以这两件事
     * 性能代价完全不同，需要能分开关。默认 true（老用户行为不变）。
     */
    private val _glassBar = MutableStateFlow(resolveGlassBar(prefs))
    val glassBar: StateFlow<Boolean> = _glassBar

    fun setGlassBar(on: Boolean) {
        prefs.edit().putBoolean("ui_glass_bar", on).apply()
        _glassBar.value = on
        viewModelScope.launch {
            _snack.emit(if (on) "底栏已开启玻璃" else "底栏已改为普通样式")
        }
    }

    /**
     * 卡片玻璃（v2.28.0）：弹窗 / 浮层 / 玻璃按钮 / 滑块 / 分段轨道。
     *
     * 关掉后这些面全变实心卡片；弹窗同时退回系统 Dialog（没有玻璃就不需要那条浮层通道了）。
     */
    private val _glassCard = MutableStateFlow(resolveGlassCard(prefs))
    val glassCard: StateFlow<Boolean> = _glassCard

    fun setGlassCard(on: Boolean) {
        prefs.edit().putBoolean("ui_glass_card", on).apply()
        _glassCard.value = on
        viewModelScope.launch {
            _snack.emit(if (on) "弹窗与卡片已开启玻璃" else "弹窗与卡片已改为普通样式")
        }
    }

    /**
     * 全局动效档位（v2.30.0）。
     *
     * 之前是「减少动效」一个布尔，只关全息倾斜。现在扩成四档，管页面转场、按压、
     * 展开收起、全息倾斜全部 —— 老的 `reduce_effects` 只用来做一次性迁移：
     * 没写过 `motion_level` 的老用户，如果以前开过「减少动效」就落到「关闭」档。
     */
    private val _motionLevel = MutableStateFlow(
        resolveMotionLevel(
            ordinal = if (prefs.contains("motion_level")) prefs.getInt("motion_level", 2) else null,
            legacyReduce = prefs.getBoolean("reduce_effects", false)
        ).also { prefs.edit().putInt("motion_level", it.ordinal).apply() }
    )
    val motionLevel: StateFlow<AppMotionLevel> = _motionLevel

    /** 兼容老开关语义：等于「动效关闭」，全息倾斜据此判断 */
    private val _reduceEffects = MutableStateFlow(_motionLevel.value == AppMotionLevel.Off)
    val reduceEffects: StateFlow<Boolean> = _reduceEffects

    fun setMotionLevel(level: AppMotionLevel) {
        prefs.edit().putInt("motion_level", level.ordinal).apply()
        _motionLevel.value = level
        _reduceEffects.value = level == AppMotionLevel.Off
        viewModelScope.launch {
            _snack.emit(if (level == AppMotionLevel.Off) "已关闭所有动画" else "动效已设为「${level.label}」")
        }
    }

    /** @deprecated v2.30.0：改用 [setMotionLevel]。保留是因为系统层面还有调用点 */
    fun setReduceEffects(on: Boolean) {
        setMotionLevel(if (on) AppMotionLevel.Off else AppMotionLevel.Standard)
    }

    /**
     * 底栏选中态（v2.21.0）：有人不喜欢「阴影变成珠子」那套动画，所以给三档。
     *   0 = 互变（默认）：按下浮起玻璃珠，到站落回淡阴影
     *   1 = 常驻玻璃珠：选中块一直是玻璃
     *   2 = 常驻淡阴影：选中块永远是那块影子，点击只滑动不变材质
     * 存 Int 而不是字符串，跟主题色同一套老办法。
     */
    private val _bottomBeadMode = MutableStateFlow(prefs.getInt("bottom_bead_mode", 0))
    val bottomBeadMode: StateFlow<Int> = _bottomBeadMode

    fun setBottomBeadMode(mode: Int) {
        prefs.edit().putInt("bottom_bead_mode", mode).apply()
        _bottomBeadMode.value = mode
    }

    /** 记账建议开关（默认开启） */
    private val _suggestEnabled = MutableStateFlow(prefs.getBoolean("suggest_enabled", true))
    val suggestEnabled: StateFlow<Boolean> = _suggestEnabled
    fun setSuggestEnabled(on: Boolean) {
        prefs.edit().putBoolean("suggest_enabled", on).apply()
        _suggestEnabled.value = on
        viewModelScope.launch {
            _snack.emit(if (on) "已开启记账建议（纯本地，按你的历史习惯推荐）" else "已关闭记账建议")
        }
    }

    /**
     * v2.16.0（P0-3）：总览「分类图样式」——0 环形（默认）/ 1 随重力气泡。
     *
     * 气泡图是纯装饰性图表，也是 2.15.19~2.15.23 五个版本的主要 bug 源
     * （入口被挤 → 控件挤爆 → 没动画 → 文字溢出）。所以降级为可选：
     * 默认环形（信息密度高、稳定），选择会被记住，设置里也能改。
     */
    private val _chartStyle = MutableStateFlow(prefs.getInt("cat_chart_style", 0).coerceIn(0, 1))
    val chartStyle: StateFlow<Int> = _chartStyle

    fun setChartStyle(style: Int) {
        val v = style.coerceIn(0, 1)
        prefs.edit().putInt("cat_chart_style", v).apply()
        _chartStyle.value = v
    }

    /**
     * v2.21.1：报表页的分类呈现方式——0 表格（默认）/ 1 气泡。
     *
     * 和总览页的 [chartStyle] 分开存：两页用途不同，总览是「扫一眼占比」，
     * 报表是「看数字办事」，同一个开关会互相干扰。
     */
    private val _reportChartStyle = MutableStateFlow(prefs.getInt("report_cat_style", 0).coerceIn(0, 1))
    val reportChartStyle: StateFlow<Int> = _reportChartStyle

    fun setReportChartStyle(style: Int) {
        val v = style.coerceIn(0, 1)
        prefs.edit().putInt("report_cat_style", v).apply()
        _reportChartStyle.value = v
    }

    /**
     * v2.15.25：记一笔的分类选择样式——0 胶囊（旧版外观）/ 1 圆形网格（默认）。
     *
     * 换成圆形网格是因为有用户反馈「胶囊里的图标太小、认不出」。网格默认开启，
     * 老用户想退回胶囊在「设置 → 外观 → 分类选择样式」里切。
     */
    private val _catPickStyle = MutableStateFlow(prefs.getInt("cat_pick_style", 1).coerceIn(0, 1))
    val catPickStyle: StateFlow<Int> = _catPickStyle

    fun setCatPickStyle(style: Int) {
        val v = style.coerceIn(0, 1)
        prefs.edit().putInt("cat_pick_style", v).apply()
        _catPickStyle.value = v
    }

    /**
     * v2.16.2：傻瓜模式（Beta）——记一笔只保留 一级分类 / 金额 / 备注 / 时间。
     *
     * 用户反馈「记一笔太复杂」，所以给一个极简录入面；关掉就回到完整模式，数据完全共用。
     * 开关在「设置 → 记一笔 → 傻瓜模式（Beta）」，默认关。
     */
    private val _simpleMode = MutableStateFlow(prefs.getBoolean("simple_entry_beta", false))
    val simpleMode: StateFlow<Boolean> = _simpleMode

    fun setSimpleMode(on: Boolean) {
        prefs.edit().putBoolean("simple_entry_beta", on).apply()
        _simpleMode.value = on
    }

    /**
     * v2.16.2：傻瓜模式里没指定账户的支出（accountId = 0）。
     *
     * 首页据此提示「有 N 笔支出没选账户」——这些账进了收支统计与预算，
     * 但没进任何账户余额，补上账户才会算进余额。
     */
    val unassignedExpenseTxns: StateFlow<List<Txn>> =
        txns.map { list ->
            list.filter { it.accountId == 0L && it.type == TxnType.EXPENSE }
        }.stateInShared(emptyList())

    /** 补账户：把这些「未指定账户」的账挂到某个账户上 */
    fun assignTxnAccount(txn: Txn, accountId: Long) {
        if (accountId == 0L) return
        scope.launch {
            runCatching {
                repo().updateTxn(txn.copy(accountId = accountId))
            }.onFailure { _snack.emit(UserError.text("补账户失败", it)) }
        }
    }

    private val _ignoredAnomalies = MutableStateFlow(
        prefs.getStringSet("ignored_anomalies", emptySet())?.toSet() ?: emptySet()
    )

    /** 首页横幅用：疑似重复扣款 / 金额偏高（用户忽略过的不再出现） */
    val anomalies: StateFlow<List<AnomalyDetector.Flag>> =
        combine(txns, _ignoredAnomalies) { list, ignored ->
            AnomalyDetector.detect(list).filter { it.key !in ignored }
        }.stateInShared(emptyList())

    fun ignoreAnomaly(key: String) {
        val next = _ignoredAnomalies.value + key
        prefs.edit().putStringSet("ignored_anomalies", next).apply()
        _ignoredAnomalies.value = next
        viewModelScope.launch { _snack.emit("已忽略这条提示") }
    }

    /**
     * v2.39.0 · §10：洞察 2.0。
     *
     * 输入全部来自已有 Flow（区间聚合 + 上一期明细 + 三处通知计数 + 标签覆盖），
     * **不新增查询**、不落库。区间一变，摘要与全文一起变。
     *
     * 声明位置有讲究：用到 [unassignedExpenseTxns] / [anomalies]，所以必须在它们之后
     * （Kotlin 属性按声明顺序初始化）。
     */
    internal val insightReport: StateFlow<InsightReport> =
        combine(
            statsBundle,
            categories,
            combine(unassignedExpenseTxns, anomalies, pendingRecurring) { u, a, r ->
                Triple(u.size, a.size, r)
            },
            combine(statsTxns, txnTagMap) { t, m -> t to m }
        ) { b, cats, counts, tm ->
            val (txns, tagMap) = tm
            // 无标签只统计「本期 · 计入收支 · 支出」，和 D7 的说法对齐
            val noTag = txns.count {
                it.dateMillis >= b.period.startMs && it.dateMillis < b.period.endMs &&
                    Repository.countsInStats(it) && it.type == TxnType.EXPENSE &&
                    tagMap[it.id].isNullOrEmpty()
            }
            buildInsightReport(
                b = b,
                cats = cats,
                prevTxns = txns,
                unassignedCount = counts.first,
                anomalyCount = counts.second,
                recurringCount = counts.third,
                noTagCount = noTag
            )
        }.stateInLazy(buildInsightReport(StatsBundle.empty(), emptyList()))

    // ---------------- v2.39.0 · §9 通知中心 ----------------

    /** 已读的 key 集合（prefs 持久化；只影响角标，不影响条目显示） */
    private val _ackedNotices = MutableStateFlow(
        prefs.getStringSet("notice_acked", emptySet())?.toSet() ?: emptySet()
    )

    /**
     * v2.43.0：月末结账提醒。
     *
     * 只依赖「当前账本的账单日期集合」+ 系统当天，所以是一次 map 不是一次扫描：
     * 真正的判定（窗口、门槛）全在 [MonthClose.evaluate] 这个纯函数里，有单测。
     * 日期跨天时不主动重算（App 一直在前台跨月是极小概率），下次启动自然会重来。
     */
    internal val monthCloseNotice: StateFlow<MonthCloseInfo?> =
        combine(txns, _today) { list, today ->
            MonthClose.evaluate(
                today = today,
                recorded = list.map { DateFmt.dateOf(it.dateMillis) }.toSet()
            )
        }.stateInLazy(null)

    /**
     * v2.49.0：当前账本里未结清的往来款。
     *
     * 应收应付是「还没真正发生的钱」——不计余额、不进账单流，
     * 所以一旦忘了就永远不会被别的地方提醒到。通知里那条「挂了一个多月」就靠这条流。
     */
    internal val arApPending: StateFlow<List<com.qingjizhang.app.data.ArAp>> =
        key.flatMapLatest { (db, id) -> db.arApDao().observeByLedger(id) }
            .stateInLazy(emptyList())

    /**
     * v2.49.0：数据体检结果（启动后跑一次）。
     *
     * 只做几条 `COUNT(*)`（悬空引用），不扫全表，跑在 Default 线程上。
     * 正常时值恒为 true —— 通知面板里**不出现**这一条，免得平时就挂着一个「可能是坏了」。
     */
    internal val integrityHealthy: StateFlow<Boolean> =
        dbReady.map { runCatching { com.qingjizhang.app.data.DataIntegrity.check(it).healthy }
            .getOrDefault(true) }
            .stateInLazy(true)

    /** v2.49.0：新用户还没设任何预算（月度预算与自定义预算都为空） */
    internal val setupNeeded: StateFlow<Boolean> =
        combine(budgets, currentLedger) { list, l ->
            list.isEmpty() && (l?.monthlyBudgetCents ?: 0L) == 0L
        }.stateInLazy(false)

    /** 通知面板的条目（全部派生，不落库） */
    internal val notices: StateFlow<List<AppNotice>> =
        combine(
            _catchUpNotice,
            unassignedExpenseTxns,
            anomalies,
            insightReport
        ) { catchUp, unassigned, anomalyList, report ->
            NoticeInputs(
                catchUp = catchUp?.count ?: 0,
                unassigned = unassigned.size,
                anomalies = anomalyList,
                insights = report.items
            )
        }.combine(
            combine(
                monthCloseNotice,
                arApPending,
                integrityHealthy,
                setupNeeded
            ) { monthClose, arAp, healthy, setup ->
                NoticeExtras(monthClose, arAp, healthy, setup)
            }
        ) { inputs, extras ->
            buildNotices(
                catchUpCount = inputs.catchUp,
                unassignedCount = inputs.unassigned,
                anomalies = inputs.anomalies,
                insights = inputs.insights,
                acked = _ackedNotices.value,
                monthClose = extras.monthClose,
                arAp = extras.arAp,
                integrityHealthy = extras.integrityHealthy,
                setupNeeded = extras.setupNeeded
            )
        }.stateInLazy(emptyList())

    /** 角标数：未读的待办 + 提醒；「发现」类不计（否则常年红点就没人看了） */
    internal val noticeBadge: StateFlow<Int> =
        notices.combine(_ackedNotices) { list, acked -> badgeCount(list, acked) }
            .stateInLazy(0)

    /** 「全部已读」：把当前所有 key 记下来，角标清零；条目还在，待办照样要处理 */
    fun ackAllNotices() {
        val keys = notices.value.map { it.key }.toSet()
        val next = _ackedNotices.value + keys
        prefs.edit().putStringSet("notice_acked", next).apply()
        _ackedNotices.value = next
        viewModelScope.launch { _snack.emit("通知已全部标记为已读") }
    }

    // ---------------- 外观：主题色 + 深浅模式（N11） ----------------

    internal fun indexOfInt(value: Int, size: Int): Int = if (value in 0 until size) value else 0

    internal val _themeMode = MutableStateFlow(
        ThemeMode.values()[indexOfInt(prefs.getInt("theme_mode", 0), ThemeMode.values().size)]
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode

    internal val _themeColor = MutableStateFlow(
        ThemeColor.values()[indexOfInt(prefs.getInt("theme_color", 0), ThemeColor.values().size)]
    )
    val themeColor: StateFlow<ThemeColor> = _themeColor

    // ---------------- 顶栏标题字体（v2.58.0） ----------------
    // 默认 INK（墨阶）：三套里最稳的一套，不设置也能看到版本差异。
    // 越界走 TitleStyle.of() 兜底，防止从新版本退回旧版本时索引超界闪退。
    internal val _titleStyle = MutableStateFlow(
        TitleStyle.of(prefs.getInt("title_style", TitleStyle.INK.ordinal))
    )
    val titleStyle: StateFlow<TitleStyle> = _titleStyle

    // ---------------- 小标题样式（v2.61.0） ----------------
    // 默认 LINE（竖线）：四套里和原来的「15sp 加粗」最接近，切过去只是多一道竖线，
    // 不会让老用户觉得「App 变样了」。
    internal val _subtitleStyle = MutableStateFlow(
        SubtitleStyle.of(prefs.getInt("subtitle_style", SubtitleStyle.LINE.ordinal))
    )
    val subtitleStyle: StateFlow<SubtitleStyle> = _subtitleStyle


    // ---------------- 备注记忆开关（N22，默认开启） ----------------

    internal val _noteMemoryEnabled = MutableStateFlow(prefs.getBoolean("note_memory", true))
    val noteMemoryEnabled: StateFlow<Boolean> = _noteMemoryEnabled


    // ---------------- 振动反馈开关（N37，默认开启） ----------------

    internal val _vibrateFeedback = MutableStateFlow(prefs.getBoolean("vibrate_feedback", true))
    val vibrateFeedback: StateFlow<Boolean> = _vibrateFeedback


    // ---------------- 按键音开关（N39，默认开启） ----------------

    internal val _keySound = MutableStateFlow(prefs.getBoolean("key_sound", true))
    val keySound: StateFlow<Boolean> = _keySound


    // ---------------- 回收站 ----------------

    /** 回收站里的账单（当前账本） */
    val trashTxns: StateFlow<List<Txn>> =
        key.flatMapLatest { (db, id) -> db.txnDao().observeTrash(id) }
            .stateInLazy(emptyList())

    /** 回收站里的账户 */
    val trashAccounts: StateFlow<List<Account>> =
        dbReady.flatMapLatest { it.accountDao().observeTrash() }
            .stateInLazy(emptyList())

    /** N59：回收站里的账本（软删除的，数据都还在，可还原） */
    val trashLedgers: StateFlow<List<Ledger>> =
        dbReady.flatMapLatest { it.ledgerDao().observeTrash() }
            .stateInLazy(emptyList())


    /**
     * 首页搜索（N60：SQL 下推）。
     * 关键词变化时按维度收窄：备注 / 对方 LIKE、分类 / 账户按 id、类型按枚举名、
     * 金额同时按「分的整数串」与「元的实数串」匹配（覆盖旧版 Money.text contains 的语义）；
     * 命中的「命中原因」再由 [buildHits] 在结果集上算一遍（纯内存，集合已被 SQL 收窄）。
     */
    val searchResults: StateFlow<List<Txn>> =
        combine(_searchQuery, categories, accounts, _currentLedgerId) { q, cats, accs, id ->
            SearchInput(q.trim(), cats, accs, id)
        }.flatMapLatest { input ->
            if (input.query.isEmpty()) {
                flowOf(emptyList())
            } else {
                val q = input.query
                val matchedCats = input.cats.filter { it.name.contains(q, ignoreCase = true) }
                val matchedIds = matchedCats.map { it.id }.toSet()
                val catIds = buildList {
                    addAll(matchedCats.map { it.id })
                    // 父分类名命中时，它下面的二级分类账单也要算命中（与旧版语义一致）
                    addAll(input.cats.filter { it.parentId in matchedIds }.map { it.id })
                }
                val accIds = input.accs.filter { it.name.contains(q, ignoreCase = true) }.map { it.id }
                val types = searchTypes(q)
                val escaped = escapeLike(q)
                dbReady.flatMapLatest { db ->
                    db.txnDao().observeSearch(
                        ledgerId = input.ledgerId,
                        q = escaped,
                        categoryIds = catIds.ifEmpty { listOf(NO_ID) },
                        accountIds = accIds.ifEmpty { listOf(NO_ID) },
                        types = types.ifEmpty { listOf(NO_TYPE) },
                        limit = SEARCH_LIMIT
                    )
                }
            }
        }.stateInLazy(emptyList())


    internal data class SearchInput(
        val query: String,
        val cats: List<Category>,
        val accs: List<Account>,
        val ledgerId: Long
    )

    /**
     * v2.10.0：关键词 + 组合筛选取交集后的搜索列表。
     *
     * 关键词为空时以当前账本全部账单为底，此时若也没开筛选就返回空——
     * 保持「先输入才出结果」的旧体验，不会因为打开搜索页就全量列表。
     * 筛选本身在后台线程做（万笔账本也不卡输入）。
     */
    val searchFiltered: StateFlow<List<Txn>> =
        combine(
            combine(_searchQuery, searchResults, txns) { q, res, all -> Triple(q.trim(), res, all) },
            // v2.40.0 · §8.1：标签筛选要 id 映射；6 个源超过 combine 的重载，先各自合成一组
            combine(_searchFilter, categories, txnTagIds) { f, cats, links -> Triple(f, cats, links) }
        ) { base, rest ->
            val (q, res, all) = base
            val (f, cats, links) = rest
            val src = if (q.isEmpty()) all else res
            filterBySearch(src, f, cats, tagLinks = links).take(SEARCH_LIMIT)
        }.flowOn(Dispatchers.Default).stateInLazy(emptyList())


    /** 合并分类：把 A 的账单全部归入 B，随后删除 A（统计随 txns 变化自动重算） */
    fun mergeCategory(from: Category, to: Category) {
        viewModelScope.launch {
            runCatching {
                repo().mergeCategory(from, to)
                _snack.emit("已把「${from.name}」并入「${to.name}」")
            }.onFailure { _snack.emit(UserError.text("合并失败", it)) }
        }
    }

    /** 某个分类直接挂着的账单数（合并确认文案用） */
    fun categoryUsage(id: Long): Int = txns.value.count { it.categoryId == id }

    /** 某个一级分类下的二级分类数（合并确认文案用） */
    fun categoryChildCount(id: Long): Int = categories.value.count { it.parentId == id }

    fun setBudget(cents: Long) {
        viewModelScope.launch {
            runCatching {
                repo().setBudget(_currentLedgerId.value, cents)
                _snack.emit("预算已更新")
            }.onFailure { _snack.emit(UserError.text("保存失败", it)) }
        }
    }


    // ---------------- CSV 导入（M2：先预览 + 手动映射，确认后再入库） ----------------

    internal val _csvDraft = MutableStateFlow<CsvManager.Draft?>(null)
    val csvDraft: StateFlow<CsvManager.Draft?> = _csvDraft


}

internal const val NO_ID = -1L
internal const val NO_TYPE = "__no_match__"

/**
 * 搜索结果上限（v2.26.0）。
 *
 * 搜索页是「Column + verticalScroll」，没有窗口化 —— 结果有多少就 compose 多少。
 * 搜「支出」「100」这种词会命中全表，几千行一次性建出来，输入框直接卡住。
 * 封在 400：正常搜索根本用不到这么多，超了就提示再加关键词缩小范围。
 *
 * 注意这个上限**同时**作用在 SQL（`LIMIT`）和内存筛选之后，两条路都封，
 * 否则「不输关键词、只开筛选」会从内存那条路绕过去。
 */
internal const val SEARCH_LIMIT = 400

/** 备注候选最多留多少条。备注面板是横向滚动的胶囊，用不到更多 */
internal const val NOTE_HISTORY_LIMIT = 200

/**
 * 「液态玻璃」总开关的初值（v2.27.0）。
 *
 * 为什么需要这层迁移：v2.27.0 之前**只有一个** `reduce_effects`，它同时管玻璃和动效，
 * 设置页上还叫「减弱视觉效果」。现在拆成两个开关（玻璃归 `ui_glass`、动效归 `reduce_effects`），
 * 老用户当初开过它的意思是「我不想看玻璃」，升级后不该突然变回玻璃。
 *
 * 所以：没写过 `ui_glass` 就按 `reduce_effects` 反推一次，**并立刻落盘** ——
 * 之后这个人的玻璃开关就独立了，再怎么改动效都不会影响玻璃。
 *
 * internal 是为了单测能直接喂一个 prefs 验证这几条规则。
 */
internal fun resolveGlassEnabled(prefs: android.content.SharedPreferences): Boolean {
    if (prefs.contains("ui_glass")) return prefs.getBoolean("ui_glass", true)
    val v = !prefs.getBoolean("reduce_effects", false)
    prefs.edit().putBoolean("ui_glass", v).apply()
    return v
}

/**
 * 底栏玻璃 / 卡片玻璃的初值（v2.28.0）。
 *
 * 这两个是 v2.27.0 总开关下面的**下一层**，之前根本不存在，所以没有迁移可言：
 * 没写过就是 true —— 老用户升级后看到的就是他原本的样子，不会突然掉一块玻璃。
 *
 * 注意这里**不乘**总开关：设置页要显示这两格自己的勾选状态。
 * 「总开关 + 分开关」的合成在 `AppRoot` 下发 CompositionLocal 时做
 * （`LocalGlassBar provides glassEnabled && glassBar`）。
 */
internal fun resolveGlassBar(prefs: android.content.SharedPreferences): Boolean =
    prefs.getBoolean("ui_glass_bar", true)

internal fun resolveGlassCard(prefs: android.content.SharedPreferences): Boolean =
    prefs.getBoolean("ui_glass_card", true)

/** P2-1：拆分后的命令函数在扩展文件里，通过它拿 viewModelScope */
internal val AppViewModel.scope: CoroutineScope
    get() = viewModelScope
