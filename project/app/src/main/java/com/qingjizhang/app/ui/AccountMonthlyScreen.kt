package com.qingjizhang.app.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.*
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.accountMonths
import com.qingjizhang.app.vm.balanceOfAccount
import com.qingjizhang.app.vm.deleteTxn
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * 账户详情：先逐月流水总览，点某个月才展开该月的每一笔。
 * 不再展示「初始余额」——余额由「设置账户余额」维护并留痕在「漏记款」账单里。
 */
@Composable
fun AccountMonthlyScreen(
    vm: AppViewModel,
    accountId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenTxn: (Long) -> Unit
) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    // v2.13.1step：同上，账本过滤查不到时退到全量账户
    val accountsUnfiltered by vm.accountsUnfiltered.collectAsStateWithLifecycle()
    val allTxns by vm.txns.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val account = accounts.firstOrNull { it.id == accountId }
        ?: accountsUnfiltered.firstOrNull { it.id == accountId }

    var expanded by remember { mutableStateOf("") }
    // v2.15.1：流水筛选 0=全部 1=支出 2=收入 3=转账（含借贷）
    var filter by remember { mutableStateOf(0) }
    // v2.15.6：卡面任意方向旋转。
    // 用 mutableFloatStateOf 同步写，不能用「每个 drag 事件 launch { snapTo() }」——
    // 多个协程并发操作同一个 Animatable 会互相覆盖，角度增量被吞掉，表现就是「拖很远也翻不过去」。
    val cardRotY = remember { mutableFloatStateOf(0f) }
    val cardRotX = remember { mutableFloatStateOf(0f) }
    val uiScope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf<Txn?>(null) }
    var editing by remember { mutableStateOf<Txn?>(null) }

    val catById = remember(categories) { categories.associateBy { it.id } }
    val accById = remember(accounts) { accounts.associateBy { it.id } }
    // N38：标签名（txnId -> 标签），列表副标题里展示
    val tagMap by vm.txnTagMap.collectAsStateWithLifecycle()
    // F20：左滑展开项由列表托管，滚动时自动收起
    val listState = rememberLazyListState()
    val swipe = rememberSwipeOpenState(listState.isScrollInProgress)

    val months = remember(account, allTxns) {
        if (account == null) emptyList() else vm.accountMonths(account)
    }
    LaunchedEffect(months) {
        if (expanded.isEmpty() && months.isNotEmpty()) expanded = months.first().monthKey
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
    editing?.let { t ->
        AddEntrySheet(vm = vm, request = AddSheetRequest(editing = t), onDismiss = { editing = null })
    }

    if (account == null) {
        Column(Modifier.fillMaxSize()) {
            BackTopBar("账户", onBack)
            EmptyState(Icons.Rounded.SearchOff, "这个账户已经不存在了")
        }
        return
    }

    val totalIncome = months.sumOf { it.incomeCents }
    val totalExpense = months.sumOf { it.expenseCents }

    // v2.15.1：筛选相关的统计（口径与列表一致：转账/借贷不算收支）
    val accountTxns = remember(months) { months.flatMap { it.txns } }
    val totalExpenseCount = remember(accountTxns) { accountTxns.count { it.type == TxnType.EXPENSE } }
    val totalIncomeCount = remember(accountTxns) { accountTxns.count { it.type == TxnType.INCOME } }
    val totalExpenseAvg = if (totalExpenseCount > 0) totalExpense / totalExpenseCount else 0L
    val totalIncomeAvg = if (totalIncomeCount > 0) totalIncome / totalIncomeCount else 0L
    val transferTxns = remember(accountTxns) {
        accountTxns.filter { it.type == TxnType.TRANSFER || it.type == TxnType.LEND_BORROW }
    }
    val totalTransferOut = remember(transferTxns) {
        transferTxns.filter { it.accountId == account.id }.sumOf { it.amountCents }
    }
    val totalTransferIn = remember(transferTxns) {
        transferTxns.filter { it.transferToAccountId == account.id }.sumOf { it.amountCents }
    }
    val totalTransferCount = transferTxns.size
    val totalCount = months.sumOf { it.txns.size }
    val balance = vm.balanceOfAccount(account)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item {
            BackTopBar(
                title = account.name,
                onBack = onBack,
                actions = {
                    IconAction(Icons.Rounded.Edit, onEdit, tint = Primary)
                }
            )
        }
        item {
            Column(Modifier.padding(horizontal = 14.dp)) {
                // v2.15.1：账户卡面（样式由 account.cardStyle 决定，0 表示按类型自动分配）
                Box(
                    Modifier
                        .graphicsLayer {
                            rotationY = cardRotY.floatValue
                            rotationX = cardRotX.floatValue
                            cameraDistance = 18f * density
                        }
                        // 任意方向旋转；如果起手明显是上下滑，就让给 LazyColumn 滚列表
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var sumX = 0f
                                var sumY = 0f
                                var claimed = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (change.changedToUp()) break
                                    val dx = change.positionChange().x
                                    val dy = change.positionChange().y
                                    sumX += dx
                                    sumY += dy
                                    if (!claimed) {
                                        // 位移超过 10px 才定方向；垂直为主直接放弃（让列表滚）
                                        if (abs(sumX) > 10f && abs(sumX) >= abs(sumY)) {
                                            claimed = true
                                        } else if (abs(sumY) > 10f && abs(sumY) > abs(sumX)) {
                                            break
                                        }
                                    }
                                    if (claimed) {
                                        change.consume()
                                        // 同步累加，不夹 Y 的范围 → 可以一直转、能翻到背面
                                        cardRotY.floatValue += dx * 0.55f
                                        cardRotX.floatValue =
                                            (cardRotX.floatValue - dy * 0.4f).coerceIn(-45f, 45f)
                                    }
                                }
                                // 松手：Y 吸附到最近的正面 / 反面，X 回正
                                val fromY = cardRotY.floatValue
                                val toY = kotlin.math.round(fromY / 180f) * 180f
                                uiScope.launch {
                                    androidx.compose.animation.core.animate(
                                        0f, 1f,
                                        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)
                                    ) { fraction, _ ->
                                        cardRotY.floatValue = fromY + (toY - fromY) * fraction
                                    }
                                }
                                val fromX = cardRotX.floatValue
                                uiScope.launch {
                                    androidx.compose.animation.core.animate(
                                        0f, 1f,
                                        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow)
                                    ) { fraction, _ ->
                                        cardRotX.floatValue = fromX * (1f - fraction)
                                    }
                                }
                            }
                        }
                ) {
                    // 归一化到 0~360 判断当前朝向：±90° 以内是正面，转过去就是反面
                    val norm = ((cardRotY.floatValue % 360f) + 360f) % 360f
                    val showFront = norm <= 90f || norm >= 270f
                    if (showFront) {
                        AccountCardFace(account = account, balanceCents = balance)
                    } else {
                        // 反面自身再转 180°，否则文字会是镜像的
                        Box(Modifier.graphicsLayer { rotationY = 180f }) {
                            AccountCardBack(account = account)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                // 三按钮筛选：只筛下面的流水，不承担记账入口
                AccountFilterBar(current = filter, onSelect = { filter = it })

                Spacer(Modifier.height(12.dp))
                CardBox {
                    Column(Modifier.padding(14.dp)) {
                        // 三个数字跟着筛选走——选「支出」时不该还显示收入
                        Row {
                            when (filter) {
                                0 -> {
                                    HeadCell("累计收入", "+" + Money.text(totalIncome), Income, Modifier.weight(1f))
                                    HeadCell("累计支出", "-" + Money.text(totalExpense), Expense, Modifier.weight(1f))
                                    HeadCell("账单笔数", "$totalCount 笔", Ink, Modifier.weight(1f))
                                }
                                1 -> {
                                    HeadCell("支出合计", "-" + Money.text(totalExpense), Expense, Modifier.weight(1f))
                                    HeadCell("支出笔数", "$totalExpenseCount 笔", Ink, Modifier.weight(1f))
                                    HeadCell("平均每笔", Money.text(totalExpenseAvg), Sub2, Modifier.weight(1f))
                                }
                                2 -> {
                                    HeadCell("收入合计", "+" + Money.text(totalIncome), Income, Modifier.weight(1f))
                                    HeadCell("收入笔数", "$totalIncomeCount 笔", Ink, Modifier.weight(1f))
                                    HeadCell("平均每笔", Money.text(totalIncomeAvg), Sub2, Modifier.weight(1f))
                                }
                                else -> {
                                    HeadCell("转出", "-" + Money.text(totalTransferOut), Expense, Modifier.weight(1f))
                                    HeadCell("转入", "+" + Money.text(totalTransferIn), Income, Modifier.weight(1f))
                                    HeadCell("转账笔数", "$totalTransferCount 笔", Ink, Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (months.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "这个账户还没有账单",
                    hint = "记一笔时选中这个账户就会出现在这里"
                )
            }
        } else {
            item {
                SectionTitle("逐月流水", trailing = "点月份展开每一笔")
            }
            items(months, key = { it.monthKey }) { m ->
                Column(Modifier.padding(horizontal = 14.dp)) {
                    CardBox(radius = 14.dp) {
                        Column {
                            MonthRow(
                                monthKey = m.monthKey,
                                income = m.incomeCents,
                                expense = m.expenseCents,
                                net = m.netCents,
                                endBalance = m.endBalanceCents,
                                opened = expanded == m.monthKey,
                                onClick = {
                                    expanded = if (expanded == m.monthKey) "" else m.monthKey
                                }
                            )
                            if (expanded == m.monthKey) {
                                // v2.15.1：按顶部筛选过滤该月账单
                                val monthTxns = remember(m.monthKey, filter) {
                                    m.txns.filter { t ->
                                        when (filter) {
                                            1 -> t.type == TxnType.EXPENSE
                                            2 -> t.type == TxnType.INCOME
                                            3 -> t.type == TxnType.TRANSFER || t.type == TxnType.LEND_BORROW
                                            else -> true
                                        }
                                    }
                                }
                                // 展开哪个月就只为那个月分组排序，并缓存住（N16）
                                val byDay = remember(m.monthKey, filter) {
                                    monthTxns.groupBy { DateFmt.dateOf(it.dateMillis) }
                                        .toList()
                                        .sortedByDescending { it.first }
                                }
                                if (byDay.isEmpty()) {
                                    Text(
                                        "这个月没有" + when (filter) {
                                            1 -> "支出"
                                            2 -> "收入"
                                            else -> "转账"
                                        } + "记录",
                                        fontSize = TypeScale.sub,
                                        color = Sub,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                    )
                                }
                                byDay.forEach { (day, list) ->
                                    DayHeader(day, list)
                                    list.forEach { t ->
                                        Box(Modifier.padding(bottom = 6.dp)) {
                                            SwipeRow(
                                                onEdit = { editing = t },
                                                onDelete = { pendingDelete = t },
                                                onTap = { onOpenTxn(t.id) },
                                                expanded = swipe.isOpen(t.id),
                                                anyExpanded = swipe.id != null,
                                                onExpand = { swipe.setOpen(t.id, true) },
                                                onCollapse = { swipe.close() }
                                            ) {
                                                TxnRowContent(
                                                    title = txnTitle(t, catById),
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
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun HeadCell(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = TypeScale.body, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}

@Composable
private fun MonthRow(
    monthKey: String,
    income: Long,
    expense: Long,
    net: Long,
    endBalance: Long,
    opened: Boolean,
    onClick: () -> Unit
) {
    val parts = monthKey.split("-")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(54.dp)) {
            Text(parts.getOrNull(0) ?: "", fontSize = TypeScale.caption, color = Sub)
            Text(
                (parts.getOrNull(1) ?: "").trimStart('0') + " 月",
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "收 " + Money.text(income) + " · 支 " + Money.text(expense),
                fontSize = TypeScale.caption,
                color = Sub2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "净 " + (if (net > 0) "+" else "") + Money.text(net),
                fontSize = TypeScale.caption,
                color = if (net < 0) Expense else Primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                Money.text(endBalance),
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                color = if (endBalance < 0) Expense else Ink
            )
            Spacer(Modifier.height(3.dp))
            Text("月末余额", fontSize = TypeScale.caption, color = Sub)
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            if (opened) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Sub,
            modifier = Modifier.size(15.dp)
        )
    }
}

/**
 * v2.15.1：账户详情页的筛选条（全部 / 支出 / 收入 / 转账）。
 *
 * 只做筛选，不承担记账入口——点了不会跳去记一笔。
 * 「全部」是额外加的：只有三个按钮时，用户一进来看到的不是完整流水，容易以为漏了数据。
 */
@Composable
private fun AccountFilterBar(current: Int, onSelect: (Int) -> Unit) {
    val items = listOf("全部", "支出", "收入", "转账")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.md))
            .background(FieldBg)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        items.forEachIndexed { i, label ->
            val on = current == i
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(Radius.sm))
                    .background(if (on) CardWhite else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = TypeScale.sub,
                    color = if (on) Ink else Sub,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}
