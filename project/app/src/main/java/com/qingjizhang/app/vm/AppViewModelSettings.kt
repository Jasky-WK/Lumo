package com.qingjizhang.app.vm

import android.net.Uri
import com.qingjizhang.app.data.*
import com.qingjizhang.app.ui.autoIconKeyFor
import com.qingjizhang.app.ui.theme.ThemeColor
import com.qingjizhang.app.ui.theme.SubtitleStyle
import com.qingjizhang.app.ui.theme.TitleStyle
import com.qingjizhang.app.ui.theme.ThemeMode
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.util.ReceiptStore
import com.qingjizhang.app.util.UserError
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.widget.WidgetRefresh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 设置 / 外观 / 周期与视角命令（P2-1 拆出）
 */

/** v2.73.0：记一笔「上次值记忆」里账户的 prefs key（分类按账本 + 类型另外拼） */
private const val KEY_LAST_ACCOUNT = "last_entry_acct"

fun AppViewModel.setReminderEnabled(enabled: Boolean) {
        RecurringReminder.setEnabled(app, enabled)
        _reminderEnabled.value = enabled
        scope.launch {
            if (enabled) {
                runCatching {
                    RecurringReminder.schedule(app, rules.value)
                    _snack.emit("已开启周期提醒（本地通知，不联网）")
                }
            } else {
                _snack.emit("已关闭周期提醒")
            }
        }
    }

fun AppViewModel.setBudgetRemindEnabled(enabled: Boolean) {
        BudgetReminder.setEnabled(app, enabled)
        _budgetRemindEnabled.value = enabled
        scope.launch {
            if (enabled) {
                runCatching { BudgetReminder.scheduleNext(app) }
                _snack.emit("已开启预算超支提醒（本地通知，不联网）")
            } else {
                _snack.emit("已关闭预算超支提醒")
            }
        }
    }

fun AppViewModel.setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putInt("theme_mode", mode.ordinal).apply()
    }

fun AppViewModel.setThemeColor(color: ThemeColor) {
        _themeColor.value = color
        prefs.edit().putInt("theme_color", color.ordinal).apply()
    }

/** 顶栏标题字体（v2.58.0）。纯外观偏好，不碰数据、不动数据库 */
fun AppViewModel.setTitleStyle(style: TitleStyle) {
        _titleStyle.value = style
        prefs.edit().putInt("title_style", style.ordinal).apply()
    }

/** 小标题写法（v2.61.0）。纯外观偏好，不碰数据 */
fun AppViewModel.setSubtitleStyle(style: SubtitleStyle) {
        _subtitleStyle.value = style
        prefs.edit().putInt("subtitle_style", style.ordinal).apply()
    }

    // ---------------- 账户记忆（最近这个分类用过的账户） ----------------

    /** 上次记这个分类时用的账户；没有记忆就返回 0 */
fun AppViewModel.rememberAccountFor(categoryId: Long): Long =
        if (categoryId == 0L) 0L else prefs.getLong("acct_$categoryId", 0L)

    /** 记账成功后记住「这个分类 + 这个账户」的搭配，下次默认带出 */
    internal fun AppViewModel.rememberAccount(categoryId: Long, accountId: Long) {
        if (categoryId == 0L || accountId == 0L) return
        prefs.edit().putLong("acct_$categoryId", accountId).apply()
    }

    /**
     * v2.73.0 · **记一笔的上次值记忆**。
     *
     * 与上面的「分类 → 账户」搭配是两层：那个管「选了餐饮默认用微信」，
     * 这个管「一打开面板，分类和账户就已经是上次记的那一套」。
     * 典型场景是每天记同类开销（早饭、通勤、买菜），点开就只差一个金额。
     *
     * 分类按「账本 + 收支类型」分开存 —— 工作的收入分类不该跑到个人账本里，
     * 上次记的「工资」也不该在切到支出时被填进来。
     */
    internal fun AppViewModel.lastEntryAccountId(): Long =
        prefs.getLong(KEY_LAST_ACCOUNT, 0L)

    internal fun AppViewModel.lastEntryCategoryId(ledgerId: Long, type: TxnType): Long =
        if (ledgerId <= 0L) 0L
        else prefs.getLong("last_entry_cat_${ledgerId}_${type.name}", 0L)

    /** 记完一笔（新增）后刷新上次值；编辑旧账不动它 —— 那不是「最近一次记账」 */
    internal fun AppViewModel.rememberEntryDefaults(txn: Txn) {
        if (txn.type != TxnType.EXPENSE && txn.type != TxnType.INCOME) return
        if (txn.ledgerId <= 0L) return
        val e = prefs.edit()
        if (txn.accountId != 0L) e.putLong(KEY_LAST_ACCOUNT, txn.accountId)
        if (txn.categoryId != 0L) {
            e.putLong("last_entry_cat_${txn.ledgerId}_${txn.type.name}", txn.categoryId)
        }
        e.apply()
    }

fun AppViewModel.setNoteMemoryEnabled(on: Boolean) {
        _noteMemoryEnabled.value = on
        prefs.edit().putBoolean("note_memory", on).apply()
    }

fun AppViewModel.setVibrateFeedback(on: Boolean) {
        _vibrateFeedback.value = on
        prefs.edit().putBoolean("vibrate_feedback", on).apply()
    }

fun AppViewModel.setKeySound(on: Boolean) {
        _keySound.value = on
        prefs.edit().putBoolean("key_sound", on).apply()
    }

fun AppViewModel.toast(msg: String) {
        scope.launch { _snack.emit(msg) }
    }

/**
 * 打开「账单明细」页：写入规格 + 发一次导航请求。
 *
 * 路由字符串与 `ui.AppRoot.Routes.TXN_LIST` 保持同值（VM 不直接依赖 UI 包）。
 * 调用方不用再自己 navigate——重复的导航会由 `launchSingleTop` 合并。
 */
fun AppViewModel.openTxnList(spec: TxnListSpec) {
        _txnListSpec.value = spec
        _navRequests.tryEmit("txn_list")
    }

fun AppViewModel.dismissImportReport() {
        _importReport.value = null
    }

fun AppViewModel.setPeriodKind(kind: Int) {
        _periodKind.value = kind
    }

    /** 自定义区间（含首尾两天）；自动切到自定义模式 */
fun AppViewModel.setCustomRange(start: LocalDate, end: LocalDate) {
        val s = if (start.isAfter(end)) end else start
        val e = if (start.isAfter(end)) start else end
        _rangeStart.value = s
        _rangeEnd.value = e
        _periodKind.value = 3
    }

fun AppViewModel.shiftPeriod(delta: Int) {
        // v2.31.0：翻页交给 StatsPeriod（自定义区间整段平移、按月按年不会越界漂移）
        val p = statsPeriod.value.shift(delta)
        _anchor.value = p.anchor
        _rangeStart.value = p.rangeStart
        _rangeEnd.value = p.rangeEnd
    }

fun AppViewModel.resetPeriod() {
        _anchor.value = LocalDate.now()
        _rangeStart.value = LocalDate.now().withDayOfMonth(1)
        _rangeEnd.value = LocalDate.now()
        if (_periodKind.value == 3) _periodKind.value = 1
    }

fun AppViewModel.setCatMode(mode: Int) {
        _catMode.value = mode
    }

    /** 总览图表口径切换（F15）：0 = 支出，1 = 收入 */
fun AppViewModel.setFlowMode(mode: Int) {
        _flowMode.value = mode
    }

    /** v2.32.0：总览视图段（0 概览 / 1 日历 / 2 排行 / 3 趋势） */
fun AppViewModel.setOverviewView(view: Int) {
        _overviewView.value = view.coerceIn(0, 3)
    }

    /**
     * v2.32.0：**只挪锚点月份**，不改区间种类。
     *
     * 日历视图显示的是「锚点所在那个月」的月历，但按日模式的 ‹ › 一次只挪 7 天，
     * 在日历上几乎看不出变化。所以日历视图的箭头走这个方法：一次挪一个月，
     * 7 天窗口跟着挪到目标月的同一日期段 —— 区间条、概览、排行看到的是同一段，不会各说一套。
     */
fun AppViewModel.shiftAnchorMonths(delta: Int) {
        _anchor.value = _anchor.value.plusMonths(delta.toLong())
    }


    /** 新建 / 保存自定义预算（删除只是删定义，历史账单与统计不受影响） */
fun AppViewModel.saveBudget(budget: Budget, isNew: Boolean) {
        scope.launch {
            runCatching {
                if (isNew) repo().addBudget(budget) else repo().updateBudget(budget)
                _snack.emit(if (isNew) "已新建预算：${budget.name}" else "已保存预算：${budget.name}")
            }.onFailure { _snack.emit(UserError.text("保存失败", it)) }
        }
    }

    /** 暂停 / 启用：定义与历史统计都保留 */
fun AppViewModel.toggleBudgetEnabled(budget: Budget) {
        scope.launch {
            runCatching {
                repo().setBudgetEnabled(budget.id, !budget.enabled)
                _snack.emit(if (budget.enabled) "已暂停「${budget.name}」" else "已启用「${budget.name}」")
            }.onFailure { _snack.emit(UserError.text("操作失败", it)) }
        }
    }

fun AppViewModel.deleteBudget(budget: Budget) {
        scope.launch {
            runCatching {
                repo().deleteBudget(budget)
                _snack.emit("已删除预算「${budget.name}」，历史账单与统计不受影响")
            }.onFailure { _snack.emit(UserError.text("删除失败", it)) }
        }
    }

/**
 * P1 IA 重组：一次性提示「导入导出 / 回收站已收纳到「数据」组」。
 * 老用户习惯从抽屉点导出，改版后需要一句引导，看完就不再出现。
 */
internal fun AppViewModel.iaMoveHintPending(): Boolean =
    !prefs.getBoolean("ia_move_hint_shown", false)

internal fun AppViewModel.markIaMoveHintShown() {
    prefs.edit().putBoolean("ia_move_hint_shown", true).apply()
}

// ---------------- 账户页的分组折叠（v2.61.0，v2.66.0 改单一真相） ----------------
//
// 历史：v2.61 把折叠状态从 `remember { mutableStateMapOf() }` 挪进 prefs，
// 但 UI 那边是「组合期现读 prefs + before/after 各算一次」，点击闭包里拿的 isOpen
// 可能是上一次组合的值 —— 用户看到的就是「怎么点，下次进来还是老样子」。
//
// v2.66 起唯一入口是 [_accountGroupsOpen]：读它、改它，落盘只是副产物。
// 存**分组名字**而不是索引：类型列表跟着账本走，索引会错位；改名后这条记录自然失效，
// 落回默认展开，也不会串到别的分组上。

private const val KEY_GROUPS_OPEN = "acct_groups_open"
private const val KEY_GROUPS_OPEN_LEGACY = "acct_groups_collapsed"

/** 冷启动把展开状态从 prefs 灌回内存。没存过 = 全部展开（新用户进来先得看见账户） */
internal fun AppViewModel.readAccountGroupsOpen(): Map<String, Boolean> {
    val raw = prefs.getString(KEY_GROUPS_OPEN, null)
    if (raw != null) {
        runCatching {
            val o = org.json.JSONObject(raw)
            return o.keys().asSequence().associateWith { o.optBoolean(it, true) }
        }
    }
    // 老版本存的是「收起的分组名集合」→ 反向表
    val legacy = prefs.getStringSet(KEY_GROUPS_OPEN_LEGACY, emptySet()).orEmpty()
    return legacy.associateWith { false }
}

/** 这个分组现在是否展开。没记录过 = 展开 */
fun AppViewModel.accountGroupOpen(name: String): Boolean = _accountGroupsOpen.value[name] ?: true

fun AppViewModel.setAccountGroupOpen(name: String, open: Boolean) {
    _accountGroupsOpen.value = _accountGroupsOpen.value.toMutableMap().apply { put(name, open) }
    val json = org.json.JSONObject()
    _accountGroupsOpen.value.forEach { (k, v) -> json.put(k, v) }
    // commit 而不是 apply：这是「用户手点的一下」，切页 / 杀进程都不能丢
    prefs.edit().putString(KEY_GROUPS_OPEN, json.toString()).commit()
}

fun AppViewModel.setLendCardOpen(open: Boolean) {
    _lendCardOpen.value = open
    prefs.edit().putBoolean("lend_card_expanded", open).commit()
}

/** 兼容旧调用点（v2.61 的名字），新代码请用 [accountGroupOpen] */
fun AppViewModel.accountGroupCollapsed(name: String): Boolean = !accountGroupOpen(name)

fun AppViewModel.setAccountGroupCollapsed(name: String, collapsed: Boolean) {
    setAccountGroupOpen(name, !collapsed)
}

/** 往来款卡是否展开。默认展开：新用户得先知道这里有东西 */
fun AppViewModel.lendCardExpanded(): Boolean = _lendCardOpen.value
