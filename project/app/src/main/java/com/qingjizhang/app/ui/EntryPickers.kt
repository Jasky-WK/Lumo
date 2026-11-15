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

/**
 * v2.10.0：从 AddEntrySheet 拆出的独立弹窗与键盘（纯 UI，不碰页面状态）。
 *
 * 包含：统计口径面板、账户选择、日期 / 时间选择、数字键盘与按键。
 * 拆出来的原因：AddEntrySheet 一个文件曾经 2000 行，改一处要滚半天；
 * 这些组件之间只靠参数通信，独立成文件后页面主体只剩「状态 + 布局」。
 */

/**
 * 统计口径面板：两个独立开关（不做三选一，否则会丢掉「两个都排除」的组合）。
 */
@Composable
internal fun CaliberDialog(
    excludeStats: Boolean,
    excludeBudget: Boolean,
    onToggleStats: () -> Unit,
    onToggleBudget: () -> Unit,
    onDismiss: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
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
                            .clip(RoundedCornerShape(Radius.sm))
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
                                    .clip(RoundedCornerShape(Radius.md))
                                    .background(if (on) PrimaryBg else Color.Transparent)
                                    .clickable(enabled = !disabled) { if (!disabled) onPick(a) }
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
                                Spacer(Modifier.weight(1f))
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
                    Text("还没有账户，请先到「账户」页添加", fontSize = TypeScale.body, color = Sub)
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
    onConfirm: (LocalTime) -> Unit
) {
    val timeState = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = true
    )
    AppDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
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



/** 计算器求值：先乘除后加减，支持小数与 ± */


/**
 * 记账键盘：左侧数字键区 + 右侧一竖列 ⌫ / 再记 / 保存。
 * 「保存」常驻（品牌色实心、更高），进计算器模式也一直在，保证任何情况下都能保存。
 * [onBeforeKey] 在每次按键前复位文字输入状态（清焦点 + 收系统输入法），让记账键盘始终可用。
 */
@Composable
internal fun Keypad(
    calcMode: Boolean,
    calcExpr: String,
    onDigit: (String) -> Unit,
    onCalcDigit: (String) -> Unit,
    onCalcOp: (String) -> Unit,
    onCalcDel: () -> Unit,
    onCalcEqual: () -> Unit,
    onToggleCalc: () -> Unit,
    onSave: () -> Unit,
    onSaveAndNext: () -> Unit,
    onBeforeKey: () -> Unit,
    /** v2.29.0：长按退格 = 清空（金额或算式）。输 8 位数字要点 8 次退格，太难受了 */
    onClearAll: () -> Unit = {}
) {
    Surface(color = FieldBg) {
        Column {
            if (calcMode) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        calcExpr.ifBlank { "输入算式，例如 12.5+3×2" }.replace("*", "×").replace("/", "÷"),
                        fontSize = TypeScale.sub,
                        color = if (calcExpr.isBlank()) Muted else Sub2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "= " + Money.text(Math.round(evalExpression(calcExpr) * 100)),
                        fontSize = TypeScale.title,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                    Spacer(Modifier.width(8.dp))
                    // 切回数字键盘（右列固定给 ⌫ / 再记 / 保存，所以放在这里）
                    Text(
                        "键盘",
                        fontSize = TypeScale.sub,
                        fontWeight = FontWeight.SemiBold,
                        color = Primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(Radius.md))
                            .background(CardWhite)
                            .clickable {
                                onBeforeKey()
                                onToggleCalc()
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(8.dp).height(200.dp)) {
                if (calcMode) {
                    // 计算器键盘：4 列（数字 + 运算符 + =）
                    Column(Modifier.weight(3f).fillMaxHeight()) {
                        listOf(
                            listOf("7", "8", "9", "/"),
                            listOf("4", "5", "6", "*"),
                            listOf("1", "2", "3", "-"),
                            listOf("0", ".", "=", "+")
                        ).forEach { row ->
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                row.forEach { k ->
                                    when {
                                        k == "=" -> KeyButton(
                                            label = "=",
                                            opKey = true,
                                            modifier = Modifier.weight(1f).fillMaxHeight().padding(3.dp),
                                            onClick = { onBeforeKey(); onCalcEqual() }
                                        )
                                        k in listOf("/", "*", "-", "+") -> KeyButton(
                                            label = when (k) {
                                                "/" -> "÷"; "*" -> "×"; "-" -> "−"; else -> "+"
                                            },
                                            modifier = Modifier.weight(1f).fillMaxHeight().padding(3.dp),
                                            onClick = { onBeforeKey(); onCalcOp(k) },
                                            opKey = true
                                        )
                                        else -> KeyButton(
                                            label = k,
                                            modifier = Modifier.weight(1f).fillMaxHeight().padding(3.dp),
                                            onClick = { onBeforeKey(); onCalcDigit(k) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // 数字键盘：3 列 1-9、0、. 与功能键（计算器）
                    Column(Modifier.weight(3f).fillMaxHeight()) {
                        listOf(
                            listOf("1", "2", "3"),
                            listOf("4", "5", "6"),
                            listOf("7", "8", "9")
                        ).forEach { row ->
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                row.forEach { k ->
                                    KeyButton(
                                        label = k,
                                        modifier = Modifier.weight(1f).fillMaxHeight().padding(3.dp),
                                        onClick = { onBeforeKey(); onDigit(k) }
                                    )
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().weight(1f)) {
                            listOf(".", "0").forEach { k ->
                                KeyButton(
                                    label = k,
                                    modifier = Modifier.weight(1f).fillMaxHeight().padding(3.dp),
                                    onClick = { onBeforeKey(); onDigit(k) }
                                )
                            }
                            KeyButton(
                                label = "计算器",
                                icon = Icons.Rounded.Calculate,
                                small = true,
                                modifier = Modifier.weight(1f).fillMaxHeight().padding(3.dp),
                                onClick = { onBeforeKey(); onToggleCalc() }
                            )
                        }
                    }
                }
                // 右列：删除 / 再记 / 保存（保存常驻且更高）
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    KeyButton(
                        label = null,
                        icon = Icons.Rounded.Backspace,
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(3.dp),
                        onClick = {
                            onBeforeKey()
                            if (calcMode) onCalcDel() else onDigit("del")
                        },
                        // v2.29.0：长按退格清空。金额输错一位要连点好几下退格，
                        // 清空是高频操作，长按比点「C」还快（计算器模式也一并清空）
                        onLongClick = {
                            onBeforeKey()
                            onClearAll()
                        }
                    )
                    KeyButton(
                        label = "再记",
                        opKey = true,
                        soundScene = KeySound.Scene.SAVE,
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(3.dp),
                        onClick = { onBeforeKey(); onSaveAndNext() }
                    )
                    KeyButton(
                        label = "保存",
                        primary = true,
                        soundScene = KeySound.Scene.SAVE,
                        modifier = Modifier.fillMaxWidth().weight(2f).padding(3.dp),
                        onClick = { onBeforeKey(); onSave() }
                    )
                }
            }
        }
    }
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
    val bg = when {
        primary -> Primary
        opKey -> PrimaryBg
        else -> CardWhite
    }
    // N37：每个按键都轻振一下（开关关闭时是空实现）
    val haptic = LocalKeyHaptic.current
    // N39：每个按键都轻响一下
    val sound = LocalKeySound.current
    val gesture = if (onLongClick != null) {
        Modifier.combinedClickable(
            onLongClick = {
                haptic()
                sound(soundScene)
                onLongClick()
            },
            onClick = {
                haptic()
                sound(soundScene)
                onClick()
            }
        )
    } else {
        Modifier.clickable {
            haptic()
            sound(soundScene)
            onClick()
        }
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.md))
            .then(gesture),
        shape = RoundedCornerShape(Radius.md),
        color = bg
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
                    fontSize = if (small) 13.sp else if (primary) 15.sp else 18.sp,
                    fontWeight = if (primary) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (primary) MaterialTheme.colorScheme.onPrimary else if (opKey) Primary else Ink,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
