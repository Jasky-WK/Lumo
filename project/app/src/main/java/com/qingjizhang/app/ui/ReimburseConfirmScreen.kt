package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.ReimburseLogic
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.submitReimburse
import java.time.LocalDate
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 确认报销（v2.69.0）。
 *
 * 两种填法：
 * - **全额**：每条按可报额度报满，最常用，一屏看完直接提交；
 * - **部分**：逐条改金额（默认仍是满额，只把没报够的改小），
 *   顶部还能填一个总数按比例摊到各条 —— 公司只批一部分时不用一条条算。
 *
 * 到账账户默认取选中账单的原账户（都是同一个时），否则退到第一个账户，用户可改。
 */
@Composable
internal fun ReimburseConfirmScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit
) {
    val draft by vm.reimburseDraft.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val accountTypes by vm.accountTypes.collectAsStateWithLifecycle()
    val balances by vm.balances.collectAsStateWithLifecycle()

    val catById = remember(categories) { categories.associateBy { it.id } }
    val balanceOf = remember(balances) { balances.associate { it.account.id to it.balanceCents } }

    // 草稿里的账单：只保留「还活着、还是支出、还有额度」的那些
    val picked = remember(draft, txns) {
        draft.mapNotNull { id -> txns.firstOrNull { it.id == id } }
            .filter { it.type == TxnType.EXPENSE && Repository.reimburseableCents(it) > 0L }
            .sortedBy { it.dateMillis }
    }
    val rooms = remember(picked) { picked.associate { it.id to Repository.reimburseableCents(it) } }
    val roomSum = rooms.values.sum()

    val today = remember { LocalDate.now() }
    var mode by rememberSaveable { mutableStateOf(0) }   // 0 全额 / 1 部分
    var title by rememberSaveable { mutableStateOf("") }
    var shareInput by remember { mutableStateOf("") }
    var dateMillis by rememberSaveable { mutableStateOf(DateFmt.toMillis(today)) }
    var pickingAccount by remember { mutableStateOf(false) }

    val amounts = remember { mutableStateMapOf<Long, String>() }
    val defaultAccountId = remember(picked, accounts) {
        val used = picked.map { it.accountId }.distinct()
        if (used.size == 1 && used.first() != 0L) used.first()
        else accounts.firstOrNull()?.id ?: 0L
    }
    var accountId by rememberSaveable { mutableStateOf(0L) }
    LaunchedEffect(defaultAccountId) { if (accountId == 0L) accountId = defaultAccountId }

    // 切到「部分」时把每条预填成满额 —— 用户只需要改小的那几个
    LaunchedEffect(mode) {
        if (mode == 1) {
            picked.forEach { t ->
                if (amounts[t.id] == null) amounts[t.id] = Money.text(rooms[t.id] ?: 0L)
            }
        }
    }

    fun amountOf(id: Long): Long {
        val room = rooms[id] ?: 0L
        if (mode == 0) return room
        return (Money.parse(amounts[id] ?: "") ?: 0L).coerceIn(0L, room)
    }

    val total = picked.sumOf { amountOf(it.id) }

    if (picked.isEmpty()) {
        // 草稿失效（例如账单刚被删 / 已经报满），给一条回退路径而不是白屏
        GlassPageScaffold(title = "确认报销", onBack = onBack) { top ->
            Box(Modifier.fillMaxSize().padding(top = top).padding(horizontal = 14.dp)) {
                CardBox {
                    InlineEmpty(
                        icon = Icons.Rounded.Receipt,
                        title = "这批账单没有可报金额了",
                        hint = "可能已经被报过或者已经删除，回上一页重新选"
                    )
                }
            }
        }
        return
    }

    if (pickingAccount) {
        AccountPickerDialog(
            show = true,
            accounts = accounts,
            typeList = accountTypes,
            selectedId = accountId,
            balanceOf = balanceOf,
            onDismiss = { pickingAccount = false },
            onPick = { accountId = it.id; pickingAccount = false }
        )
    }

    val accountName = accounts.firstOrNull { it.id == accountId }?.name ?: "选择账户"
    val dateText = DateFmt.isoDate(dateMillis)
    val ctx = LocalContext.current

    GlassPageScaffold(title = "确认报销", onBack = onBack) { top ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .imePadding(),
                contentPadding = PaddingValues(top = top, bottom = 104.dp)
            ) {
                item {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        CardBox {
                            Column(Modifier.padding(16.dp)) {
                                Text("本次报销", fontSize = TypeScale.caption, color = Sub)
                                Spacer(Modifier.height(5.dp))
                                Row(verticalAlignment = Alignment.Bottom) {
                                    AmountText(total, color = Income, fontSize = TypeScale.hero)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "${picked.size} 笔账单 · 可报上限 ¥${Money.text(roomSum)}",
                                        fontSize = TypeScale.caption,
                                        color = Muted,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Box(Modifier.padding(horizontal = 14.dp)) {
                        SegTabs(
                            items = listOf("全额报销", "部分报销"),
                            selectedIndex = mode,
                            onSelect = { mode = it }
                        )
                    }
                }

                if (mode == 1) {
                    item {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            CardBox {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("按比例分摊", fontSize = TypeScale.body, color = Ink, fontWeight = FontWeight.Medium)
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            "填一个总数，按各条的可报额度摊开",
                                            fontSize = TypeScale.caption,
                                            color = Muted
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("¥", fontSize = TypeScale.sub, color = Sub)
                                        TextField(
                                            value = shareInput,
                                            onValueChange = { shareInput = it.filter { c -> c.isDigit() || c == '.' } },
                                            singleLine = true,
                                            placeholder = { Text("0.00", fontSize = TypeScale.sub, color = Muted) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            colors = TextFieldDefaults.colors(
                                                focusedContainerColor = Color.Transparent,
                                                unfocusedContainerColor = Color.Transparent,
                                                focusedIndicatorColor = Color.Transparent,
                                                unfocusedIndicatorColor = Color.Transparent
                                            ),
                                            textStyle = androidx.compose.ui.text.TextStyle(
                                                fontSize = TypeScale.sub,
                                                color = Ink,
                                                textAlign = TextAlign.End
                                            ),
                                            modifier = Modifier.width(76.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Box(
                                        Modifier
                                            .clip(ContShapes.of(Radius.sm))
                                            .background(PrimaryBg)
                                            .pressable(
                                                onClick = {
                                                    val t = Money.parse(shareInput) ?: 0L
                                                    val list = ReimburseLogic.allocate(t, picked.map { rooms[it.id] ?: 0L })
                                                    picked.forEachIndexed { i, txn ->
                                                        amounts[txn.id] = Money.text(list[i])
                                                    }
                                                    shareInput = ""
                                                },
                                                shape = ContShapes.of(Radius.sm),
                                                scale = false,
                                                ripple = false
                                            )
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("摊开", fontSize = TypeScale.caption, fontWeight = FontWeight.Bold, color = Primary)
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SectionTitle(
                        "报销的账单",
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
                    )
                }

                item {
                    Box(Modifier.padding(horizontal = 14.dp)) {
                        CardBox {
                            picked.forEachIndexed { i, t ->
                                if (i > 0) RowDivider(Modifier.padding(start = 56.dp))
                                ConfirmRow(
                                    txn = t,
                                    cat = catById[t.categoryId],
                                    catById = catById,
                                    room = rooms[t.id] ?: 0L,
                                    mode = mode,
                                    text = amounts[t.id] ?: Money.text(rooms[t.id] ?: 0L),
                                    onTextChange = { amounts[t.id] = it },
                                    amountCents = amountOf(t.id)
                                )
                            }
                        }
                    }
                }

                item {
                    SectionTitle(
                        "报销信息",
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                    )
                }

                item {
                    Box(Modifier.padding(horizontal = 14.dp)) {
                        CardBox {
                            InfoRow(label = "事由") {
                                TextField(
                                    value = title,
                                    onValueChange = { title = it },
                                    singleLine = true,
                                    placeholder = { Text("比如 3 月差旅、医保报销", fontSize = TypeScale.body, color = Muted) },
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent
                                    ),
                                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = TypeScale.body, color = Ink),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            RowDivider(Modifier.padding(start = 14.dp))
                            InfoRow(label = "到账账户") {
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .pressable(
                                            onClick = { pickingAccount = true },
                                            shape = ContShapes.of(0.dp),
                                            scale = false,
                                            ripple = false
                                        )
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        accountName,
                                        fontSize = TypeScale.body,
                                        color = if (accountId == 0L) Muted else Ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("›", fontSize = TypeScale.title, color = Chevron)
                                }
                            }
                            RowDivider(Modifier.padding(start = 14.dp))
                            InfoRow(label = "到账日期") {
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .pressable(
                                            onClick = {
                                                val d = DateFmt.dateOf(dateMillis)
                                                android.app.DatePickerDialog(
                                                    ctx,
                                                    { _, y, m, day ->
                                                        dateMillis = DateFmt.toMillis(LocalDate.of(y, m + 1, day))
                                                    },
                                                    d.year,
                                                    d.monthValue - 1,
                                                    d.dayOfMonth
                                                ).show()
                                            },
                                            shape = ContShapes.of(0.dp),
                                            scale = false,
                                            ripple = false
                                        )
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(dateText, fontSize = TypeScale.body, color = Ink, modifier = Modifier.weight(1f))
                                    Text("›", fontSize = TypeScale.title, color = Chevron)
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        "确认后会生成一笔「报销款」收入记到上面这个账户，原始支出不变。" +
                            "撤销报销单时这笔收入会一起删掉。",
                        fontSize = TypeScale.caption,
                        color = Muted,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                    )
                }
            }

            // 吸底确认条
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                CardBox {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("合计报销", fontSize = TypeScale.caption, color = Sub)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "¥" + Money.text(total),
                                fontSize = TypeScale.title,
                                fontWeight = FontWeight.Bold,
                                color = Ink
                            )
                        }
                        GlassButton(
                            text = "确认报销",
                            onClick = {
                                val items = picked.map { it.id to amountOf(it.id) }
                                    .filter { it.second > 0L }
                                vm.submitReimburse(
                                    title = title,
                                    accountId = accountId,
                                    dateMillis = dateMillis,
                                    items = items
                                ) { onDone() }
                            },
                            enabled = total > 0L && accountId != 0L,
                            modifier = Modifier.width(140.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmRow(
    txn: Txn,
    cat: Category?,
    catById: Map<Long, Category>,
    room: Long,
    mode: Int,
    text: String,
    onTextChange: (String) -> Unit,
    amountCents: Long
) {
    val catColor = categoryColor(cat)
    val icon = categoryIcon(cat) ?: Icons.Rounded.Receipt
    val title = txn.note.ifBlank { catTitleName(cat, catById) ?: "支出" }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon, catColor, size = 32.dp, iconSize = 16.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Medium,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                DateFmt.isoDate(txn.dateMillis) + " · 可报 ¥" + Money.text(room),
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        if (mode == 0) {
            Text(
                "¥" + Money.text(amountCents),
                fontSize = TypeScale.sub,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("¥", fontSize = TypeScale.caption, color = Sub)
                TextField(
                    value = text,
                    onValueChange = { v -> onTextChange(v.filter { c -> c.isDigit() || c == '.' }) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontSize = TypeScale.sub,
                        color = Ink,
                        textAlign = TextAlign.End
                    ),
                    modifier = Modifier.width(78.dp)
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = TypeScale.body, color = Sub, modifier = Modifier.width(80.dp))
        content()
    }
}
