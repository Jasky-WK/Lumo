package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.LocalKeyHaptic
import com.qingjizhang.app.ui.components.LocalKeySound
import com.qingjizhang.app.ui.components.TextInputSheet
import com.qingjizhang.app.ui.components.rememberKeyHaptics
import com.qingjizhang.app.ui.components.rememberKeySound
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Income
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Line
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.KeySound
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.saveTxn
import com.qingjizhang.app.vm.toast
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * v2.16.2：傻瓜模式（Beta）的记一笔。
 *
 * 只有四样东西：一级分类、金额、备注、时间。没有账户、二级分类、标签、退款、手续费、应收应付。
 * 版式参照鲨鱼记账的「极简记账」：整块主题色顶栏（支出 / 收入 / 取消）、4 列大图标、
 * 右对齐金额、一条备注、4×4 键盘，点「今天」从底部推时间滚轮。
 *
 * **账户不强制**：这里记的账 accountId = 0（未指定账户），金额照常进统计与预算，
 * 但不进任何账户余额；首页会提示「有 N 笔支出没选账户」，点进去批量补。
 */
@Composable
fun SimpleEntryScreen(
    vm: AppViewModel,
    onDismiss: () -> Unit
) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val ledgerId by vm.currentLedgerId.collectAsStateWithLifecycle()
    val noteHistory by vm.noteHistory.collectAsStateWithLifecycle()
    val noteMemoryOn by vm.noteMemoryEnabled.collectAsStateWithLifecycle()
    val vibrateOn by vm.vibrateFeedback.collectAsStateWithLifecycle()
    val soundOn by vm.keySound.collectAsStateWithLifecycle()
    val haptic = rememberKeyHaptics(vibrateOn)
    val ding = rememberKeySound(soundOn)
    val hostImeHeight = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }

    var type by remember { mutableStateOf(TxnType.EXPENSE) }
    var parentId by remember { mutableStateOf(0L) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var dateTime by remember { mutableStateOf(LocalDateTime.now()) }
    var showNote by remember { mutableStateOf(false) }
    var showWheel by remember { mutableStateOf(false) }
    // 计算器：+ / − 只做顺序累加，不做优先级（傻瓜模式不需要 1+2×3 这种）
    var accCents by remember { mutableStateOf(0L) }
    var pendingOp by remember { mutableStateOf<String?>(null) }

    val catType = if (type == TxnType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
    // 「漏记款」是设置账户余额时自动生成的调整分类，傻瓜模式里不出现
    val level1 = remember(categories, catType) {
        categories.filter {
            it.type == catType && it.parentId == 0L && !it.hidden && it.name != "漏记款"
        }
    }
    LaunchedEffect(level1) {
        if (level1.none { it.id == parentId }) parentId = level1.firstOrNull()?.id ?: 0L
    }

    fun currentCents(): Long {
        val cur = Money.parse(amountText.ifBlank { "0" }) ?: 0L
        return when (pendingOp) {
            "+" -> accCents + cur
            "-" -> (accCents - cur).coerceAtLeast(0L)
            else -> cur
        }
    }

    fun doSave() {
        val amount = currentCents()
        if (amount <= 0L) {
            vm.toast("请先输入金额")
            return
        }
        val cat = level1.firstOrNull { it.id == parentId }
        if (cat == null) {
            vm.toast("请选择分类")
            return
        }
        // 二级固定落在「无」：不细分，但分类路径完整（报表 / 下钻都按二级 id 走）
        val child = categories.firstOrNull {
            it.parentId == cat.id && it.name == Repository.PLACEHOLDER_CHILD
        }
        vm.saveTxn(
            Txn(
                ledgerId = ledgerId,
                accountId = 0L,
                categoryId = child?.id ?: cat.id,
                type = type,
                amountCents = amount,
                note = note.trim(),
                dateMillis = DateFmt.toMillis(dateTime)
            ),
            isNew = true
        )
        onDismiss()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = CardWhite) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalKeyHaptic provides haptic,
                LocalKeySound provides ding
            ) {
                Column(Modifier.fillMaxSize()) {
                    SimpleHeader(
                        type = type,
                        onType = { t ->
                            if (t != type) {
                                haptic()
                                type = t
                            }
                        },
                        onCancel = onDismiss
                    )

                    // 分类网格：一屏 4 行，多了在区域内滚动（不把键盘顶走）
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 16.dp)
                    ) {
                        SimpleCatGrid(level1, parentId) { id ->
                            haptic()
                            ding(KeySound.Scene.CATEGORY)
                            parentId = id
                        }
                    }

                    // 金额：右对齐，和参考图一样贴着键盘
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(end = 18.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            "¥",
                            fontSize = TypeScale.sub,
                            color = amountColor(type),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 5.dp, end = 2.dp)
                        )
                        Text(
                            if (amountText.isBlank()) "0.00" else amountText,
                            fontSize = TypeScale.amount,
                            fontWeight = FontWeight.Bold,
                            color = amountColor(type),
                            maxLines = 1
                        )
                    }

                    // 备注：整条浅灰，点开走公共输入窗口
                    Box(
                        Modifier
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 10.dp)
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(Radius.sm))
                            .background(FieldBg)
                            .clickable {
                                haptic()
                                showNote = true
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            "备注：",
                            fontSize = TypeScale.sub,
                            color = Sub2
                        )
                        Text(
                            note.ifBlank { "点击填写备注" },
                            fontSize = TypeScale.sub,
                            color = if (note.isBlank()) Sub else Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 34.dp, end = 8.dp)
                        )
                    }

                    SimpleKeypad(
                        dateLabel = when (DateFmt.dateOf(DateFmt.toMillis(dateTime))) {
                            LocalDate.now() -> "今天"
                            LocalDate.now().minusDays(1) -> "昨天"
                            else -> dateTime.format(
                                java.time.format.DateTimeFormatter.ofPattern("MM-dd")
                            )
                        },
                        onKey = { key ->
                            haptic()
                            when (key) {
                                "today" -> showWheel = true
                                "del" -> {
                                    amountText = amountText.dropLast(1)
                                    if (amountText == ".") amountText = ""
                                }
                                "+", "-" -> {
                                    val cur = Money.parse(amountText.ifBlank { "0" }) ?: 0L
                                    accCents = when (pendingOp) {
                                        "+" -> accCents + cur
                                        "-" -> (accCents - cur).coerceAtLeast(0L)
                                        else -> cur
                                    }
                                    pendingOp = key
                                    amountText = ""
                                }
                                "ok" -> doSave()
                                "." -> if (!amountText.contains(".")) {
                                    amountText = if (amountText.isBlank()) "0." else amountText + "."
                                }
                                else -> {
                                    if (amountText.contains(".") &&
                                        amountText.substringAfter(".").length >= 2
                                    ) return@SimpleKeypad
                                    if (amountText == "0") amountText = ""
                                    amountText += key
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showNote) {
        TextInputSheet(
            title = "备注",
            initial = note,
            placeholder = "",
            singleLine = false,
            candidateProvider = { q ->
                if (!noteMemoryOn || q.isBlank()) emptyList()
                else noteHistory.filter { it != q && it.contains(q, ignoreCase = true) }.take(5)
            },
            hostImeHeight = hostImeHeight,
            onCancel = { showNote = false },
            onConfirm = { note = it; showNote = false }
        )
    }

    if (showWheel) {
        DateWheelDialog(
            initial = dateTime.toLocalDate(),
            onDismiss = { showWheel = false },
            onConfirm = { d ->
                dateTime = d.atTime(dateTime.hour, dateTime.minute)
                showWheel = false
            }
        )
    }
}

private fun amountColor(type: TxnType): Color =
    if (type == TxnType.INCOME) Income else Expense

/** 整块主题色顶栏：支出 / 收入居中 + 取消在右（版式对齐参考图） */
@Composable
private fun SimpleHeader(
    type: TxnType,
    onType: (TxnType) -> Unit,
    onCancel: () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(Primary)
            .statusBarsPadding()
            .height(52.dp)
    ) {
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SimpleTab("支出", type == TxnType.EXPENSE) { onType(TxnType.EXPENSE) }
            Spacer(Modifier.width(44.dp))
            SimpleTab("收入", type == TxnType.INCOME) { onType(TxnType.INCOME) }
        }
        Text(
            "取消",
            fontSize = TypeScale.body,
            color = Color.White.copy(alpha = 0.92f),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .clickable(onClick = onCancel)
                .padding(horizontal = 16.dp)
        )
    }
}

@Composable
private fun SimpleTab(label: String, on: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .height(52.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            label,
            fontSize = TypeScale.title,
            color = if (on) Color.White else Color.White.copy(alpha = 0.72f),
            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium
        )
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier
                .size(width = 26.dp, height = 3.dp)
                .clip(RoundedCornerShape(Radius.xs))
                .background(if (on) Color.White else Color.Transparent)
        )
    }
}

/** 4 列大圆分类网格：圆 48dp、图标 22dp，与完整模式的圆形网格完全一套尺寸 */
@Composable
private fun SimpleCatGrid(
    list: List<Category>,
    selectedId: Long,
    onPick: (Long) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        list.chunked(4).forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) Spacer(Modifier.height(26.dp))
            Row(Modifier.fillMaxWidth()) {
                row.forEach { c ->
                    SimpleCatItem(
                        c = c,
                        on = c.id == selectedId,
                        modifier = Modifier.weight(1f)
                    ) { onPick(c.id) }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (list.isEmpty()) {
            Text("还没有分类，请到「设置 → 分类管理」添加", fontSize = TypeScale.sub, color = Sub)
        }
    }
}

@Composable
private fun SimpleCatItem(
    c: Category,
    on: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.md))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (on) Primary else FieldBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                categoryIcon(c) ?: Icons.Rounded.MoreHoriz,
                contentDescription = null,
                tint = if (on) MaterialTheme.colorScheme.onPrimary else categoryColor(c),
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(9.dp))
        Text(
            c.name,
            fontSize = TypeScale.sub,
            color = if (on) Primary else Sub2,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 1.dp)
        )
    }
}

/** 4×4 键盘：数字三列 + 功能列（今天 / + / − / 完成），格线用 1dp 底色画 */
@Composable
private fun SimpleKeypad(dateLabel: String, onKey: (String) -> Unit) {
    val rows = listOf(
        listOf("7", "8", "9", "today"),
        listOf("4", "5", "6", "+"),
        listOf("1", "2", "3", "-"),
        listOf(".", "0", "del", "ok")
    )
    Column(
        Modifier
            .fillMaxWidth()
            .background(Line)
            .navigationBarsPadding()
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) Spacer(Modifier.height(1.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(59.dp),
                horizontalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                row.forEach { key ->
                    when (key) {
                        "today" -> KeyCell(Modifier.weight(1f), onClick = { onKey("today") }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = Sub2,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(dateLabel, fontSize = TypeScale.sub, color = Sub2)
                            }
                        }
                        "del" -> KeyCell(Modifier.weight(1f), onClick = { onKey("del") }) {
                            Icon(
                                Icons.Rounded.Backspace,
                                contentDescription = "退格",
                                tint = Ink,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        "ok" -> KeyCell(Modifier.weight(1f), primary = true, onClick = { onKey("ok") }) {
                            Text("完成", fontSize = TypeScale.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                        "+", "-" -> KeyCell(Modifier.weight(1f), onClick = { onKey(key) }) {
                            Text(key, fontSize = TypeScale.title, color = Sub2)
                        }
                        else -> KeyCell(Modifier.weight(1f), onClick = { onKey(key) }) {
                            Text(key, fontSize = TypeScale.large, color = Ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyCell(
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier
            .fillMaxHeight()
            .background(if (primary) Primary else CardWhite)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

/**
 * 时间滚轮：年 / 月 / 日三列，用系统 NumberPicker（手感与 iOS 滚轮接近，
 * 不用自己写 fling + snap）。日数会跟着年月自动收窄（2 月不会出现 30 号）。
 */
@Composable
private fun DateWheelDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    var year by remember { mutableStateOf(initial.year) }
    var month by remember { mutableStateOf(initial.monthValue) }
    var day by remember { mutableStateOf(initial.dayOfMonth) }
    val maxDay = remember(year, month) { YearMonth.of(year, month).lengthOfMonth() }
    LaunchedEffect(maxDay) { if (day > maxDay) day = maxDay }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.34f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .navigationBarsPadding(),
                shape = RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg),
                color = CardWhite
            ) {
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "取消",
                            fontSize = TypeScale.body,
                            color = Sub2,
                            modifier = Modifier
                                .clickable(onClick = onDismiss)
                                .padding(vertical = 8.dp)
                        )
                        Spacer(Modifier.weight(1f))
                        Text("选择日期", fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, color = Ink)
                        Spacer(Modifier.weight(1f))
                        Text(
                            "确定",
                            fontSize = TypeScale.body,
                            color = Primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable { onConfirm(LocalDate.of(year, month, day)) }
                                .padding(vertical = 8.dp)
                        )
                    }
                    Row(Modifier.fillMaxWidth().height(216.dp)) {
                        WheelColumn(
                            values = (initial.year - 10..initial.year + 10).toList(),
                            current = year,
                            suffix = "年",
                            modifier = Modifier.weight(1f)
                        ) { year = it }
                        WheelColumn(
                            values = (1..12).toList(),
                            current = month,
                            suffix = "月",
                            modifier = Modifier.weight(1f)
                        ) { month = it }
                        WheelColumn(
                            values = (1..maxDay).toList(),
                            current = day,
                            suffix = "日",
                            modifier = Modifier.weight(1f)
                        ) { day = it }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun WheelColumn(
    values: List<Int>,
    current: Int,
    suffix: String,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit
) {
    val cb by rememberUpdatedState(onChange)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val textColor = if (androidx.compose.foundation.isSystemInDarkTheme())
        android.graphics.Color.WHITE else android.graphics.Color.parseColor("#1B2430")

    AndroidView(
        modifier = modifier.fillMaxHeight(),
        factory = {
            android.widget.NumberPicker(ctx).apply {
                minValue = values.first()
                maxValue = values.last()
                wrapSelectorWheel = false
                descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                // API 29+ 才支持改数字颜色；以下版本沿用系统默认色（浅色主题下正好是深色）
                if (android.os.Build.VERSION.SDK_INT >= 29) setTextColor(textColor)
                value = current.coerceIn(minValue, maxValue)
                setFormatter { v -> "$v$suffix" }
                setOnValueChangedListener { _, _, newVal -> cb(newVal) }
            }
        },
        update = { picker ->
            if (picker.minValue != values.first()) picker.minValue = values.first()
            if (picker.maxValue != values.last()) picker.maxValue = values.last()
            if (picker.value != current) picker.value = current.coerceIn(picker.minValue, picker.maxValue)
        }
    )
}
