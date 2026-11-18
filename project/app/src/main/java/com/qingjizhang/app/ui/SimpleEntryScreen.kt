package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Notes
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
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
import com.qingjizhang.app.ui.components.CardBox
import com.qingjizhang.app.ui.components.GlassSegBar
import com.qingjizhang.app.ui.components.LocalKeyHaptic
import com.qingjizhang.app.ui.components.LocalKeySound
import com.qingjizhang.app.ui.components.TextInputSheet
import com.qingjizhang.app.ui.components.rememberKeyHaptics
import com.qingjizhang.app.ui.components.rememberKeySound
import com.qingjizhang.app.ui.theme.Bg
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Income
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Line
import com.qingjizhang.app.ui.theme.OnPrimary
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.PrimaryText
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.KeySound
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.saveTxnAwait
import com.qingjizhang.app.vm.toast
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * v2.16.2：傻瓜模式（Beta）的记一笔。
 *
 * 只有四样东西：分类、金额、备注、时间。没有账户、标签、退款、手续费、应收应付。
 *
 * v2.17.0 重做（用户反馈「太粗糙、和主界面像两个软件」）：
 * - **去掉整块主题色顶栏**。原来是「一整条蓝 + 白字取消」，和首页的浅色卡片体系完全两套语言。
 *   现在是：关闭圆钮 + 支出/收入分段控件 + 日期胶囊，底色就是页面底色；
 * - **分类图标用分类自己的颜色**，和首页明细里的小图标同一套色，不再是「一片灰底 + 彩色图标」；
 * - **分类卡接上二级分类**（默认「无」，即原来的记法），不再只有一级；
 * - **键盘换成圆角按键**，不再是「1dp 描线分格」的硬边表格；
 * - **解决空旷**：分类卡在「顶栏 — 金额卡」之间垂直居中，金额卡贴着键盘。
 *   收入只有 5 个分类时，空白会上下均分而不是全堆在中间一块。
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
    // v2.29.0：保存要等写库结果再关页面（写库失败就别退出去）
    val scope = rememberCoroutineScope()
    val hostImeHeight = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }

    var type by remember { mutableStateOf(TxnType.EXPENSE) }
    var parentId by remember { mutableStateOf(0L) }
    /** 二级分类 id；0 = 没有细分（落到一级下的「无」） */
    var childId by remember { mutableStateOf(0L) }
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
    // 二级：排除「无」占位——它由二级行最左边那个「无」胶囊代表
    val level2 = remember(categories, parentId) {
        categories.filter {
            it.parentId == parentId && !it.hidden && it.name != Repository.PLACEHOLDER_CHILD
        }
    }
    LaunchedEffect(level1) {
        if (level1.none { it.id == parentId }) parentId = level1.firstOrNull()?.id ?: 0L
    }
    // 换一级分类 → 二级回到「无」（否则会带着上一个分类的细类 id 存进去）
    LaunchedEffect(parentId) { childId = 0L }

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
        // 选了细类就用它；没选就落到「无」——分类路径始终完整（报表 / 下钻都按二级 id 走）
        val child = categories.firstOrNull { it.id == childId && it.parentId == cat.id }
            ?: categories.firstOrNull { it.parentId == cat.id && it.name == Repository.PLACEHOLDER_CHILD }
        // v2.29.0：等写库结果再关页面。原来 saveTxn 是 fire-and-forget，
        // 页面先退、写库后失败，用户以为记上了其实没有
        scope.launch {
            vm.saveTxnAwait(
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
            ).also { if (it) onDismiss() }
        }
    }

    fun clearAmount() {
        amountText = ""
        accCents = 0L
        pendingOp = null
    }

    val dateLabel = when (DateFmt.dateOf(DateFmt.toMillis(dateTime))) {
        LocalDate.now() -> "今天"
        LocalDate.now().minusDays(1) -> "昨天"
        else -> dateTime.format(java.time.format.DateTimeFormatter.ofPattern("MM-dd"))
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalKeyHaptic provides haptic,
                LocalKeySound provides ding
            ) {
                Column(Modifier.fillMaxSize()) {
                    SimpleHeader(
                        type = type,
                        dateLabel = dateLabel,
                        onType = { t ->
                            if (t != type) {
                                haptic()
                                type = t
                            }
                        },
                        onDate = {
                            haptic()
                            showWheel = true
                        },
                        onCancel = onDismiss
                    )

                    // 分类卡：在「顶栏 — 金额卡」之间垂直居中；分类多到放不下时卡内滚动
                    BoxWithConstraints(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                    ) {
                        CardBox(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .heightIn(max = maxHeight),
                            radius = Radius.lg
                        ) {
                            Column(
                                Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 14.dp)
                            ) {
                                SimpleCatGrid(level1, parentId) { id ->
                                    haptic()
                                    ding(KeySound.Scene.CATEGORY)
                                    parentId = id
                                }
                                Spacer(Modifier.height(14.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                                Spacer(Modifier.height(12.dp))
                                SubCatRow(level2, childId) { id ->
                                    haptic()
                                    childId = id
                                }
                            }
                        }
                    }

                    // 金额 + 备注卡：贴着键盘
                    AmountCard(
                        type = type,
                        amountText = amountText,
                        note = note,
                        onNote = {
                            haptic()
                            showNote = true
                        }
                    )

                    SimpleKeypad(
                        onKey = { key ->
                            haptic()
                            when (key) {
                                "clear" -> clearAmount()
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

/**
 * 顶栏：关闭圆钮 + 支出/收入分段 + 日期胶囊。
 *
 * 和旧版最大的差别是**没有整块主题色**。用户说的「像两个软件」主要就是这条：
 * 首页是浅灰底 + 白卡，进来突然一整屏蓝。现在顶栏底色就是页面底色，只有控件是实的。
 */
@Composable
private fun SimpleHeader(
    type: TxnType,
    dateLabel: String,
    onType: (TxnType) -> Unit,
    onDate: () -> Unit,
    onCancel: () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        // 左：关闭圆钮
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .size(36.dp)
                .clip(CircleShape)
                .background(FieldBg)
                .clickable(onClick = onCancel),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "关闭",
                tint = Sub2,
                modifier = Modifier.size(19.dp)
            )
        }

        // 中：分段控件
        // v2.71.0：手写的「浅灰槽 + 白胶囊」换成 [GlassSegBar]（底栏同款材质 + 珠子滑行 + 拖拽拉伸）。
        // 宽度给死 154dp：原来靠 wrap content，换成分段条之后要靠槽的边界把「这是一条切换」讲清楚。
        GlassSegBar(
            items = listOf("支出", "收入"),
            selected = if (type == TxnType.INCOME) 1 else 0,
            onSelect = { onType(if (it == 1) TxnType.INCOME else TxnType.EXPENSE) },
            modifier = Modifier
                .align(Alignment.Center)
                .width(154.dp),
            height = 34.dp,
            fontSize = TypeScale.body,
            slot = FieldBg
        )

        // 右：日期胶囊
        // v2.43.0 无障碍：高度从固定 32dp 改成「至少 32dp + 上下内边距」——
        // 系统字号放到 1.3× 以上时，固定高度会把文字裁掉半行
        Row(
            Modifier
                .align(Alignment.CenterEnd)
                .heightIn(min = 32.dp)
                .clip(ContShapes.pill())
                .background(FieldBg)
                .clickable(onClick = onDate)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.CalendarMonth,
                contentDescription = null,
                tint = Sub2,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(dateLabel, fontSize = TypeScale.sub, color = Sub2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SegTab(label: String, on: Boolean, onClick: () -> Unit) {
    // v2.43.0 无障碍：宽高都改成「至少」，大字号下靠内边距撑开而不是被裁掉
    Box(
        Modifier
            .widthIn(min = 56.dp)
            .heightIn(min = 30.dp)
            .clip(ContShapes.pill())
            .background(if (on) CardWhite else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontSize = TypeScale.body,
            color = if (on) PrimaryText else Sub2,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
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
            if (rowIndex > 0) Spacer(Modifier.height(16.dp))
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
    val tint = categoryColor(c)
    Column(
        modifier = modifier
            .clip(ContShapes.card(Radius.md))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                // 未选中用分类自己的淡色（和首页明细的小图标同色），
                // 选中才用主题色实心 —— 原来整片灰底把 12 个分类糊成一样
                .background(if (on) Primary else tint.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                categoryIcon(c) ?: Icons.Rounded.MoreHoriz,
                contentDescription = null,
                tint = if (on) OnPrimary else tint,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            c.name,
            fontSize = TypeScale.sub,
            color = if (on) PrimaryText else Sub2,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 1.dp)
        )
    }
}

/**
 * 二级分类胶囊行：「无」在最左（= 不细分，就是原来的记法），后面是这个一级下的细类。
 *
 * 一级没有细类时**不隐藏整行**，而是显示一句灰字。隐藏的话切分类整页会跳一下，
 * 用户会以为点错了。
 */
@Composable
private fun SubCatRow(
    list: List<Category>,
    selectedId: Long,
    onPick: (Long) -> Unit
) {
    if (list.isEmpty()) {
        Text(
            "这个分类没有细类，直接记就行",
            fontSize = TypeScale.caption,
            color = Sub,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
        )
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        SubChip("无", selectedId == 0L) { onPick(0L) }
        list.forEach { c ->
            SubChip(c.name, selectedId == c.id) { onPick(c.id) }
        }
    }
}

@Composable
private fun SubChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(ContShapes.pill())
            .background(if (on) Primary else FieldBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontSize = TypeScale.sub,
            color = if (on) OnPrimary else Sub2,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

/** 金额 + 备注：一整张白卡，金额右对齐、备注是卡内最下面一行 */
@Composable
private fun AmountCard(
    type: TxnType,
    amountText: String,
    note: String,
    onNote: () -> Unit
) {
    CardBox(Modifier.padding(horizontal = 14.dp), radius = Radius.lg) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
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
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onNote)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.Notes,
                contentDescription = null,
                tint = Sub,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("备注", fontSize = TypeScale.sub, color = Sub2)
            Spacer(Modifier.width(10.dp))
            Text(
                note.ifBlank { "点击填写" },
                fontSize = TypeScale.sub,
                color = if (note.isBlank()) Sub else Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * 4×4 键盘：数字三列 + 功能列（退格 / + / − / 完成）。
 *
 * v2.17.0 换成圆角按键（52dp 高、13dp 连续圆角、6dp 间隙），
 * 不再是「1dp 底色当格线」的硬边表格——那一版在浅色下像 Excel，深色下更是糊成一片。
 */
@Composable
private fun SimpleKeypad(onKey: (String) -> Unit) {
    val rows = listOf(
        listOf("7", "8", "9", "del"),
        listOf("4", "5", "6", "+"),
        listOf("1", "2", "3", "-"),
        listOf(".", "0", "clear", "ok")
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .padding(top = 10.dp, bottom = 8.dp)
            .navigationBarsPadding()
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth().height(52.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { key ->
                    when (key) {
                        "del" -> KeyCell(Modifier.weight(1f), onClick = { onKey("del") }) {
                            Icon(
                                Icons.Rounded.Backspace,
                                contentDescription = "退格",
                                tint = Ink,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        "clear" -> KeyCell(Modifier.weight(1f), onClick = { onKey("clear") }) {
                            Text("清空", fontSize = TypeScale.sub, color = Sub2)
                        }
                        "ok" -> KeyCell(Modifier.weight(1f), primary = true, onClick = { onKey("ok") }) {
                            Text(
                                "完成",
                                fontSize = TypeScale.body,
                                color = OnPrimary,
                                fontWeight = FontWeight.Bold
                            )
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
            .clip(ContShapes.card(13.dp))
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
                shape = ContShapes.topRounded(Radius.lg),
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
                            color = PrimaryText,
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
