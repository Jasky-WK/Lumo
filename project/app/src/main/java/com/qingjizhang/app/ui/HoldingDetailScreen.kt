package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Savings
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.AutoInvest
import com.qingjizhang.app.data.AutoInvestLogic
import com.qingjizhang.app.data.Holding
import com.qingjizhang.app.data.HoldingLog
import com.qingjizhang.app.data.InvestLogic
import com.qingjizhang.app.ui.components.AmountText
import com.qingjizhang.app.ui.components.CardBox
import com.qingjizhang.app.ui.components.ConfirmDialog
import com.qingjizhang.app.ui.components.EmptyState
import com.qingjizhang.app.ui.components.InlineEmpty
import com.qingjizhang.app.ui.components.GlassButton
import com.qingjizhang.app.ui.components.GlassPageScaffold
import com.qingjizhang.app.ui.components.IconAction
import com.qingjizhang.app.ui.components.RowDivider
import com.qingjizhang.app.ui.components.SectionTitle
import com.qingjizhang.app.ui.components.ToggleSwitch
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Income
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Muted
import com.qingjizhang.app.ui.theme.Orange
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.addHoldingDividend
import com.qingjizhang.app.vm.addToHolding
import com.qingjizhang.app.vm.deleteHoldingLog
import com.qingjizhang.app.vm.editHoldingLog
import com.qingjizhang.app.vm.removeAutoInvest
import com.qingjizhang.app.vm.saveAutoInvest
import com.qingjizhang.app.vm.toggleAutoInvest
import com.qingjizhang.app.vm.deleteHolding
import com.qingjizhang.app.vm.sellHolding
import com.qingjizhang.app.vm.updateHoldingQuote
import java.time.LocalDate
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 单只持仓 = **子账户**（v2.76.2 建立 / v2.78.0 加流水）。
 *
 * 投资理财账户页点某一只持仓进这里，把「改净值 / 加仓 / 定投 / 分红 / 卖出」做成五个明确动作，
 * 而不是让用户在一个大表单里自己算。页面底部有**这只子账户自己的流水**（holding_log），
 * 建仓、改净值、加仓、定投扣款、分红、再投、卖出都按时间列出来，和账单一样 ——
 * 改完净值不会「查不到痕迹」。
 *
 * ## 三个动作对余额的影响（口径见 `Repository.sellHolding` / `recordHoldingDividend`）
 * - **更新净值**：只改持仓自己的市值与份额，账户余额一分不动；
 * - **分红 · 现金**：钱真的进账户余额（记一笔「投资收益」收入），市值等下次更新净值再降；
 * - **分红 · 再投**：不动钱、不写流水，只按净值折算份额；
 * - **卖出**：落袋差额（到账 − 成本）记收益/亏损，到账金额用互转转到目标账户，
 *   持仓按比例缩水、全卖即删。余额净减少「卖出部分的成本」，本金离场、浮盈落袋。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HoldingDetailScreen(
    vm: AppViewModel,
    holdingId: Long,
    onBack: () -> Unit
) {
    val allHoldings by vm.holdings.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val balances by vm.balances.collectAsStateWithLifecycle()
    val ledgerId by vm.currentLedgerId.collectAsStateWithLifecycle()
    val holding = allHoldings.firstOrNull { it.id == holdingId }
    val account = accounts.firstOrNull { it.id == holding?.accountId }
    val allPlans by vm.autoInvests.collectAsStateWithLifecycle()
    val plans = remember(allPlans, holdingId) { allPlans.filter { it.holdingId == holdingId } }
    // v2.78.0：子账户流水（建仓 / 净值 / 加仓 / 定投 / 卖出 / 分红）
    val allLogs by vm.holdingLogs.collectAsStateWithLifecycle()
    val logs = remember(allLogs, holdingId) { allLogs.filter { it.holdingId == holdingId } }

    var quoteOpen by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    var autoOpen by remember { mutableStateOf(false) }
    var autoTarget by remember { mutableStateOf<AutoInvest?>(null) }
    var autoDeleteTarget by remember { mutableStateOf<AutoInvest?>(null) }
    var dividendOpen by remember { mutableStateOf(false) }
    var sellOpen by remember { mutableStateOf(false) }
    var editOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    // v2.79.0：流水也能像账单一样点开改 / 删
    var logEdit by remember { mutableStateOf<HoldingLog?>(null) }
    var logDelete by remember { mutableStateOf<HoldingLog?>(null) }

    if (holding == null) {
        GlassPageScaffold(title = "持仓", onBack = onBack) { top ->
            Column(Modifier.fillMaxSize().padding(top = top)) {
                EmptyState(Icons.Rounded.Savings, "这笔持仓已经不存在了")
            }
        }
        return
    }

    GlassPageScaffold(
        title = holding.name,
        onBack = onBack,
        actions = {
            IconAction(
                Icons.Rounded.Edit,
                onClick = { editOpen = true },
                contentDescription = "编辑持仓信息"
            )
        }
    ) { top ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 14.dp, end = 14.dp, top = top)
                .padding(bottom = 40.dp)
        ) {
            QuoteCard(holding = holding, accountName = account?.name.orEmpty())

            Spacer(Modifier.height(12.dp))
            GlassButton(
                text = "更新净值 / 市值",
                onClick = { quoteOpen = true },
                icon = Icons.Rounded.ShowChart,
                primary = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(
                    text = "加仓",
                    onClick = { addOpen = true },
                    icon = Icons.Rounded.Add,
                    primary = false,
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = "定投",
                    onClick = {
                        autoTarget = plans.firstOrNull()
                        autoOpen = true
                    },
                    icon = Icons.Rounded.Repeat,
                    primary = false,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(
                    text = "分红",
                    onClick = { dividendOpen = true },
                    icon = Icons.Rounded.Paid,
                    primary = false,
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = "卖出",
                    onClick = { sellOpen = true },
                    icon = Icons.Rounded.CallMade,
                    primary = false,
                    modifier = Modifier.weight(1f)
                )
            }

            if (plans.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                SectionTitle("定投", trailing = if (plans.all { !it.enabled }) "已暂停" else "进行中")
                CardBox {
                    plans.forEachIndexed { index, plan ->
                        PlanRow(plan = plan) {
                            autoTarget = plan
                            autoOpen = true
                        }
                        if (index != plans.lastIndex) RowDivider()
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            SectionTitle("流水", trailing = if (logs.isEmpty()) "还没有" else "共 ${logs.size} 条")
            if (logs.isEmpty()) {
                CardBox {
                    InlineEmpty(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "还没有流水",
                        hint = "建仓、更新净值、加仓、定投、分红、卖出都会记在这里，和账单一样按时间排，点一行就能改"
                    )
                }
            } else {
                val shown = logs.take(30)
                CardBox {
                    shown.forEachIndexed { index, log ->
                        LogRow(log) { logEdit = log }
                        if (index != shown.lastIndex) RowDivider()
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "点一行可以改金额 / 净值 / 日期，也能删除；改完这只子账户的份额与成本会自动重算",
                    fontSize = TypeScale.caption,
                    color = Muted,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                if (logs.size > shown.size) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "只显示最近 " + shown.size + " 条，共 " + logs.size + " 条",
                        fontSize = TypeScale.caption,
                        color = Muted,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            SectionTitle("这个账户")
            CardBox {
                Column(Modifier.padding(14.dp)) {
                    InfoRow("所属账户", account?.name ?: "—")
                    if (holding.code.isNotBlank()) {
                        Spacer(Modifier.height(9.dp))
                        InfoRow("代码", holding.code)
                    }
                    Spacer(Modifier.height(9.dp))
                    InfoRow("品种", holding.kind)
                    Spacer(Modifier.height(9.dp))
                    InfoRow("上次更新", DateFmt.isoDate(holding.updatedAt))
                    if (holding.note.isNotBlank()) {
                        Spacer(Modifier.height(9.dp))
                        InfoRow("备注", holding.note)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                "更新净值只改这只子账户的市值，不动账户里的现金；分红现金会进账户并记一笔「投资收益」；" +
                    "卖出默认把钱留在这个账户里当现金，也可以直接转去银行卡，赚的那部分单独记成收益。",
                fontSize = TypeScale.caption,
                color = Sub,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            Spacer(Modifier.height(18.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(ContShapes.of(Radius.md))
                    .clickable { deleteOpen = true }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = Expense,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text("删除这笔持仓", fontSize = TypeScale.sub, color = Expense, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (addOpen) {
        AddPositionSheet(
            holding = holding,
            accountBalanceCents = account?.let { acc ->
                balances.firstOrNull { it.account.id == acc.id }?.balanceCents
            } ?: 0L,
            onDismiss = { addOpen = false },
            onConfirm = { amount, nav, date ->
                vm.addToHolding(holding, amount, nav, date)
                addOpen = false
            }
        )
    }

    if (autoOpen) {
        AutoInvestSheet(
            vm = vm,
            holding = holding,
            ledgerId = ledgerId,
            existing = autoTarget,
            onDismiss = {
                autoOpen = false
                autoTarget = null
            }
        )
    }

    autoDeleteTarget?.let { plan ->
        ConfirmDialog(
            title = "终止这个定投？",
            text = "「${holding.name}」" + plan.label + " 每期 " + Money.withSymbol(plan.amountCents) +
                " 的计划会停掉。已经扣过的期数和份额都保留，不会回滚。",
            confirmText = "终止",
            danger = true,
            onConfirm = {
                vm.removeAutoInvest(plan)
                autoDeleteTarget = null
            },
            onDismiss = { autoDeleteTarget = null }
        )
    }

    if (quoteOpen) {
        QuoteSheet(
            holding = holding,
            onDismiss = { quoteOpen = false },
            onSave = { units, nav, value ->
                vm.updateHoldingQuote(holding, units, nav, value)
                quoteOpen = false
            }
        )
    }

    if (dividendOpen) {
        DividendSheet(
            holding = holding,
            onDismiss = { dividendOpen = false },
            onConfirm = { amount, reinvest, date ->
                vm.addHoldingDividend(holding, amount, reinvest, date)
                dividendOpen = false
            }
        )
    }

    if (sellOpen) {
        SellSheet(
            holding = holding,
            accounts = accounts.filter { it.id != holding.accountId },
            onDismiss = { sellOpen = false },
            onConfirm = { proceeds, toAccountId, allOut, date ->
                vm.sellHolding(holding, proceeds, toAccountId, allOut, date)
                sellOpen = false
                onBack()
            }
        )
    }

    if (editOpen && account != null) {
        HoldingSheet(
            vm = vm,
            ledgerId = ledgerId,
            accountId = account.id,
            accountName = account.name,
            holding = holding,
            onDelete = null,
            onDismiss = { editOpen = false }
        )
    }

    logEdit?.let { log ->
        LogEditSheet(
            log = log,
            onDismiss = { logEdit = null },
            onSave = { amount, nav, unitsAfter, value, cost, date, note ->
                vm.editHoldingLog(log, amount, nav, unitsAfter, value, cost, date, note)
                logEdit = null
            },
            onDelete = {
                logEdit = null
                logDelete = log
            }
        )
    }

    logDelete?.let { log ->
        ConfirmDialog(
            title = "删除这条流水？",
            text = "「" + DateFmt.isoDate(log.dateMillis).takeLast(5) + " " + HoldingLog.typeName(log.type) + "」" +
                "会被删掉，它生成的那几笔账单也一起删。整只子账户会从建仓开始重算一遍，" +
                "份额 / 成本 / 市值都会跟着变。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                vm.deleteHoldingLog(log)
                logDelete = null
            },
            onDismiss = { logDelete = null }
        )
    }

    if (deleteOpen) {
        ConfirmDialog(
            title = "删除这笔持仓？",
            text = "「${holding.name}」这个子账户和它的流水都会删掉，账户现金不受影响。" +
                "如果还想留个念想，可以改成卖出而不是删除。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                vm.deleteHolding(holding)
                deleteOpen = false
                onBack()
            },
            onDismiss = { deleteOpen = false }
        )
    }
}

@Composable
private fun QuoteCard(holding: Holding, accountName: String) {
    val profit = holding.profitCents
    CardBox {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (accountName.isBlank()) holding.name else "$accountName · ${holding.kind}",
                fontSize = TypeScale.caption,
                color = Sub
            )
            Spacer(Modifier.height(6.dp))
            AmountText(holding.valueCents, fontSize = TypeScale.amount, color = Ink)
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "浮动盈亏 " + Money.signed(profit),
                    fontSize = TypeScale.sub,
                    fontWeight = FontWeight.SemiBold,
                    color = profitColor(profit)
                )
                if (holding.costCents > 0L) {
                    val ratio = profit.toFloat() / holding.costCents * 100f
                    Spacer(Modifier.width(6.dp))
                    Text(
                        (if (ratio >= 0f) "+" else "") + String.format("%.2f", ratio) + "%",
                        fontSize = TypeScale.caption,
                        color = profitColor(profit)
                    )
                }
            }
            Spacer(Modifier.height(11.dp))
            RowDivider()
            Spacer(Modifier.height(11.dp))
            Row {
                SmallCell("持有份额", if (holding.units > 0) trimNumber(holding.units) else "—", Modifier.weight(1f))
                SmallCell("当前净值", if (holding.netValue > 0) trimNumber(holding.netValue) else "—", Modifier.weight(1f))
                SmallCell("投入成本", Money.text(holding.costCents), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SmallCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontSize = TypeScale.caption, color = Muted)
        Spacer(Modifier.height(3.dp))
        Text(
            value,
            fontSize = TypeScale.sub,
            fontWeight = FontWeight.SemiBold,
            color = Ink,
            maxLines = 1
        )
    }
}

/**
 * 子账户的一行流水（v2.78.0）。
 *
 * 视觉上照账单行走：左图标、中间「类型 + 日期 · 净值 · 份额」、右侧金额。
 * 只有「动钱」的动作才显示金额（加仓/定投支出红、卖出/分红到账绿），
 * 改净值这种不动的显示当前市值，灰色。
 */
@Composable
private fun LogRow(log: HoldingLog, onClick: () -> Unit) {
    val icon = when (log.type) {
        HoldingLog.TYPE_ADD, HoldingLog.TYPE_AUTO -> Icons.Rounded.Add
        HoldingLog.TYPE_SELL -> Icons.Rounded.CallMade
        HoldingLog.TYPE_DIVIDEND, HoldingLog.TYPE_REINVEST -> Icons.Rounded.Paid
        HoldingLog.TYPE_QUOTE -> Icons.Rounded.ShowChart
        else -> Icons.Rounded.Savings
    }
    val (right, rightColor) = when (log.type) {
        HoldingLog.TYPE_ADD, HoldingLog.TYPE_AUTO -> "−" + Money.withSymbol(log.amountCents) to Expense
        HoldingLog.TYPE_SELL -> "+" + Money.withSymbol(log.amountCents) to Income
        HoldingLog.TYPE_DIVIDEND -> "+" + Money.withSymbol(log.amountCents) to Income
        HoldingLog.TYPE_REINVEST -> "+" + trimNumber(log.unitsDelta) + " 份" to Sub
        else -> Money.text(log.valueAfter) to Sub
    }
    val sub = buildString {
        append(DateFmt.isoDate(log.dateMillis).takeLast(5))
        if (log.netValue > 0.0) {
            append(" · 净值 ")
            append(trimNumber(log.netValue))
        }
        if (log.unitsDelta != 0.0) {
            append(" · ")
            if (log.unitsDelta > 0) append("+")
            append(trimNumber(log.unitsDelta))
            append(" 份")
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(ContShapes.of(Radius.sm))
                .background(FieldBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = rightColor, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                HoldingLog.typeName(log.type),
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            )
            Spacer(Modifier.height(2.dp))
            Text(sub, fontSize = TypeScale.caption, color = Muted, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            right,
            fontSize = TypeScale.body,
            fontWeight = FontWeight.SemiBold,
            color = rightColor
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = TypeScale.sub, color = Sub)
        Spacer(Modifier.weight(1f))
        Text(value, fontSize = TypeScale.sub, fontWeight = FontWeight.SemiBold, color = Ink)
    }
}

// ---------------- 面板：更新净值 ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuoteSheet(
    holding: Holding,
    onDismiss: () -> Unit,
    onSave: (units: Double, netValue: Double, valueCents: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var unitsText by remember {
        mutableStateOf(if (holding.units > 0.0) trimNumber(holding.units) else "")
    }
    var navText by remember {
        mutableStateOf(if (holding.netValue > 0.0) trimNumber(holding.netValue) else "")
    }
    var valueText by remember {
        mutableStateOf(if (holding.valueCents != 0L) Money.text(holding.valueCents) else "")
    }

    val units = unitsText.toDoubleOrNull() ?: 0.0
    val nav = navText.toDoubleOrNull() ?: 0.0
    val autoValue = if (units > 0.0 && nav > 0.0) Math.round(units * nav * 100) else 0L
    val valueCents = Money.parse(valueText) ?: 0L
    val canSave = valueCents > 0L || autoValue > 0L

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = CardWhite) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("更新净值 / 市值", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "只改这笔持仓的市值，账户余额不变；市值涨跌会体现在浮动盈亏与未分配额度上",
                fontSize = TypeScale.caption,
                color = Sub
            )

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InvestField("持有份额", unitsText, { unitsText = it }, "选填", Modifier.weight(1f), numeric = true)
                InvestField("最新净值", navText, { navText = it }, "选填", Modifier.weight(1f), numeric = true)
            }
            Spacer(Modifier.height(12.dp))
            InvestField("当前市值", valueText, { valueText = it }, "填市值，或按份额×净值自动算", numeric = true)

            if (autoValue > 0L) {
                Spacer(Modifier.height(9.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(ContShapes.of(Radius.sm))
                        .clickable { valueText = Money.text(autoValue) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "按份额 × 净值 = " + Money.withSymbol(autoValue),
                        fontSize = TypeScale.caption,
                        color = Primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (valueCents != autoValue) {
                        Spacer(Modifier.width(6.dp))
                        Text("点这里用这个数", fontSize = TypeScale.caption, color = Muted)
                    }
                }
            }

            if (valueCents > 0L) {
                val old = holding.valueCents
                val diff = valueCents - old
                Spacer(Modifier.height(12.dp))
                Text(
                    if (old <= 0L) "市值 " + Money.withSymbol(valueCents)
                    else "市值 " + Money.signed(diff) + "（" + Money.withSymbol(old) + " → " + Money.withSymbol(valueCents) + "）",
                    fontSize = TypeScale.caption,
                    color = if (diff == 0L) Sub else profitColor(diff)
                )
            }

            Spacer(Modifier.height(18.dp))
            GlassButton(
                text = "保存",
                onClick = {
                    val finalValue = if (valueCents > 0L) valueCents else autoValue
                    onSave(units, nav, finalValue)
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ---------------- 面板：分红 ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DividendSheet(
    holding: Holding,
    onDismiss: () -> Unit,
    onConfirm: (amountCents: Long, reinvest: Boolean, dateMillis: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountText by remember { mutableStateOf("") }
    var reinvest by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(LocalDate.now()) }

    val amount = Money.parse(amountText) ?: 0L
    val canReinvest = holding.netValue > 0.0
    val canSave = amount > 0L && (!reinvest || canReinvest)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = CardWhite) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("分红", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text("「${holding.name}」", fontSize = TypeScale.caption, color = Sub)

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                ModeChip("现金分红", !reinvest, Modifier.weight(1f)) { reinvest = false }
                ModeChip("红利再投", reinvest, Modifier.weight(1f)) { reinvest = true }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (reinvest) {
                    if (canReinvest) {
                        "不动钱、不写账单：按净值 " + trimNumber(holding.netValue) + " 把分红折成份额加到持仓上"
                    } else {
                        "红利再投要先在「更新净值」里填当前净值，否则没法折算份额"
                    }
                } else {
                    "钱进这个账户的余额，并记一笔「投资收益」收入（会算进当月收入）"
                },
                fontSize = TypeScale.caption,
                color = if (reinvest && !canReinvest) Expense else Sub,
                lineHeight = 17.sp
            )

            Spacer(Modifier.height(14.dp))
            InvestField("分红金额", amountText, { amountText = it }, "如 120.00", numeric = true)

            if (reinvest && amount > 0L && canReinvest) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "≈ 增加 " + trimNumber(amount / 100.0 / holding.netValue) + " 份",
                    fontSize = TypeScale.caption,
                    color = Primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(12.dp))
            DatePickRow("分红日期", date) { date = it }

            Spacer(Modifier.height(18.dp))
            GlassButton(
                text = "确认分红",
                onClick = { onConfirm(amount, reinvest, DateFmt.toMillis(date)) },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ---------------- 面板：卖出 ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SellSheet(
    holding: Holding,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onConfirm: (proceedsCents: Long, toAccountId: Long, allOut: Boolean, dateMillis: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var proceedsText by remember { mutableStateOf("") }
    // v2.78.0：默认把钱留在本账户当现金（卖掉再买别的产品是最常见的）
    var keepInAccount by remember { mutableStateOf(true) }
    var toAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id ?: 0L) }
    var date by remember { mutableStateOf(LocalDate.now()) }

    val proceeds = Money.parse(proceedsText) ?: 0L
    val p = if (holding.valueCents <= 0L) 1.0
    else (proceeds.toDouble() / holding.valueCents).coerceAtMost(1.0)
    val allOut = holding.valueCents <= 0L || (proceeds > 0L && p >= 1.0)
    val soldCost = if (allOut) holding.costCents else Math.round(holding.costCents * p)
    val gain = proceeds - soldCost
    val canSave = proceeds > 0L && (keepInAccount || toAccountId != 0L)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = CardWhite) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("卖出", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "「${holding.name}」当前市值 " + Money.withSymbol(holding.valueCents) +
                    " · 成本 " + Money.withSymbol(holding.costCents),
                fontSize = TypeScale.caption,
                color = Sub
            )

            Spacer(Modifier.height(16.dp))
            InvestField("到账金额", proceedsText, { proceedsText = it }, "卖出后实际到手多少", numeric = true)

            if (proceeds > 0L) {
                Spacer(Modifier.height(9.dp))
                Text(
                    if (allOut) "这笔持仓全部卖出（市值清零）"
                    else "卖出后剩余市值 ≈ " + Money.withSymbol(holding.valueCents - proceeds) +
                        "，份额按同比例减少",
                    fontSize = TypeScale.caption,
                    color = Sub
                )
                if (holding.costCents > 0L) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (gain >= 0L) "这次落袋收益 " + Money.signed(gain) + "，会记一笔「投资收益」收入"
                        else "这次亏损 " + Money.signed(gain) + "，只冲减余额、不算支出统计",
                        fontSize = TypeScale.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = profitColor(gain)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            SectionTitle("钱去哪儿")
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                ModeChip(
                    text = "留在本账户",
                    on = keepInAccount,
                    modifier = Modifier.weight(1f)
                ) { keepInAccount = true }
                ModeChip(
                    text = "转到别的账户",
                    on = !keepInAccount,
                    modifier = Modifier.weight(1f)
                ) { keepInAccount = false }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (keepInAccount) "卖出所得变成这个基金账户里的现金，可以接着买别的产品"
                else "卖出所得直接互转到你选的账户，基金账户里不留现金",
                fontSize = TypeScale.caption,
                color = Muted,
                lineHeight = 16.sp
            )

            if (!keepInAccount) {
                Spacer(Modifier.height(12.dp))
                if (accounts.isEmpty()) {
                    Text(
                        "当前账本没有别的账户可转入。可以选「留在本账户」，或先去账户页建一个银行卡账户。",
                        fontSize = TypeScale.caption,
                        color = Expense,
                        lineHeight = 17.sp
                    )
                } else {
                    CardBox {
                        accounts.forEachIndexed { index, acc ->
                            AccountPickRow(
                                account = acc,
                                selected = acc.id == toAccountId,
                                onClick = { toAccountId = acc.id }
                            )
                            if (index != accounts.lastIndex) RowDivider()
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            DatePickRow("卖出日期", date) { date = it }

            Spacer(Modifier.height(6.dp))
            Text(
                "账单里会记「本金回流」和「收益 / 亏损」两笔，合计就是到账金额；" +
                    if (keepInAccount) "钱留在本账户。" else "另外还有一笔互转到目标账户。",
                fontSize = TypeScale.caption,
                color = Muted,
                lineHeight = 16.sp
            )

            Spacer(Modifier.height(18.dp))
            GlassButton(
                text = "确认卖出",
                onClick = {
                    onConfirm(proceeds, if (keepInAccount) 0L else toAccountId, allOut, DateFmt.toMillis(date))
                },
                enabled = canSave,
                accentOverride = Expense,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ---------------- 小件 ----------------

@Composable
private fun ModeChip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(ContShapes.of(Radius.md))
            .background(if (on) Primary.copy(alpha = 0.12f) else FieldBg)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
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
private fun AccountPickRow(account: Account, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(account.name, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(account.type, fontSize = TypeScale.caption, color = Sub)
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = Primary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun DatePickRow(label: String, date: LocalDate, onPick: (LocalDate) -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.md))
            .background(FieldBg)
            .clickable {
                android.app.DatePickerDialog(
                    context,
                    { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d)) },
                    date.year,
                    date.monthValue - 1,
                    date.dayOfMonth
                ).show()
            }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = TypeScale.body, color = Sub)
        Spacer(Modifier.weight(1f))
        Text(date.toString(), fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, color = Ink)
    }
}

// ---------------- 定投计划行 ----------------

@Composable
private fun PlanRow(plan: AutoInvest, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "每期 " + Money.withSymbol(plan.amountCents) + " · " + plan.label,
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (!plan.enabled) "已暂停，不会自动扣款"
                else "下次 " + DateFmt.isoDate(plan.nextAt).takeLast(5) +
                    (if (plan.allowOverdraft) " · 允许透支" else " · 余额不足则跳过"),
                fontSize = TypeScale.caption,
                color = if (plan.enabled) Sub else Muted
            )
        }
        Text(
            if (plan.enabled) "进行中" else "已暂停",
            fontSize = TypeScale.caption,
            fontWeight = FontWeight.SemiBold,
            color = if (plan.enabled) Primary else Muted
        )
    }
}

// ---------------- 面板：加仓 ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPositionSheet(
    holding: Holding,
    accountBalanceCents: Long,
    onDismiss: () -> Unit,
    onConfirm: (amountCents: Long, netValue: Double, dateMillis: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountText by remember { mutableStateOf("") }
    var navText by remember {
        mutableStateOf(if (holding.netValue > 0.0) trimNumber(holding.netValue) else "")
    }
    var overdraft by remember { mutableStateOf(true) }

    val amount = Money.parse(amountText) ?: 0L
    val nav = navText.toDoubleOrNull() ?: 0.0
    val addUnits = AutoInvestLogic.unitsOf(amount, if (nav > 0.0) nav else holding.netValue)
    val insufficient = amount > accountBalanceCents
    val blocked = insufficient && !overdraft
    val canSave = amount > 0L && !blocked

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = CardWhite) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("加仓", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "「${holding.name}」当前净值 " +
                    (if (holding.netValue > 0.0) trimNumber(holding.netValue) else "未填") +
                    " · 持有 " + trimNumber(holding.units) + " 份",
                fontSize = TypeScale.caption,
                color = Sub
            )

            Spacer(Modifier.height(16.dp))
            InvestField("加仓金额", amountText, { amountText = it }, "如 1000.00", numeric = true)
            Spacer(Modifier.height(12.dp))
            InvestField("成交净值", navText, { navText = it }, "填净值才能折算份额", numeric = true)

            if (amount > 0L) {
                Spacer(Modifier.height(9.dp))
                Text(
                    "预计增加 " + trimNumber(addUnits) + " 份，加仓后持有 " +
                        trimNumber(holding.units + addUnits) + " 份",
                    fontSize = TypeScale.caption,
                    color = Primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(14.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(ContShapes.of(Radius.md))
                    .background(FieldBg)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("扣款来源", fontSize = TypeScale.body, color = Sub)
                Spacer(Modifier.weight(1f))
                Text(
                    "账户余额 " + Money.withSymbol(accountBalanceCents),
                    fontSize = TypeScale.sub,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("允许透支", fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, color = Ink)
                    Text(
                        "余额不够也照常买入，账户余额与未分配都会变成负数",
                        fontSize = TypeScale.caption,
                        color = Muted,
                        lineHeight = 16.sp
                    )
                }
                ToggleSwitch(checked = overdraft, onChange = { overdraft = it })
            }

            if (insufficient) {
                Spacer(Modifier.height(10.dp))
                Text(
                    if (overdraft) {
                        "余额不足 " + Money.withSymbol(amount - accountBalanceCents) +
                            "，买入后账户余额会透支"
                    } else {
                        "账户余额不够，先打开「允许透支」或改小金额"
                    },
                    fontSize = TypeScale.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = if (overdraft) Orange else Expense
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                "会记一笔不计入收支统计的「投资买入」：账户余额减少，持仓成本与市值同额增加",
                fontSize = TypeScale.caption,
                color = Muted,
                lineHeight = 16.sp
            )

            Spacer(Modifier.height(18.dp))
            GlassButton(
                text = "确认加仓" + if (amount > 0L) " " + Money.withSymbol(amount) else "",
                onClick = {
                    onConfirm(amount, if (nav > 0.0) nav else holding.netValue, System.currentTimeMillis())
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ---------------- 面板：定投 ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutoInvestSheet(
    vm: AppViewModel,
    holding: Holding,
    ledgerId: Long,
    existing: AutoInvest?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountText by remember {
        mutableStateOf(existing?.let { Money.text(it.amountCents) } ?: "")
    }
    var period by remember { mutableStateOf(existing?.period ?: AutoInvest.PERIOD_MONTHLY) }
    var day by remember {
        mutableStateOf(
            existing?.dayOfPeriod
                ?: if (period == AutoInvest.PERIOD_MONTHLY) 15 else 1
        )
    }
    var overdraft by remember { mutableStateOf(existing?.allowOverdraft ?: true) }

    val amount = Money.parse(amountText) ?: 0L
    val canSave = amount > 0L
    val nextDate = remember(period, day) {
        AutoInvestLogic.firstDate(period, day, LocalDate.now())
    }
    val weekly = period != AutoInvest.PERIOD_MONTHLY

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = CardWhite) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                if (existing == null) "定投" else "修改定投",
                fontSize = TypeScale.title,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "「${holding.name}」到日子自动按当时净值加仓一次，钱从账户未分配款里扣",
                fontSize = TypeScale.caption,
                color = Sub
            )
            if (existing != null && !existing.enabled) {
                Spacer(Modifier.height(6.dp))
                Text("这个计划当前是暂停状态", fontSize = TypeScale.caption, color = Orange)
            }

            Spacer(Modifier.height(16.dp))
            InvestField("每期金额", amountText, { amountText = it }, "如 500.00", numeric = true)

            Spacer(Modifier.height(14.dp))
            Text("定投周期", fontSize = TypeScale.caption, color = Sub, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                AutoInvest.periods.forEach { p ->
                    ModeChip(AutoInvest.periodName(p), period == p, Modifier.weight(1f)) {
                        period = p
                        // 换周期后把日拉回合法范围：周投只到 7，月投落到 15 号这种常见日
                        day = if (p == AutoInvest.PERIOD_MONTHLY) 15 else 1
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                if (weekly) "每周几扣" else "每月几号扣",
                fontSize = TypeScale.caption,
                color = Sub,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            if (weekly) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    (1..5).forEach { d ->
                        ModeChip(AutoInvestLogic.weekName(d), day == d, Modifier.weight(1f)) { day = d }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(1, 5, 10, 15, 20, 25).forEach { d ->
                        ModeChip("$d", day == d, Modifier.weight(1f)) { day = d }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(ContShapes.of(Radius.md))
                    .background(Primary.copy(alpha = 0.08f))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("下次扣款", fontSize = TypeScale.body, color = Sub)
                Spacer(Modifier.weight(1f))
                Text(
                    nextDate.toString() +
                        if (amount > 0L && holding.netValue > 0.0) {
                            " · 约 " + trimNumber(AutoInvestLogic.unitsOf(amount, holding.netValue)) + " 份"
                        } else "",
                    fontSize = TypeScale.sub,
                    fontWeight = FontWeight.Bold,
                    color = Primary
                )
            }

            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("允许透支", fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, color = Ink)
                    Text(
                        "账户里钱不够也照常扣，未分配变成负数；关掉则余额不足时跳过这一期",
                        fontSize = TypeScale.caption,
                        color = Muted,
                        lineHeight = 16.sp
                    )
                }
                ToggleSwitch(checked = overdraft, onChange = { overdraft = it })
            }

            Spacer(Modifier.height(8.dp))
            Text(
                if (holding.netValue > 0.0) {
                    "每期按持仓当前净值 " + trimNumber(holding.netValue) + " 折算份额；" +
                        "每笔都记不计入统计的「投资买入」。打开 App 时补跑错过的期数。"
                } else {
                    "这只持仓还没填净值，定投扣款时只加成本与市值、不加份额；先去「更新净值」填一个更准。"
                },
                fontSize = TypeScale.caption,
                color = if (holding.netValue > 0.0) Muted else Orange,
                lineHeight = 16.sp
            )

            Spacer(Modifier.height(18.dp))
            GlassButton(
                text = if (existing == null) "开启定投" else "保存修改",
                onClick = {
                    vm.saveAutoInvest(
                        existing = existing,
                        ledgerId = ledgerId,
                        holdingId = holding.id,
                        amountCents = amount,
                        period = period,
                        dayOfPeriod = day,
                        allowOverdraft = overdraft
                    )
                    onDismiss()
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth()
            )

            if (existing != null) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = if (existing.enabled) "暂停" else "恢复",
                        onClick = {
                            vm.toggleAutoInvest(existing, !existing.enabled)
                            onDismiss()
                        },
                        primary = false,
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = "终止",
                        onClick = {
                            vm.removeAutoInvest(existing)
                            onDismiss()
                        },
                        primary = false,
                        accentOverride = Expense,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * 改一条子账户流水（v2.79.0）。
 *
 * 用户原话：「要允许像修改账单一样修改理财的流水」。所以点任意一行都能进来改：
 * 金额 / 净值 / 份额 / 市值 / 日期 / 备注，按类型只显示有意义的那几项 ——
 * 改「加仓金额」就不该让你顺手把份额也填一遍，份额由金额 ÷ 净值自己算。
 *
 * 保存后 Repository 会删掉这条流水写的账单、按新数值重写，再从建仓开始重放整只子账户，
 * 所以「改完账面还是对的」。建仓那条不能删（删了这只产品就没有起点了）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogEditSheet(
    log: HoldingLog,
    onDismiss: () -> Unit,
    onSave: (
        amountCents: Long,
        netValue: Double,
        unitsAfter: Double,
        valueCents: Long,
        costCents: Long,
        dateMillis: Long,
        note: String
    ) -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val t = log.type
    val isCreate = t == HoldingLog.TYPE_CREATE
    val isQuote = t == HoldingLog.TYPE_QUOTE
    val showAmount = t == HoldingLog.TYPE_ADD || t == HoldingLog.TYPE_AUTO ||
        t == HoldingLog.TYPE_SELL || t == HoldingLog.TYPE_DIVIDEND || t == HoldingLog.TYPE_REINVEST
    val showNav = t == HoldingLog.TYPE_ADD || t == HoldingLog.TYPE_AUTO ||
        t == HoldingLog.TYPE_REINVEST || isQuote
    val showUnits = isQuote || isCreate
    val showValue = isQuote || isCreate
    val showCost = isCreate

    var amountText by remember(log) {
        mutableStateOf(if (log.amountCents > 0L) Money.text(log.amountCents) else "")
    }
    var navText by remember(log) {
        mutableStateOf(if (log.netValue > 0.0) trimNumber(log.netValue) else "")
    }
    var unitsText by remember(log) {
        mutableStateOf(if (log.unitsAfter != 0.0) trimNumber(log.unitsAfter) else "")
    }
    var valueText by remember(log) {
        mutableStateOf(if (log.valueAfter > 0L) Money.text(log.valueAfter) else "")
    }
    var costText by remember(log) {
        mutableStateOf(if (log.costAfter > 0L) Money.text(log.costAfter) else "")
    }
    var note by remember(log) { mutableStateOf(log.note) }
    var date by remember(log) { mutableStateOf(DateFmt.dateOf(log.dateMillis)) }

    val amountCents = Money.parse(amountText) ?: 0L
    val valueCents = Money.parse(valueText) ?: 0L
    val costCents = Money.parse(costText) ?: 0L
    val canSave = if (showAmount) amountCents > 0L else true

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardWhite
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
                "改这条流水 · " + HoldingLog.typeName(t),
                fontSize = TypeScale.title,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    isCreate -> "建仓是这只子账户的起点：成本、份额、市值都从这里出发，后面的流水在它之上重算。"
                    isQuote -> "改净值 / 市值只影响这只子账户的账面，不动账户现金，也不会生成收支账单。"
                    t == HoldingLog.TYPE_SELL -> "改到账金额会重算这笔卖出落袋多少：本金回流 + 收益 / 亏损两笔账单都会跟着改。"
                    else -> "改金额会同步改它写的那笔账单，这只子账户的份额与成本会从建仓开始重算。"
                },
                fontSize = TypeScale.caption,
                color = Sub,
                lineHeight = 17.sp
            )

            Spacer(Modifier.height(14.dp))
            if (showAmount) {
                InvestField(
                    when (t) {
                        HoldingLog.TYPE_SELL -> "到账金额"
                        HoldingLog.TYPE_DIVIDEND, HoldingLog.TYPE_REINVEST -> "分红金额"
                        HoldingLog.TYPE_AUTO -> "每期扣款"
                        else -> "加仓金额"
                    },
                    amountText, { amountText = it }, "0.00", numeric = true
                )
                Spacer(Modifier.height(10.dp))
            }
            if (showCost) {
                InvestField("建仓成本", costText, { costText = it }, "0.00", numeric = true)
                Spacer(Modifier.height(10.dp))
            }
            if (showNav) {
                InvestField("当时净值", navText, { navText = it }, "选填，如 1.2340", numeric = true)
                Spacer(Modifier.height(10.dp))
            }
            if (showUnits) {
                InvestField("操作后份额", unitsText, { unitsText = it }, "选填", numeric = true)
                Spacer(Modifier.height(10.dp))
            }
            if (showValue) {
                InvestField("操作后市值", valueText, { valueText = it }, "选填", numeric = true)
                Spacer(Modifier.height(10.dp))
            }
            DatePickRow("日期", date) { date = it }
            Spacer(Modifier.height(10.dp))
            InvestField("备注", note, { note = it }, "选填")

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!isCreate) {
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
                    text = "保存修改",
                    onClick = {
                        onSave(
                            if (showAmount) amountCents else log.amountCents,
                            navText.toDoubleOrNull() ?: 0.0,
                            unitsText.toDoubleOrNull() ?: log.unitsAfter,
                            if (showValue) valueCents else log.valueAfter,
                            if (showCost) costCents else log.costAfter,
                            DateFmt.toMillis(date),
                            note.trim()
                        )
                    },
                    enabled = canSave,
                    modifier = Modifier.weight(if (isCreate) 1f else 1.4f)
                )
            }
        }
    }
}
