package com.qingjizhang.app.ui

import com.qingjizhang.app.ui.components.AppDialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.*
import com.qingjizhang.app.data.Direction
import com.qingjizhang.app.ui.components.IconBadge
import com.qingjizhang.app.ui.components.LocalKeyHaptic
import com.qingjizhang.app.ui.components.LocalKeySound
import com.qingjizhang.app.ui.components.SwitchRow
import com.qingjizhang.app.ui.components.RowDivider
import com.qingjizhang.app.ui.components.TextBadge
import com.qingjizhang.app.ui.components.TextInputSheet
import com.qingjizhang.app.ui.components.rememberKeyHaptics
import com.qingjizhang.app.ui.components.rememberKeySound
import com.qingjizhang.app.ui.components.cardAccentOf
import com.qingjizhang.app.ui.components.pressable
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.KeySound
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.ensureLoanAccount
import com.qingjizhang.app.vm.rememberAccountFor
import com.qingjizhang.app.vm.saveArAp
import com.qingjizhang.app.vm.saveTxn
import com.qingjizhang.app.vm.saveTxnAndContinue
import com.qingjizhang.app.vm.setNoteMemoryEnabled
import com.qingjizhang.app.vm.suggestionFor
import com.qingjizhang.app.vm.tagIdsOfTxn
import com.qingjizhang.app.vm.toast
import com.qingjizhang.app.vm.updateArAp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import com.qingjizhang.app.ui.components.InlineEmpty
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * v2.10.0：从 AddEntrySheet 拆出的独立弹窗与键盘（纯 UI，不碰页面状态）。
 *
 * 包含：统计口径面板、账户选择、日期 / 时间选择、数字键盘与按键。
 * 拆出来的原因：AddEntrySheet 一个文件曾经 2000 行，改一处要滚半天；
 * 这些组件之间只靠参数通信，独立成文件后页面主体只剩「状态 + 布局」。
 */

/**
 * 统计口径面板：两个独立开关（不做三选一，否则会丢掉「两个都排除」的组合）。
 *
 * @param inSheet 宿主是 ModalBottomSheet 时传 true，强制走系统 Dialog（见 AppDialog 注释）。
 */
@Composable
internal fun CaliberDialog(
    excludeStats: Boolean,
    excludeBudget: Boolean,
    onToggleStats: () -> Unit,
    onToggleBudget: () -> Unit,
    inSheet: Boolean = false,
    onDismiss: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        inSheet = inSheet,
        title = { Text("统计口径", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                SwitchRow(
                    title = "不计入收支",
                    subtitle = "不进收入 / 支出统计，但账户余额照常变化",
                    checked = excludeStats,
                    onCheckedChange = { onToggleStats() }
                )
                RowDivider()
                SwitchRow(
                    title = "不计入预算",
                    subtitle = "照常计入收支，但当月预算进度不含它",
                    checked = excludeBudget,
                    onCheckedChange = { onToggleBudget() }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = Primary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

/**
 * v2.9.1 打磨项 ③：记一笔的即时校验。
 *
 * 原来所有校验都堆在点「保存」时给一句 toast，用户要填完才发现问题。
 * 这里把判断抽成纯函数，面板在输入过程中就能实时给出提示；
 * **提示是非阻断的**——例如余额不足仍然允许保存（允许透支、后补），
 * 只是提前告知，不打断记账流程。
 */
object EntryChecks {

    /**
     * 互转的转入账户与转出账户是否撞同一个。
     * 撞了在这个界面里没有任何意义（账户余额不变），所以选择器里直接置灰不可选。
     */
    fun isSameAccountForTransfer(fromId: Long, toId: Long): Boolean =
        fromId != 0L && toId != 0L && fromId == toId

    /**
     * 支出金额超过账户余额时给一句提示（**不阻止保存**）。
     *
     * @param isCredit   信用卡账户允许为负（本月消费下月还），不做提示
     * @param isExpense  只有支出才检查；收入 / 互转 / 借贷不检查
     * @param balanceCents 账户当前余额（分）
     * @param amountCents  本笔金额（分，按实计口径）
     * @return 需要展示的提示文案；null 表示无需提示
     */
    fun balanceHint(
        isExpense: Boolean,
        isCredit: Boolean,
        balanceCents: Long,
        amountCents: Long
    ): String? {
        if (!isExpense || isCredit) return null
        if (amountCents <= 0L) return null
        if (balanceCents <= 0L) return null
        if (amountCents <= balanceCents) return null
        return "超过该账户余额（当前 ¥" + com.qingjizhang.app.util.Money.text(balanceCents) +
            "），仍可保存——余额会变成负数"
    }

    /**
     * 借贷时资金账户与借贷账户不能相同（同一账户自己借给自己没有意义）。
     */
    fun isSameAccountForLend(fundId: Long, loanId: Long): Boolean =
        fundId != 0L && loanId != 0L && fundId == loanId
}

/**
 * 账户选择器（N12）：按账户类型分组，分组顺序与分组名都跟着当前账本的类型列表走；
 * 没有账户的类型不显示；组内按 sortOrder、其次 id 排序；类型列表之外的账户追加在末尾，保证不丢账户。
 *
 * v2.9.1：新增 [disabledId] —— 互转的「转入账户」选择器把转出账户置灰，从源头避免选错。
 */
@Composable
internal fun AccountPickerDialog(
    show: Boolean,
    accounts: List<Account>,
    /** 当前账本的账户类型列表，口径与账户页一致 */
    typeList: List<AccountTypeEntity>,
    selectedId: Long,
    /** 账户 id -> 当前余额（分） */
    balanceOf: Map<Long, Long>,
    onDismiss: () -> Unit,
    onPick: (Account) -> Unit,
    /** v2.9.1：不可选的账户（置灰 + 显示原因），0 = 全部可选 */
    disabledId: Long = 0L
) {
    if (!show) return
    // v2.15.2：徽标是否用卡面色。这里直接读 prefs —— 选账户面板每次打开都会重新组合，
    // 所以能拿到设置里的最新值，不必把开关一路传进来。
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val cardColorInList = androidx.compose.runtime.remember(show) {
        appContext.getSharedPreferences("bookkeeping_prefs", android.content.Context.MODE_PRIVATE)
            .getBoolean("ui_card_color_in_list", true)
    }
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    val typeNames = typeList.map { it.name }
    val groups = (typeNames + accounts.map { it.type }.filter { it !in typeNames }.distinct())
        .map { name ->
            name to accounts.filter { it.type == name }
                .sortedWith(compareBy({ it.sortOrder }, { it.id }))
        }
        // 空分组隐藏
        .filter { it.second.isNotEmpty() }

    AppDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = Primary) }
        },
        title = { Text("选择账户", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                groups.forEach { (group, items) ->
                    val open = collapsed[group] != true
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(ContShapes.of(Radius.sm))
                            .clickable { collapsed[group] = open }
                            .padding(top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(group, fontSize = TypeScale.sub, fontWeight = FontWeight.Bold, color = Sub)
                        Spacer(Modifier.width(4.dp))
                        Text("(${items.size})", fontSize = TypeScale.caption, color = Muted2)
                        Spacer(Modifier.weight(1f))
                        Icon(
                            if (open) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Chevron,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (open) {
                        items.forEach { a ->
                            val on = a.id == selectedId
                            // v2.9.1：不可选的账户置灰并说明原因（如互转时不能选同一个账户）
                            val disabled = disabledId != 0L && a.id == disabledId
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(ContShapes.of(Radius.md))
                                    .background(if (on) PrimaryBg else Color.Transparent)
                                    .selectable(selected = on, enabled = !disabled, role = Role.RadioButton) {
                                        if (!disabled) onPick(a)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val badge = accountBadge(a.type)
                                // v2.15.2：跟账户列表一致，可选的卡面色映射
                                val tint = if (cardColorInList) cardAccentOf(a) else accountColor(a.type)
                                if (badge != null) TextBadge(badge, tint, size = 34.dp)
                                else IconBadge(accountIcon(a.type), tint, size = 34.dp)
                                Spacer(Modifier.width(11.dp))
                                Text(
                                    a.name,
                                    modifier = Modifier.weight(1f),
                                    fontSize = TypeScale.body,
                                    color = when {
                                        disabled -> Muted
                                        on -> Primary
                                        else -> Ink
                                    },
                                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(6.dp))
                                if (disabled) {
                                    Text("转出账户，不能选", fontSize = TypeScale.caption, color = Muted)
                                } else {
                                    // 显示真实当前余额（与账户页一致），不再是初始余额
                                    Text(
                                        Money.withSymbol(balanceOf[a.id] ?: 0L),
                                        fontSize = TypeScale.caption,
                                        color = Sub
                                    )
                                }
                            }
                        }
                    }
                }
                if (groups.isEmpty()) {
                    InlineEmpty(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = "还没有账户",
                        hint = "先到「账户」页加一个，记账时要选它"
                    )
                }
            }
        }
    )
}

/**
 * 日期选择（只改日期，时间保持不变）：配色跟随主题品牌色，支持跨月跨年补记历史。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateOnlyPickerDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val zone = java.time.ZoneId.systemDefault()
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = DateFmt.toMillis(initial)
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(containerColor = CardWhite),
        confirmButton = {
            TextButton(onClick = {
                val picked = dateState.selectedDateMillis
                    ?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                    ?: initial
                onConfirm(picked)
            }) {
                Text("确定", color = Primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Sub) }
        }
    ) {
        DatePicker(
            state = dateState,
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

/** 时间选择（只改时分，日期保持不变） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeOnlyPickerDialog(
    initial: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
    /**
     * v2.36.0：宿主是记一笔面板（ModalBottomSheet = 独立 Window）时必须传 true。
     *
     * 日期用的是 Material3 `DatePickerDialog`（系统窗口）所以一直能点；
     * 时间这个走的是 [AppDialog]，默认会走玻璃浮层 → 画在主 Window 上被面板盖住，
     * 表现就是「日期能选、时间点了没反应」。
     */
    inSheet: Boolean = false
) {
    val timeState = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = true
    )
    AppDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        inSheet = inSheet,
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(timeState.hour, timeState.minute)) }) {
                Text("确定", color = Primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Sub) }
        },
        title = { Text("选择时间", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(
                    state = timeState,
                    colors = TimePickerDefaults.colors(
                        timeSelectorSelectedContainerColor = Primary,
                        timeSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimary,
                        timeSelectorUnselectedContainerColor = PrimaryBg
                    )
                )
            }
        }
    )
}



/**
 * v2.33.0：记账键盘。
 *
 * **运算符常驻** —— 不用再切「计算器」整块换布局：任何时刻按 `+ − × ÷` 都会把当前金额
 * 接进算式，之后按的数字进算式，按 `=` 或直接保存时才求值。求值带优先级（`2+3×4 = 14`，
 * 不是左到右的 20）。
 *
 * 布局 4 列 × 4 行，运算符收在最左**窄列**：
 * ```
 * +  1  2  3 │ C
 * −  4  5  6 │ ⌫
 * ×  7  8  9 │ 再记
 * ÷  .  0  = │ 保存
 * ```
 * v2.34.0：上一版把 ÷ 单拎到右列、C 留在左上，拇指够不到还把每列挤到 62dp
 * （数字和「保存」都显小）。现在四个运算符一竖列、只给 0.62 份宽度，
 * 数字三列各给 1 份、工具列 1 份 —— 数字键与「保存」都比上一版宽 15%。
 * 运算符不是每笔都用，窄一档不影响按，却把宽度让给了天天按的键。
 *
 * 键名与状态转移见 [keypadPress]（纯函数，有单测）。
 *
 * [onBeforeKey] 在每次按键前复位文字输入状态（清焦点 + 收系统输入法），让记账键盘始终可用。
 */
@Composable
internal fun Keypad(
    onKey: (String) -> Unit,
    onSave: () -> Unit,
    onSaveAndNext: () -> Unit,
    onBeforeKey: () -> Unit,
    /** v2.50.0：保存键文案。编辑模板时传「存模板」，让用户清楚这一下存的是模板不是账 */
    saveLabel: String = "保存",
    /**
     * 「再记」键文案；传 null 就**不画这个键**（v2.50.0，编辑模板时用）。
     *
     * 不画而不是画成灰的：灰键在这个位置像一个「暂时坏掉的功能」，
     * 少了它右边那一列只剩 C / ⌫ / 保存三格，保存键正好变高，手指更好按。
     */
    nextLabel: String? = "再记"
) {
    // 数字区 3 列 × 4 行（运算符拆到左边窄列去了，这里就是纯数字 + 小数点 + 等号）
    val digits = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf(".", "0", "=")
    )
    Surface(color = FieldBg) {
        Row(Modifier.fillMaxWidth().padding(6.dp).height(200.dp)) {
            // 左：运算符竖列。只占 0.62 份 —— 四则运算不是每笔都用，
            // 之前四颗运算符和数字一样宽，直接把数字和「保存」挤成了小键
            Column(Modifier.weight(0.62f).fillMaxHeight()) {
                KEYPAD_OPS.forEach { k ->
                    KeyButton(
                        label = opLabel(k),
                        opKey = true,
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(2.dp),
                        onClick = { onBeforeKey(); onKey(k) }
                    )
                }
            }
            Column(Modifier.weight(3f).fillMaxHeight()) {
                digits.forEach { row ->
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        row.forEach { k ->
                            KeyButton(
                                label = k,
                                opKey = k == "=",
                                modifier = Modifier.weight(1f).fillMaxHeight().padding(2.dp),
                                onClick = { onBeforeKey(); onKey(k) }
                            )
                        }
                    }
                }
            }
            // 右：工具列。C 收到这里（清空是低频，不配占着一个好位置），
            // 下面三格是 ⌫ / 再记 / 保存 ——「保存」实心且比上一版宽 15%
            Column(Modifier.weight(1f).fillMaxHeight()) {
                KeyButton(
                    label = "C",
                    opKey = true,
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(2.dp),
                    onClick = { onBeforeKey(); onKey("clear") }
                )
                KeyButton(
                    label = null,
                    icon = Icons.Rounded.Backspace,
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(2.dp),
                    onClick = { onBeforeKey(); onKey("del") },
                    // 长按退格 = 清空（右上角 C 也能清，但长按是肌肉记忆）
                    onLongClick = { onBeforeKey(); onKey("clear") }
                )
                if (nextLabel != null) {
                    KeyButton(
                        label = nextLabel,
                        opKey = true,
                        soundScene = KeySound.Scene.SAVE,
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(2.dp),
                        onClick = { onBeforeKey(); onSaveAndNext() }
                    )
                }
                KeyButton(
                    label = saveLabel,
                    primary = true,
                    soundScene = KeySound.Scene.SAVE,
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(2.dp),
                    onClick = { onBeforeKey(); onSave() }
                )
            }
        }
    }
}

/** 运算符的显示字形（内部键名保持 + - * / 不变，求值逻辑一行不用改） */
private fun opLabel(key: String): String = when (key) {
    "*" -> "×"
    "-" -> "−"
    "/" -> "÷"
    else -> key
}

@Composable
internal fun KeyButton(
    label: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    small: Boolean = false,
    primary: Boolean = false,
    opKey: Boolean = false,
    /** N39：这个按键用哪段按键音，默认是「输入金额」 */
    soundScene: KeySound.Scene = KeySound.Scene.AMOUNT,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    /** v2.29.0：长按回调（退回清空用）。null 时不注册长按，行为与以前完全一致 */
    onLongClick: (() -> Unit)? = null
) {
    // v2.75.0：新拟态下 CardWhite 与底色同色，键会整体消失 —— 换成略亮的凸起片。
    val neu = IsNeumorph
    val bg = when {
        primary -> Primary
        opKey -> PrimaryBg
        neu && IsDarkTheme -> Color(0xFF2B3340)
        neu -> Color(0xFFF6F9FC)
        else -> CardWhite
    }
    // N37：每个按键都轻振一下（开关关闭时是空实现）
    val haptic = LocalKeyHaptic.current
    // N39：每个按键都轻响一下
    val sound = LocalKeySound.current
    // v2.30.0：按压反馈走统一的 Modifier.pressable —— 按下缩到 97%、底色压暗 7%，
    // 抬手弹回。键盘是每天按上百次的地方，之前只有水波纹（那是「点中了」而不是「按下去了」）。
    // 缩放后水波纹跟着一起缩会显得抖，所以这里关掉波纹，纯靠缩放+压暗表达。
    Box(
        modifier = (if (neu) modifier.neuRaised(Radius.md, 0.75f) else modifier).pressable(
            onClick = {
                haptic()
                sound(soundScene)
                onClick()
            },
            shape = ContShapes.of(Radius.md),
            background = bg,
            scale = true,
            ripple = false,
            onLongClick = onLongClick?.let {
                {
                    haptic()
                    sound(soundScene)
                    it()
                }
            }
        ),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (primary) MaterialTheme.colorScheme.onPrimary else if (opKey) Primary else Sub2,
                    modifier = Modifier.size(18.dp)
                )
                if (label != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        label,
                        fontSize = TypeScale.caption,
                        color = if (primary) MaterialTheme.colorScheme.onPrimary else Sub2,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else {
            Text(
                label ?: "",
                // v2.80.0：字号只允许四档 —— 小键走正文、数字键与确认键走小标题
                fontSize = if (small) TypeScale.body else TypeScale.title,
                fontWeight = if (primary) FontWeight.Bold else FontWeight.SemiBold,
                color = if (primary) MaterialTheme.colorScheme.onPrimary else if (opKey) Primary else Ink,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
        }
    }
}
