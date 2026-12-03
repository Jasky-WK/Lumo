package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.Reimburse
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.clearReimburseDraft
import com.qingjizhang.app.vm.deleteReimbursement
import com.qingjizhang.app.vm.toggleReimburseDraft
import java.time.LocalDate
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 报销管理（v2.69.0，v2.70.0 重做列表与筛选）。
 *
 * ## 它跟记一笔里那个「报销 / 退款」不是一回事
 * 记一笔那个是**当场冲减**：金额 100、报销 30，这笔账从一开始就只算 70。
 * 这里是**事后归集**：支出照旧算 100，报销到账再记一笔 30 的收入，
 * 净支出 70。前者适合「下单时就知道能退多少」，后者适合「先垫钱、月底一起交上去」。
 *
 * ## v2.70.0 三处返工
 * 1. **列表不再卡**：以前「待报销」整段是一个 `item {}` + `forEach`，
 *    几百行在第一次组合时全部渲染（LazyColumn 救不了它 —— 它们本来就是同一个 item）。
 *    现在每笔账单是独立的 `items()`，滑到哪组合到哪；卡片改成一行一张，和账单列表同构。
 * 2. **时间段可自选**：本月 / 上月 / 近三月 / 全部 / 自选，自选给起止两个日期。
 * 3. **两个分段共用时间段**：报销记录也按报销日期筛，不然「上个月报了多少」只能翻到底。
 *
 * ## 为什么不做「标记待报销」
 * 那等于给每一笔日常消费加一道「这笔要不要报」的判断题。用户真正想要的是
 * 「打开、按时间或关键词找到那几笔、勾上」—— 时间筛选 + 搜索就够了。
 */
@Composable
internal fun ReimburseScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onOpenTxn: (Long) -> Unit
) {
    val txns by vm.txns.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accById by vm.accountById.collectAsStateWithLifecycle()
    val records by vm.reimbursements.collectAsStateWithLifecycle()
    val recordItems by vm.reimburseItems.collectAsStateWithLifecycle()
    val draft by vm.reimburseDraft.collectAsStateWithLifecycle()
    val justDone by vm.reimburseDone.collectAsStateWithLifecycle()

    val today = remember { LocalDate.now() }
    var tab by rememberSaveable { mutableStateOf(0) }
    var range by rememberSaveable { mutableStateOf(0) }
    // 自定义区间：默认落成「本月」。用 rememberSaveable 存毫秒，转屏 / 从确认页返回都还在
    var customFrom by rememberSaveable { mutableStateOf(DateFmt.toMillis(today.withDayOfMonth(1))) }
    var customTo by rememberSaveable { mutableStateOf(DateFmt.toMillis(today)) }
    var query by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<Reimburse?>(null) }
    var deleting by remember { mutableStateOf<Reimburse?>(null) }
    var clearedOnce by rememberSaveable { mutableStateOf(false) }

    // 进页面清一次草稿（上次没提交的勾选不该跟着回来）；
    // 从确认页返回时这个 Composable 会重建，所以用 clearedOnce 记住「已经清过了」，
    // 否则用户改了主意返回上一页，勾选会莫名消失
    LaunchedEffect(Unit) {
        if (!clearedOnce) {
            vm.clearReimburseDraft()
            clearedOnce = true
        }
    }
    // 刚提交成功：直接落到「报销记录」，让用户看见那张新单
    LaunchedEffect(justDone) {
        if (justDone) {
            tab = 1
            vm.consumeReimburseDone()
        }
    }

    val catById = remember(categories) { categories.associateBy { it.id } }
    val txnById = remember(txns) { txns.associateBy { it.id } }
    val itemCount = remember(recordItems) { recordItems.groupingBy { it.reimburseId }.eachCount() }

    val (from, to) = remember(range, today, customFrom, customTo) {
        rangeBounds(range, today, customFrom, customTo)
    }

    // 待报销 = 支出里还有可报额度的那些（已报满 / 没有额度的一律不出现）
    val pending = remember(txns, from, to, query, catById, accById) {
        val q = query.trim()
        txns.asSequence()
            .filter { it.type == TxnType.EXPENSE }
            .filter { it.dateMillis >= from && it.dateMillis < to }
            .mapNotNull { t ->
                val room = Repository.reimburseableCents(t)
                if (room <= 0L) null else t to room
            }
            .filter { (t, room) ->
                q.isEmpty() || matchesQuery(
                    t = t,
                    room = room,
                    catName = catTitleName(catById[t.categoryId], catById).orEmpty(),
                    accountName = accById[t.accountId]?.name.orEmpty(),
                    q = q
                )
            }
            .sortedByDescending { it.first.dateMillis }
            .toList()
    }

    // v2.71.0：撞了「待报销」标记的排最前面 —— 那是用户在记账当时主动认定
    // 「这笔要交上去」的，回头找它们时不该还要在几百笔里翻。
    // 其余可报销账单按原顺序垫在后面，两组内部都是日期倒序。
    val markedPending = remember(pending) { pending.filter { it.first.reimburseMarked } }
    val otherPending = remember(pending) { pending.filterNot { it.first.reimburseMarked } }

    // 报销记录也吃同一条时间段：按**报销日期**筛，不是原账单日期
    val shownRecords = remember(records, from, to) {
        records.filter { it.dateMillis >= from && it.dateMillis < to }
    }

    // 汇总：本月已报 / 累计已报 —— 这两个数字**不吃**筛选，是全量口径
    val monthStart = remember(today) { DateFmt.monthRange(today).first }
    val monthEnd = remember(today) { DateFmt.monthRange(today).second }
    val monthReported = records.filter { it.dateMillis >= monthStart && it.dateMillis < monthEnd }
        .sumOf { it.amountCents }
    val totalReported = records.sumOf { it.amountCents }
    val pendingSum = pending.sumOf { it.second }

    if (deleting != null) {
        val r = deleting!!
        ConfirmDialog(
            title = "撤销这笔报销？",
            text = "报销单和那笔 ¥${Money.text(r.amountCents)} 的报销款收入会一起删掉，" +
                "相关账单回到「待报销」。原始支出从头到尾没有动过。",
            confirmText = "撤销",
            danger = true,
            onConfirm = {
                vm.deleteReimbursement(r)
                deleting = null
                detail = null
            },
            onDismiss = { deleting = null }
        )
    }

    detail?.let { r ->
        ReimburseDetailDialog(
            reimburse = r,
            items = recordItems.filter { it.reimburseId == r.id },
            txns = txns,
            catById = catById,
            accountName = accById[r.accountId]?.let { accountLabel(it, it.deletedAt > 0) }.orEmpty(),
            onOpenTxn = { id -> detail = null; onOpenTxn(id) },
            onDelete = { deleting = r },
            onDismiss = { detail = null }
        )
    }

    GlassPageScaffold(title = "报销管理", onBack = onBack) { top ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = top, bottom = if (draft.isEmpty()) 24.dp else 104.dp)
            ) {
                item { SummaryCard(monthReported = monthReported, totalReported = totalReported, count = records.size) }

                item {
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.padding(horizontal = 14.dp)) {
                        SegTabs(
                            items = listOf("待报销", "报销记录"),
                            selectedIndex = tab,
                            onSelect = { tab = it }
                        )
                    }
                }

                // 时间段两个分段共用：待报销筛账单日期，报销记录筛报销日期
                item {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.padding(horizontal = 14.dp)) {
                        RangeBar(range = range, onSelect = { range = it })
                    }
                }
                if (range == 4) {
                    item {
                        Spacer(Modifier.height(8.dp))
                        CustomRangeRow(
                            fromMillis = customFrom,
                            toMillis = customTo,
                            onChange = { a, b ->
                                customFrom = a
                                customTo = b
                            }
                        )
                    }
                }

                if (tab == 0) {
                    item {
                        Spacer(Modifier.height(10.dp))
                        SearchField(query = query, onChange = { query = it })
                    }
                    item {
                        SectionTitle(
                            if (pending.isEmpty()) "待报销账单" else "待报销账单 · 合计 ¥${Money.text(pendingSum)}",
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                        )
                    }
                    if (pending.isEmpty()) {
                        item {
                            Box(Modifier.padding(horizontal = 14.dp)) {
                                CardBox {
                                    InlineEmpty(
                                        icon = Icons.Rounded.Receipt,
                                        title = if (query.isBlank()) "这个时间段没有可报销的账单"
                                        else "没有匹配的账单",
                                        hint = if (query.isBlank())
                                            "换一个时间段看看；记一笔里填过「报销 / 退款」的金额已经扣掉，不会再出现在这里"
                                        else "试试备注、商家、分类名或者金额"
                                    )
                                }
                            }
                        }
                    } else {
                        // v2.70.0：一行一个 item。以前整段是同一个 item，几百行一次组合完，
                        // 进页面就卡住 —— LazyColumn 对它无效，除非拆成 items()。
                        //
                        // v2.71.0：两组。第一组是记账时按过「待报销」的，第二组是其余可报的。
                        // 每组前一条说明行只在组非空时出现，不占空白。
                        if (markedPending.isNotEmpty()) {
                            item {
                                GroupLabel(
                                    "记过「待报销」的 ${markedPending.size} 笔",
                                    Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp)
                                )
                            }
                            items(markedPending, key = { it.first.id }) { (t, room) ->
                                PendingCard(t, room, catById, accById, t.id in draft) {
                                    vm.toggleReimburseDraft(t.id)
                                }
                            }
                            item {
                                GroupLabel(
                                    "其他可报销账单",
                                    Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
                                )
                            }
                        }
                        items(otherPending, key = { it.first.id }) { (t, room) ->
                            PendingCard(t, room, catById, accById, t.id in draft) {
                                vm.toggleReimburseDraft(t.id)
                            }
                        }
                    }
                } else {
                    item { Spacer(Modifier.height(8.dp)) }
                    if (shownRecords.isEmpty()) {
                        item {
                            Box(Modifier.padding(horizontal = 14.dp)) {
                                CardBox {
                                    InlineEmpty(
                                        icon = Icons.Rounded.Receipt,
                                        title = if (records.isEmpty()) "还没有报销记录" else "这个时间段没有报销记录",
                                        hint = if (records.isEmpty())
                                            "去「待报销」勾几笔账单，报销到账后会在这里留一张单"
                                        else "换个时间段，或者点上面的「全部」"
                                    )
                                }
                            }
                        }
                    } else {
                        items(shownRecords, key = { it.id }) { r ->
                            Box(Modifier.padding(horizontal = 14.dp, vertical = 3.dp)) {
                                CardBox {
                                    RecordRow(
                                        reimburse = r,
                                        count = itemCount[r.id] ?: 0,
                                        accountName = accById[r.accountId]?.let { accountLabel(it, it.deletedAt > 0) }.orEmpty(),
                                        onClick = { detail = r }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (tab == 0 && draft.isNotEmpty()) {
                DraftBar(
                    count = draft.size,
                    // 合计从全量账单算：切了时间段之后，选中项可能已经不在当前列表里，
                    // 用 pending 求和会算出 0，而「去报销」还能把那几笔带过去
                    totalCents = draft.sumOf { id ->
                        txnById[id]?.let { Repository.reimburseableCents(it) } ?: 0L
                    },
                    onCreate = onCreate,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

// ---------------- 汇总卡 ----------------

@Composable
private fun SummaryCard(monthReported: Long, totalReported: Long, count: Int) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
        CardBox {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("本月已报销", fontSize = TypeScale.caption, color = Sub)
                    Spacer(Modifier.height(5.dp))
                    AmountText(monthReported, color = Income, fontSize = TypeScale.page)
                    Spacer(Modifier.height(4.dp))
                    Text("共 $count 张报销单", fontSize = TypeScale.caption, color = Muted)
                }
                Box(Modifier.width(1.dp).height(38.dp).background(Line))
                Column(Modifier.weight(0.8f).padding(start = 16.dp)) {
                    Text("累计已报销", fontSize = TypeScale.caption, color = Sub)
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "¥" + Money.text(totalReported),
                        fontSize = TypeScale.section,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("报销款计入收入", fontSize = TypeScale.caption, color = Muted)
                }
            }
        }
    }
}

// ---------------- 筛选 ----------------

/**
 * 时间段（v2.70.0）：横向五个胶囊改成底栏同款的玻璃分段条 —— 会滑的珠子 + 拖动惯性拉伸。
 *
 * 五项而不是原来的四项：多了「自选」，别再让人只能在本月 / 上月 / 近三月里挑。
 * 单项宽度约 64dp，三字 13sp 正好放得下，所以字号比别处小一档。
 */
@Composable
private fun RangeBar(range: Int, onSelect: (Int) -> Unit) {
    GlassSegBar(
        items = listOf("本月", "上月", "近三月", "全部", "自选"),
        selected = range,
        onSelect = onSelect,
        height = 40.dp,
        fontSize = TypeScale.sub
    )
}

/** 自定义区间：两个可点的日期，各自弹系统日期选择 */
@Composable
private fun CustomRangeRow(fromMillis: Long, toMillis: Long, onChange: (Long, Long) -> Unit) {
    val ctx = LocalContext.current
    fun pick(initial: Long, apply: (Long) -> Unit) {
        val d = DateFmt.dateOf(initial)
        android.app.DatePickerDialog(
            ctx,
            { _, y, m, day -> apply(DateFmt.toMillis(LocalDate.of(y, m + 1, day))) },
            d.year,
            d.monthValue - 1,
            d.dayOfMonth
        ).show()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DateChip(
            text = DateFmt.isoDate(fromMillis),
            modifier = Modifier.weight(1f)
        ) { pick(fromMillis) { onChange(it, toMillis) } }
        Text(
            "至",
            fontSize = TypeScale.caption,
            color = Muted,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        DateChip(
            text = DateFmt.isoDate(toMillis),
            modifier = Modifier.weight(1f)
        ) { pick(toMillis) { onChange(fromMillis, it) } }
    }
}

@Composable
private fun DateChip(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .clip(ContShapes.of(Radius.md))
            .background(FieldBg)
            .pressable(onClick = onClick, shape = ContShapes.of(Radius.md), scale = false, ripple = false)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, fontSize = TypeScale.sub, color = Ink, modifier = Modifier.weight(1f))
        Text("›", fontSize = TypeScale.title, color = Chevron)
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clip(ContShapes.of(Radius.md))
            .background(FieldBg)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = Muted, modifier = Modifier.size(17.dp))
        TextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            placeholder = { Text("搜备注、商家、分类、金额", fontSize = TypeScale.sub, color = Muted) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = TypeScale.sub, color = Ink),
            modifier = Modifier.weight(1f)
        )
        if (query.isNotEmpty()) {
            IconAction(
                icon = Icons.Rounded.Search,
                onClick = { onChange("") },
                tint = Muted,
                size = 16.dp,
                contentDescription = "清空搜索"
            )
        }
    }
}

// ---------------- 列表行 ----------------

/** 待报销列表的一行（卡 + 行内勾选）。抽出来是因为 v2.71 起有两个分组共用它 */
@Composable
private fun PendingCard(
    txn: Txn,
    room: Long,
    catById: Map<Long, Category>,
    accById: Map<Long, Account>,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Box(
        Modifier
            .padding(horizontal = 14.dp)
            .padding(bottom = 5.dp)
    ) {
        CardBox {
            PendingTxnRow(
                txn = txn,
                cat = catById[txn.categoryId],
                catById = catById,
                accountName = accById[txn.accountId]?.let { accountLabel(it, it.deletedAt > 0) }.orEmpty(),
                room = room,
                checked = checked,
                marked = txn.reimburseMarked,
                onToggle = onToggle
            )
        }
    }
}

/** 分组说明行（「记过待报销的 N 笔」/「其他可报销账单」） */
@Composable
private fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = TypeScale.caption,
        fontWeight = FontWeight.SemiBold,
        color = Sub,
        modifier = modifier
    )
}

@Composable
private fun PendingTxnRow(
    txn: Txn,
    cat: Category?,
    catById: Map<Long, Category>,
    accountName: String,
    room: Long,
    checked: Boolean,
    /** v2.71.0：记一笔里按过「待报销」的账单，标题后面挂一颗绿标 */
    marked: Boolean,
    onToggle: () -> Unit
) {
    val catColor = categoryColor(cat)
    val icon = categoryIcon(cat) ?: Icons.Rounded.Receipt
    val title = txn.note.ifBlank { catTitleName(cat, catById) ?: "支出" }
    val sub = buildString {
        append(DateFmt.isoDate(txn.dateMillis))
        if (accountName.isNotBlank()) append(" · ").append(accountName)
        if (txn.reimbursedCents > 0L) append(" · 已报 ¥").append(Money.text(txn.reimbursedCents))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick = onToggle, shape = ContShapes.of(0.dp), scale = false, ripple = false)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (checked) "取消选择" else "选择这笔",
            tint = if (checked) Primary else Chevron,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.width(9.dp))
        IconBadge(icon, catColor, size = 34.dp, iconSize = 17.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // fill = false：标题短的时候别把徽标推到右边去
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (marked) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .clip(ContShapes.of(Radius.xs))
                            .background(Income.copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            "待报销",
                            fontSize = TypeScale.caption,
                            fontWeight = FontWeight.Bold,
                            color = Income,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(sub, fontSize = TypeScale.caption, color = Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            AmountText(room, color = Expense, fontSize = TypeScale.title)
            Spacer(Modifier.height(3.dp))
            Text("可报", fontSize = TypeScale.caption, color = Muted)
        }
    }
}

@Composable
private fun RecordRow(reimburse: Reimburse, count: Int, accountName: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = ContShapes.of(0.dp), scale = false)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(Icons.Rounded.Receipt, Income, size = 36.dp, iconSize = 18.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                reimburse.title.ifBlank { "报销" },
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                buildString {
                    append(DateFmt.isoDate(reimburse.dateMillis))
                    append(" · $count 笔")
                    if (accountName.isNotBlank()) append(" · ").append(accountName)
                },
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "+¥" + Money.text(reimburse.amountCents),
            fontSize = TypeScale.title,
            fontWeight = FontWeight.Bold,
            color = Income
        )
    }
}

// ---------------- 吸底操作条 ----------------

@Composable
private fun DraftBar(count: Int, totalCents: Long, onCreate: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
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
                    Text("已选 $count 笔", fontSize = TypeScale.caption, color = Sub)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "¥" + Money.text(totalCents),
                        fontSize = TypeScale.title,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                }
                GlassButton(
                    text = "去报销",
                    onClick = onCreate,
                    enabled = totalCents > 0L,
                    modifier = Modifier.width(132.dp)
                )
            }
        }
    }
}

// ---------------- 报销单明细 ----------------

@Composable
private fun ReimburseDetailDialog(
    reimburse: Reimburse,
    items: List<com.qingjizhang.app.data.ReimburseItem>,
    txns: List<Txn>,
    catById: Map<Long, Category>,
    accountName: String,
    onOpenTxn: (Long) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val txnById = remember(txns) { txns.associateBy { it.id } }
    // 弹窗里最多摆 6 条，再多就滚动 —— 报销单常见的量是 3~10 笔
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
    AppDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                reimburse.title.ifBlank { "报销明细" },
                fontSize = TypeScale.title,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
        },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "¥" + Money.text(reimburse.amountCents),
                        fontSize = TypeScale.page,
                        fontWeight = FontWeight.Bold,
                        color = Income
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        DateFmt.isoDate(reimburse.dateMillis) +
                            if (accountName.isNotBlank()) " · 到账 $accountName" else "",
                        fontSize = TypeScale.caption,
                        color = Sub
                    )
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    Modifier
                        .heightIn(max = maxH)
                        .verticalScroll(rememberScrollState())
                ) {
                    items.forEachIndexed { i, item ->
                        if (i > 0) RowDivider(Modifier.padding(vertical = 7.dp))
                        DetailLine(
                            item = item,
                            txn = txnById[item.txnId],
                            catById = catById,
                            onClick = { onOpenTxn(item.txnId) }
                        )
                    }
                }
            }
        },
        dismissButton = {
            GlassButton(text = "关闭", onClick = onDismiss, primary = false, modifier = Modifier.width(96.dp))
        },
        confirmButton = {
            GlassButton(
                text = "撤销",
                onClick = onDelete,
                accentOverride = Expense,
                modifier = Modifier.width(96.dp)
            )
        }
    )
}

@Composable
private fun DetailLine(
    item: com.qingjizhang.app.data.ReimburseItem,
    txn: Txn?,
    catById: Map<Long, Category>,
    onClick: () -> Unit
) {
    val cat = txn?.let { catById[it.categoryId] }
    val title = txn?.let {
        it.note.ifBlank { catTitleName(catById[it.categoryId], catById) ?: "支出" }
    } ?: "账单已删除"
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = ContShapes.of(0.dp), scale = false, ripple = false)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = TypeScale.sub, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    append(txn?.let { DateFmt.isoDate(it.dateMillis) } ?: "原账单已不在")
                    append(" · 报 ¥").append(Money.text(item.amountCents))
                    append(" / 额度 ¥").append(Money.text(item.sourceCents))
                },
                fontSize = TypeScale.caption,
                color = Muted
            )
        }
        Text(
            "¥" + Money.text(item.amountCents),
            fontSize = TypeScale.sub,
            fontWeight = FontWeight.SemiBold,
            color = Ink
        )
    }
}

// ---------------- 过滤与区间 ----------------

/**
 * 时间区间：[from, to)
 *
 * 自选第 5 项（index 4）：起点取 `fromMillis` 那一天 0 点、终点取 `toMillis` **次日** 0 点，
 * 这样「11-01 至 11-18」包含 18 号一整天（而不是把它切成 0 点那一刻）。
 * 用户可能先点后面的日期再改前面的，所以两头都取 min/max 兜一下。
 */
internal fun rangeBounds(
    range: Int,
    today: LocalDate,
    fromMillis: Long,
    toMillis: Long
): Pair<Long, Long> = when (range) {
    0 -> DateFmt.monthRange(today)
    1 -> DateFmt.monthRange(today.minusMonths(1))
    2 -> DateFmt.monthRange(today.minusMonths(2).withDayOfMonth(1)).first to
        DateFmt.monthRange(today).second
    4 -> {
        val lo = minOf(fromMillis, toMillis)
        val hi = maxOf(fromMillis, toMillis)
        DateFmt.toMillis(DateFmt.dateOf(lo)) to
            DateFmt.toMillis(DateFmt.dateOf(hi).plusDays(1))
    }
    else -> 0L to Long.MAX_VALUE
}

/**
 * 搜索命中：备注 / 商家 / 对方 / 分类名 / 账户名 / 金额。
 * 多关键词按空格拆开，**每个都要命中**（和搜索页的语义一致）。
 */
private fun matchesQuery(
    t: Txn,
    room: Long,
    catName: String,
    accountName: String,
    q: String
): Boolean {
    val amountText = Money.text(t.amountCents)
    val hay = listOf(
        t.note,
        t.merchant,
        t.counterparty,
        catName,
        accountName,
        amountText,
        Money.text(room)
    ).joinToString("\u0001")
    return q.split(' ', '　')
        .filter { it.isNotBlank() }
        .all { hay.contains(it, ignoreCase = true) }
}

/** 账户显示名（含「已删除」标记），与列表页口径一致 */
private fun accountLabel(account: Account, deleted: Boolean): String =
    if (deleted) "${account.name}（已删除）" else account.name
