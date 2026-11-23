package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.Holding
import com.qingjizhang.app.data.InvestLogic
import com.qingjizhang.app.ui.components.AmountText
import com.qingjizhang.app.ui.components.CardBox
import com.qingjizhang.app.ui.components.ConfirmDialog
import com.qingjizhang.app.ui.components.EmptyState
import com.qingjizhang.app.ui.components.GlassButton
import com.qingjizhang.app.ui.components.GlassPageScaffold
import com.qingjizhang.app.ui.components.IconAction
import com.qingjizhang.app.ui.components.IconBadge
import com.qingjizhang.app.ui.components.InlineEmpty
import com.qingjizhang.app.ui.components.RowDivider
import com.qingjizhang.app.ui.components.SectionTitle
import com.qingjizhang.app.ui.components.TipBanner
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Income
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Muted
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Purple
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Teal
import com.qingjizhang.app.ui.theme.WarnBg
import com.qingjizhang.app.ui.theme.WarnFg
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.Orange
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.deleteHolding
import com.qingjizhang.app.vm.saveHolding

/**
 * 投资理财账户详情（v2.76.0 建立 / v2.76.1 改口径）。
 *
 * ## 为什么单独一页
 * 普通账户的详情是「逐月流水」（[AccountMonthlyScreen]）；投资理财账户还要看
 * **持仓**——份额、成本、净值、浮动盈亏。同一个入口按账户类型分叉，不新增模块、不动底栏。
 * 顶栏留了「账单」入口，随时能回到逐月流水（转账、买入卖出都记在那里）。
 *
 * ## 唯一口径（v2.76.1）
 * - **账户余额 = 初始余额 + 流水**，和普通账户完全一样。从银行卡「理财买入」转进来，
 *   余额就加；赎回转出去，余额就减。持仓**不参与**余额计算。
 * - **持仓 = 这笔钱分配给了哪些产品**。`未分配 = 余额 − 持仓市值合计`，
 *   还有钱闲着就提示去分配（[InvestLogic.unallocatedCents]）。
 * - 改市值只改「已分配」，不改余额、不写流水。浮盈浮亏因此天然不进收支与净资产，
 *   卖出落袋那一刻由用户自己记一笔收入，那时才真正作数。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvestAccountScreen(
    vm: AppViewModel,
    accountId: Long,
    onBack: () -> Unit,
    onEditAccount: () -> Unit,
    onOpenMonthly: () -> Unit
) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val unfiltered by vm.accountsUnfiltered.collectAsStateWithLifecycle()
    val allHoldings by vm.holdings.collectAsStateWithLifecycle()
    val balances by vm.balances.collectAsStateWithLifecycle()
    val ledgerId by vm.currentLedgerId.collectAsStateWithLifecycle()
    val account = accounts.firstOrNull { it.id == accountId }
        ?: unfiltered.firstOrNull { it.id == accountId }

    var sheetOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Holding?>(null) }
    var deleteTarget by remember { mutableStateOf<Holding?>(null) }

    if (account == null) {
        GlassPageScaffold(title = "投资理财", onBack = onBack) { top ->
            Column(Modifier.fillMaxSize().padding(top = top)) {
                EmptyState(Icons.Rounded.Savings, "这个账户已经不存在了")
            }
        }
        return
    }

    val mine = remember(allHoldings, accountId) {
        allHoldings.filter { it.accountId == accountId }.sortedBy { it.sortOrder }
    }
    val balanceCents = balances.firstOrNull { it.account.id == accountId }?.balanceCents ?: 0L
    val allocatedCents = InvestLogic.allocatedCents(mine)
    val unallocatedCents = InvestLogic.unallocatedCents(balanceCents, allocatedCents)
    val costCents = mine.sumOf { it.costCents }
    val profitCents = allocatedCents - costCents
    val updatedAt = mine.maxOfOrNull { it.updatedAt } ?: 0L

    GlassPageScaffold(
        title = account.name,
        onBack = onBack,
        actions = {
            IconAction(
                Icons.Rounded.ReceiptLong,
                onClick = onOpenMonthly,
                contentDescription = "看这个账户的账单"
            )
            IconAction(
                Icons.Rounded.Edit,
                onClick = onEditAccount,
                contentDescription = "编辑账户"
            )
        }
    ) { top ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = top, bottom = 40.dp)
        ) {
            item {
                SummaryCard(
                    account = account,
                    balanceCents = balanceCents,
                    allocatedCents = allocatedCents,
                    unallocatedCents = unallocatedCents,
                    profitCents = profitCents,
                    count = mine.size,
                    updatedAt = updatedAt
                )
            }

            // 还有钱闲着就提醒去分配（浮盈那种负差不用催）
            if (unallocatedCents > 0L) {
                item {
                    Spacer(Modifier.height(10.dp))
                    TipBanner(
                        text = "还有 " + Money.withSymbol(unallocatedCents) +
                            " 没分配。给它记一条持仓（基金 / 股票 / 余额宝都行），这笔钱才算落到具体产品上。",
                        icon = Icons.Rounded.PieChart,
                        bg = WarnBg,
                        fg = WarnFg,
                        action = {
                            Text(
                                "去分配",
                                fontSize = TypeScale.sub,
                                fontWeight = FontWeight.Bold,
                                color = WarnFg,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(Radius.sm))
                                    .clickable {
                                        editing = null
                                        sheetOpen = true
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    )
                }
            }

            item { SectionTitle("持仓", trailing = if (mine.isEmpty()) "还没有" else "共 ${mine.size} 只") }

            if (mine.isEmpty()) {
                item {
                    CardBox {
                        InlineEmpty(
                            icon = Icons.Rounded.Savings,
                            title = "还没有持仓",
                            hint = if (balanceCents > 0L) {
                                "这个账户里的钱还没分配。加一只基金或股票，填上它现在值多少，未分配额度就会相应减少"
                            } else {
                                "基金、股票、余额宝这类都可以加进来；持仓只记录钱分配到了哪，不影响账户余额"
                            }
                        )
                    }
                }
            } else {
                item {
                    CardBox {
                        mine.forEachIndexed { index, holding ->
                            HoldingRow(
                                holding = holding,
                                onClick = {
                                    editing = holding
                                    sheetOpen = true
                                }
                            )
                            if (index != mine.lastIndex) RowDivider()
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(12.dp))
                GlassButton(
                    text = if (mine.isEmpty()) "分配第一笔" else "再分配一笔",
                    onClick = {
                        editing = null
                        sheetOpen = true
                    },
                    icon = Icons.Rounded.PieChart,
                    primary = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Spacer(Modifier.height(14.dp))
                val hint = buildString {
                    append("这个账户的余额来自账单：从别的账户转进来就加、赎回转出去就减，")
                    append("和持仓市值没有关系。")
                    if (unallocatedCents < 0L) {
                        append("\n持仓市值比账户里的钱多 ")
                        append(Money.withSymbol(-unallocatedCents))
                        append("，那是浮盈。")
                    }
                    if (account.countInNetWorth) {
                        append("\n浮盈浮亏不进余额、也不进收支统计；卖出落袋那一刻自己记一笔收入，才真正算数。")
                    } else {
                        append("\n这个账户已关掉「计入净资产」：连余额都不计入，浮盈浮亏当然更不作数。")
                    }
                }
                Text(
                    hint,
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }

    if (sheetOpen && account != null) {
        HoldingSheet(
            vm = vm,
            ledgerId = ledgerId,
            accountId = account.id,
            accountName = account.name,
            holding = editing,
            onDelete = editing?.let { h -> { deleteTarget = h; sheetOpen = false } },
            onDismiss = { sheetOpen = false }
        )
    }

    deleteTarget?.let { h ->
        ConfirmDialog(
            title = "删除这笔持仓？",
            text = "「${h.name}」会从持仓里移除，未分配额度相应变多。" +
                "账户余额不受影响——余额只认账单，卖出后如果钱回到了银行卡，记得再记一笔转账。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                vm.deleteHolding(h)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

/** 盈亏配色：中国习惯红涨绿跌，和记账语义（收入绿 / 支出红）是两套，不能混用 */
@Composable
internal fun profitColor(cents: Long): Color = when {
    cents > 0L -> Expense
    cents < 0L -> Income
    else -> Sub
}

@Composable
private fun SummaryCard(
    account: Account,
    balanceCents: Long,
    allocatedCents: Long,
    unallocatedCents: Long,
    profitCents: Long,
    count: Int,
    updatedAt: Long
) {
    CardBox {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("账户余额", fontSize = TypeScale.sub, color = Sub)
                Spacer(Modifier.weight(1f))
                if (!account.countInNetWorth) TagLabel("不计净资产")
            }
            Spacer(Modifier.height(5.dp))
            AmountText(balanceCents, fontSize = TypeScale.amount, color = Ink)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "已分配 " + Money.text(allocatedCents),
                    fontSize = TypeScale.sub,
                    color = Sub
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (unallocatedCents >= 0L) {
                        "未分配 " + Money.text(unallocatedCents)
                    } else {
                        "市值高于余额 " + Money.text(-unallocatedCents)
                    },
                    fontSize = TypeScale.sub,
                    fontWeight = FontWeight.SemiBold,
                    color = if (unallocatedCents > 0L) Primary else profitColor(-unallocatedCents)
                )
            }
            Spacer(Modifier.height(11.dp))
            RowDivider()
            Spacer(Modifier.height(11.dp))
            Row {
                SumCell("持仓", if (count > 0) "$count 只" else "—", Modifier.weight(1f))
                SumCell(
                    "浮动盈亏",
                    if (count > 0) Money.signed(profitCents) else "—",
                    Modifier.weight(1f)
                )
                SumCell(
                    "市值更新",
                    if (updatedAt > 0L) com.qingjizhang.app.util.DateFmt.isoDate(updatedAt).takeLast(5) else "未更新",
                    Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SumCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontSize = TypeScale.caption, color = Muted)
        Spacer(Modifier.height(3.dp))
        Text(
            value,
            fontSize = TypeScale.sub,
            fontWeight = FontWeight.SemiBold,
            color = Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TagLabel(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(Radius.sm))
            .background(FieldBg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, fontSize = TypeScale.caption, color = Sub, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HoldingRow(holding: Holding, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(kindIcon(holding.kind), kindColor(holding.kind))
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                holding.name,
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sub = buildString {
                if (holding.code.isNotBlank()) append(holding.code).append(" · ")
                when {
                    holding.units > 0 && holding.netValue > 0 ->
                        append(trimNumber(holding.units)).append(" 份 · 净值 ").append(trimNumber(holding.netValue))
                    holding.units > 0 -> append(trimNumber(holding.units)).append(" 份")
                    holding.netValue > 0 -> append("净值 ").append(trimNumber(holding.netValue))
                    else -> append(holding.kind)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(sub, fontSize = TypeScale.caption, color = Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            AmountText(holding.valueCents, fontSize = TypeScale.title, color = Ink)
            Spacer(Modifier.height(2.dp))
            Text(
                Money.signed(holding.profitCents),
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.SemiBold,
                color = profitColor(holding.profitCents)
            )
        }
    }
}

private fun kindIcon(kind: String) = when (kind) {
    Holding.KIND_STOCK -> Icons.Rounded.ShowChart
    Holding.KIND_CASH_FUND -> Icons.Rounded.AccountBalanceWallet
    Holding.KIND_GOLD -> Icons.Rounded.Paid
    Holding.KIND_INSURANCE -> Icons.Rounded.Shield
    Holding.KIND_OTHER -> Icons.Rounded.Category
    else -> Icons.Rounded.PieChart
}

@Composable
private fun kindColor(kind: String) = when (kind) {
    Holding.KIND_STOCK -> Expense
    Holding.KIND_CASH_FUND -> Teal
    Holding.KIND_GOLD -> Orange
    Holding.KIND_INSURANCE -> Purple
    Holding.KIND_OTHER -> Muted
    else -> Primary
}

/** 12.5000 -> "12.5"，0.0 -> "0"（直接用 EntryKeyboard 里那份，别重复定义） */

/**
 * 持仓编辑面板。
 *
 * 只用系统键盘、不接自绘键盘：这一页不是高频录入（一年也就调几次市值），
 * 为它复制一套记一笔的键盘不划算。市值是唯一真值，份额 × 净值只是回填的快捷方式。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HoldingSheet(
    vm: AppViewModel,
    ledgerId: Long,
    accountId: Long,
    accountName: String,
    holding: Holding?,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(holding) { mutableStateOf(holding?.name.orEmpty()) }
    var code by remember(holding) { mutableStateOf(holding?.code.orEmpty()) }
    var kind by remember(holding) { mutableStateOf(holding?.kind ?: Holding.KIND_FUND) }
    var unitsText by remember(holding) {
        mutableStateOf(if ((holding?.units ?: 0.0) > 0.0) trimNumber(holding!!.units) else "")
    }
    var costText by remember(holding) {
        mutableStateOf(if ((holding?.costCents ?: 0L) > 0L) Money.text(holding!!.costCents) else "")
    }
    var netValueText by remember(holding) {
        mutableStateOf(if ((holding?.netValue ?: 0.0) > 0.0) trimNumber(holding!!.netValue) else "")
    }
    var valueText by remember(holding) {
        mutableStateOf(if ((holding?.valueCents ?: 0L) != 0L) Money.text(holding!!.valueCents) else "")
    }
    var note by remember(holding) { mutableStateOf(holding?.note.orEmpty()) }

    val valueCents = Money.parse(valueText) ?: 0L
    val canSave = name.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = com.qingjizhang.app.ui.theme.CardWhite
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                if (holding == null) "分配一笔 · $accountName" else "改这笔分配",
                fontSize = TypeScale.title,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "市值只用来算「已分配多少」，不影响账户余额，也不生成收支账单",
                fontSize = TypeScale.caption,
                color = Sub
            )

            Spacer(Modifier.height(14.dp))
            Text("品种", fontSize = TypeScale.caption, color = Sub, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                // 6 个品种分两行，避免横向挤出屏幕
                Column(Modifier.weight(1f)) {
                    Holding.KIND_FUND.let { KindChip(it, kind == it) { kind = it } }
                    Spacer(Modifier.height(6.dp))
                    Holding.KIND_CASH_FUND.let { KindChip(it, kind == it) { kind = it } }
                }
                Column(Modifier.weight(1f)) {
                    Holding.KIND_STOCK.let { KindChip(it, kind == it) { kind = it } }
                    Spacer(Modifier.height(6.dp))
                    Holding.KIND_GOLD.let { KindChip(it, kind == it) { kind = it } }
                }
                Column(Modifier.weight(1f)) {
                    Holding.KIND_INSURANCE.let { KindChip(it, kind == it) { kind = it } }
                    Spacer(Modifier.height(6.dp))
                    Holding.KIND_OTHER.let { KindChip(it, kind == it) { kind = it } }
                }
            }

            Spacer(Modifier.height(16.dp))
            InvestField("名称", name, { name = it }, "如 易方达蓝筹精选")
            Spacer(Modifier.height(10.dp))
            InvestField("代码", code, { code = it }, "选填，如 005827")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InvestField("持有份额", unitsText, { unitsText = it }, "选填", Modifier.weight(1f), numeric = true)
                InvestField("当前净值", netValueText, { netValueText = it }, "选填", Modifier.weight(1f), numeric = true)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InvestField("投入成本", costText, { costText = it }, "选填", Modifier.weight(1f), numeric = true)
                InvestField("当前市值", valueText, { valueText = it }, "必填", Modifier.weight(1f), numeric = true)
            }
            // 份额 × 净值 快捷回填：只在两个数都填了的时候出现
            val units = unitsText.toDoubleOrNull() ?: 0.0
            val net = netValueText.toDoubleOrNull() ?: 0.0
            if (units > 0.0 && net > 0.0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "按份额 × 净值 = " + Money.withSymbol(Math.round(units * net * 100)),
                    fontSize = TypeScale.caption,
                    color = Primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(Radius.sm))
                        .clickable {
                            valueText = Money.text(Math.round(units * net * 100))
                        }
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            InvestField("备注", note, { note = it }, "选填")

            if (valueCents > 0L) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "保存后只重算「已分配 / 未分配」，账户余额不变",
                    fontSize = TypeScale.caption,
                    color = Muted
                )
            }

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onDelete != null) {
                    GlassButton(
                        text = "删除",
                        onClick = onDelete,
                        primary = false,
                        accentOverride = Expense,
                        icon = Icons.Rounded.DeleteOutline,
                        modifier = Modifier.weight(1f)
                    )
                }
                GlassButton(
                    text = if (holding == null) "保存持仓" else "保存修改",
                    onClick = {
                        val base = holding ?: Holding(
                            ledgerId = ledgerId,
                            accountId = accountId,
                            name = name.trim()
                        )
                        vm.saveHolding(
                            base.copy(
                                ledgerId = base.ledgerId.takeIf { it > 0L } ?: ledgerId,
                                accountId = accountId,
                                name = name.trim(),
                                code = code.trim(),
                                kind = kind,
                                units = unitsText.toDoubleOrNull() ?: 0.0,
                                costCents = Money.parse(costText) ?: 0L,
                                netValue = netValueText.toDoubleOrNull() ?: 0.0,
                                valueCents = valueCents,
                                note = note.trim()
                            ),
                            isNew = holding == null
                        )
                        onDismiss()
                    },
                    enabled = canSave,
                    modifier = Modifier.weight(1.4f)
                )
            }
        }
    }
}

@Composable
private fun KindChip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.md))
            .background(if (on) Primary.copy(alpha = 0.12f) else FieldBg)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = TypeScale.sub,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
            color = if (on) Primary else Sub
        )
    }
}

@Composable
private fun InvestField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    numeric: Boolean = false
) {
    Column(modifier) {
        Text(label, fontSize = TypeScale.caption, color = Sub, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(5.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Medium,
                color = Ink,
                textAlign = if (numeric) TextAlign.End else TextAlign.Start
            ),
            cursorBrush = SolidColor(Primary),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text
            ),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.md))
                        .background(FieldBg)
                        .padding(horizontal = 12.dp, vertical = 11.dp)
                ) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            fontSize = TypeScale.body,
                            color = Muted,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = if (numeric) TextAlign.End else TextAlign.Start
                        )
                    }
                    inner()
                }
            }
        )
    }
}
