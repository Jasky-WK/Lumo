package com.qingjizhang.app.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.*
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.SEARCH_LIMIT
import com.qingjizhang.app.vm.SearchHit
import com.qingjizhang.app.vm.SearchFilter
import com.qingjizhang.app.vm.buildHits
import com.qingjizhang.app.vm.clearSearchFilter
import com.qingjizhang.app.vm.deleteTxn
import com.qingjizhang.app.vm.openTxnList
import com.qingjizhang.app.vm.setSearchFilter
import com.qingjizhang.app.vm.setSearchQuery
import com.qingjizhang.app.vm.tagUsage

/**
 * 首页右上角搜索：按金额 / 备注 / 类型 / 分类 / 账户搜已记的账。
 * 结果会标出命中原因（匹配金额、匹配备注…）。
 */
@Composable
fun SearchScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenTxn: (Long) -> Unit
) {
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    // v2.10.0：关键词 + 组合筛选取交集（筛选没开时 searchFiltered 只有关键词这一层）
    val filtered by vm.searchFiltered.collectAsStateWithLifecycle()
    val filter by vm.searchFilter.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf(query) }
    var filterOpen by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    var pendingDelete by remember { mutableStateOf<Txn?>(null) }
    var editing by remember { mutableStateOf<Txn?>(null) }
    // N28：长按搜索结果进入多选
    val multi = remember { TxnMultiSelectState() }
    // F20：左滑展开项由页面托管，滚动列表时自动收起
    val scrollState = rememberScrollState()
    val swipe = rememberSwipeOpenState(scrollState.isScrollInProgress)

    val catById = remember(categories) { categories.associateBy { it.id } }
    val accById = remember(accounts) { accounts.associateBy { it.id } }
    // N38：标签名（txnId -> 标签），搜索结果副标题里展示
    val tagMap by vm.txnTagMap.collectAsStateWithLifecycle()
    // N54：标签搜索——命中的标签单独列出来，点进去看该标签下的全部账单
    val tags by vm.tags.collectAsStateWithLifecycle()
    val tagHits = remember(input, tags) {
        if (input.isBlank()) emptyList()
        else tags.filter { it.name.contains(input.trim(), ignoreCase = true) }
    }

    // N60 + v2.10.0：SQL 已按关键词收窄、筛选再叠一层，这里只补「命中原因」（纯内存）
    val hits: List<SearchHit> = remember(filtered, input, filter.active) {
        when {
            input.isNotBlank() -> vm.buildHits(filtered, input)
            // 只开筛选、没输关键词：结果照常列出来，命中原因统一标「筛选」
            filter.active -> filtered.map { SearchHit(it, listOf("筛选")) }
            else -> emptyList()
        }
    }

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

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

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
    ) {
        BackTopBar("搜索", onBack)
        Column(Modifier.padding(horizontal = 14.dp)) {

            // 搜索框
            Surface(
                // v2.11.5：搜索框是输入区，回实心——透光时背后的文字会干扰阅读
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Radius.lg),
                color = CardWhite,
                shadowElevation = 2.dp
            ) {
                Row(
                    Modifier.padding(horizontal = 13.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Sub, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(9.dp))
                    TextField(
                        value = input,
                        onValueChange = {
                            input = it
                            vm.setSearchQuery(it)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focus),
                        singleLine = true,
                        placeholder = {
                            Text("金额 / 备注 / 分类 / 账户 / 类型", fontSize = TypeScale.body, color = Muted)
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = Ink,
                            unfocusedTextColor = Ink,
                            cursorColor = Primary
                        ),
                        textStyle = TextStyle(fontSize = TypeScale.body)
                    )
                    if (input.isNotEmpty()) {
                        IconAction(Icons.Rounded.Close, {
                            input = ""
                            vm.setSearchQuery("")
                        }, tint = Sub, size = 17.dp)
                    }
                }
            }

            // v2.10.0：筛选入口（时间 / 账户 / 分类 / 金额区间），展开后原地筛选
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(Radius.lg),
                    color = if (filter.active) PrimaryBg else FieldBg,
                    modifier = Modifier.clickable { filterOpen = !filterOpen }
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Tune, null,
                            tint = if (filter.active) Primary else Sub,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (filter.badgeCount > 0) "筛选 · ${filter.badgeCount}" else "筛选",
                            fontSize = TypeScale.sub,
                            fontWeight = FontWeight.SemiBold,
                            color = if (filter.active) Primary else Sub2
                        )
                        Icon(
                            if (filterOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            null,
                            tint = if (filter.active) Primary else Sub,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (filter.active) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "清除筛选",
                        fontSize = TypeScale.sub,
                        color = Sub,
                        modifier = Modifier
                            .clip(RoundedCornerShape(Radius.md))
                            .clickable {
                                vm.clearSearchFilter()
                                filterOpen = false
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
            if (filterOpen) {
                Spacer(Modifier.height(8.dp))
                SearchFilterPanel(
                    filter = filter,
                    accounts = accounts,
                    categories = categories,
                    onChange = { vm.setSearchFilter(it) }
                )
            }

            // 关键词建议
            FlowRowChips(
                items = listOf("88", "晚餐", "打车", "牙膏", "支出", "收入", "互转", "借贷", "支付宝", "漏款"),
                onPick = {
                    input = it
                    vm.setSearchQuery(it)
                }
            )

            Spacer(Modifier.height(14.dp))

            // N54：命中的标签
            if (tagHits.isNotEmpty()) {
                Text("标签", fontSize = TypeScale.sub, color = Sub)
                Spacer(Modifier.height(6.dp))
                CardBox {
                    Column {
                        tagHits.forEachIndexed { i, t ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        vm.openTxnList(TxnListSpecs.tag(t.name))
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconBadge(Icons.Rounded.Label, Teal, size = 32.dp, iconSize = 16.dp)
                                Spacer(Modifier.width(11.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t.name, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(3.dp))
                                    Text("${vm.tagUsage(t)} 笔账单", fontSize = TypeScale.caption, color = Sub)
                                }
                                Text("查看 ›", fontSize = TypeScale.sub, color = Primary)
                            }
                            if (i != tagHits.lastIndex) RowDivider()
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (input.isBlank() && !filter.active) {
                CardBox {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = Chevron, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("输入金额、备注、分类、账户或类型", fontSize = TypeScale.body, color = Sub2)
                        Spacer(Modifier.height(6.dp))
                        Text("例如：88 / 晚餐 / 牙膏 / 支出 / 支付宝", fontSize = TypeScale.sub, color = Sub)
                    }
                }
            } else if (hits.isEmpty() && tagHits.isEmpty()) {
                CardBox {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.SearchOff, null, tint = Chevron, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("没有找到符合条件的账单", fontSize = TypeScale.body, color = Sub2)
                        Spacer(Modifier.height(6.dp))
                        Text("换个关键词试试", fontSize = TypeScale.sub, color = Sub)
                    }
                }
            } else {
                val net = hits.sumOf { it.txn.let { t -> displayAmount(t) } }
                CardBox {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // v2.26.0：结果封顶 400（SQL + 内存两条路都封）。
                        // 搜索页是 verticalScroll 不是 LazyColumn，不封顶的话几千行会一次性建出来。
                        if (hits.size >= SEARCH_LIMIT) {
                            Text(
                                "前 $SEARCH_LIMIT 笔 · 加关键词缩小范围",
                                fontSize = TypeScale.sub,
                                color = Sub
                            )
                        } else {
                            Text("找到 ", fontSize = TypeScale.sub, color = Sub)
                            Text("${hits.size}", fontSize = TypeScale.body, fontWeight = FontWeight.Bold, color = Ink)
                            Text(" 笔", fontSize = TypeScale.sub, color = Sub)
                        }
                        Spacer(Modifier.weight(1f))
                        Text("净额 ", fontSize = TypeScale.sub, color = Sub)
                        AmountText(
                            net,
                            fontSize = TypeScale.body,
                            color = if (net < 0) Expense else Primary
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                // 命中结果的分组排序只在结果变化时算一次（N16）
                val byDay = remember(hits) {
                    hits.groupBy { DateFmt.dateOf(it.txn.dateMillis) }
                        .toList()
                        .sortedByDescending { it.first }
                }
                byDay.forEach { (day, list) ->
                    DayHeader(day, list.map { it.txn })
                    list.forEach { hit ->
                        Box(Modifier.padding(bottom = 6.dp)) {
                            TxnSelectableRow(
                                state = multi,
                                id = hit.txn.id,
                                onTap = { onOpenTxn(hit.txn.id) },
                                onLongPress = { multi.start(hit.txn.id) },
                                onEdit = { editing = hit.txn },
                                onDelete = { pendingDelete = hit.txn },
                                swipeState = swipe
                            ) {
                                TxnRowContent(
                                    title = txnTitle(hit.txn, catById),
                                    subtitle = DateFmt.friendly(hit.txn.dateMillis) +
                                        " · " + accountLabel(accById, hit.txn.accountId) +
                                        Repository.tagTrail(tagMap[hit.txn.id].orEmpty())
                                            .let { if (it.isEmpty()) "" else " · $it" } +
                                        " · 匹配" + hit.reasons.joinToString("、"),
                                    amountCents = displayAmount(hit.txn),
                                    amountColor = amountColor(hit.txn),
                                    bottomRight = txnBottomRight(hit.txn, accById),
                                    tag = txnTag(hit.txn),
                                    badge = { TxnBadge(hit.txn, catById) }
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(if (multi.active) 190.dp else 30.dp))
        }
    }
        // N28：多选操作栏 + 批量弹窗（未进入多选时不渲染）
        TxnBatchHost(
            vm = vm,
            state = multi,
            allTxns = hits.map { it.txn },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowChips(items: List<String>, onPick: (String) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { k ->
            Surface(
                shape = RoundedCornerShape(Radius.md),
                color = FieldBg,
                modifier = Modifier.clickable { onPick(k) }
            ) {
                Text(
                    k,
                    fontSize = TypeScale.sub,
                    color = Sub2,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                )
            }
        }
    }
}

/**
 * v2.10.0：搜索的组合筛选面板。
 *
 * 四组条件：时间档位、账户、一级分类（选一级连它的二级一起命中）、金额区间。
 * 每组都有「不限/全部」，不选就是不过滤；现金额按「实际金额」比较，与列表显示一致。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchFilterPanel(
    filter: SearchFilter,
    accounts: List<Account>,
    categories: List<Category>,
    onChange: (SearchFilter) -> Unit
) {
    val timeOptions = listOf(0 to "不限", 1 to "本月", 2 to "上月", 3 to "近三月", 4 to "今年")
    val topCats = remember(categories) { categories.filter { it.parentId == 0L } }

    CardBox(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            FilterGroup(
                title = "时间",
                labels = timeOptions.map { it.second },
                selected = timeOptions.indexOfFirst { it.first == filter.timeKind }
            ) { i -> onChange(filter.copy(timeKind = timeOptions[i].first)) }

            FilterGroup(
                title = "账户",
                labels = listOf("全部") + accounts.map { it.name },
                selected = accounts.indexOfFirst { it.id == filter.accountId } + 1
            ) { i -> onChange(filter.copy(accountId = if (i == 0) 0L else accounts[i - 1].id)) }

            if (topCats.isNotEmpty()) {
                FilterGroup(
                    title = "分类",
                    labels = listOf("全部") + topCats.map { it.name },
                    selected = topCats.indexOfFirst { it.id == filter.categoryId } + 1
                ) { i -> onChange(filter.copy(categoryId = if (i == 0) 0L else topCats[i - 1].id)) }
            }

            Text("金额", fontSize = TypeScale.caption, color = Sub)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AmountBound("最低", filter.minCents) { onChange(filter.copy(minCents = it)) }
                Text("—", fontSize = TypeScale.body, color = Chevron, modifier = Modifier.padding(horizontal = 8.dp))
                AmountBound("最高", filter.maxCents) { onChange(filter.copy(maxCents = it)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(
    title: String,
    labels: List<String>,
    selected: Int,
    onPick: (Int) -> Unit
) {
    if (labels.isEmpty()) return
    Text(title, fontSize = TypeScale.caption, color = Sub)
    Spacer(Modifier.height(6.dp))
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Surface(
                shape = RoundedCornerShape(Radius.md),
                color = if (on) PrimaryBg else FieldBg,
                modifier = Modifier.clickable { onPick(i) }
            ) {
                Text(
                    label,
                    fontSize = TypeScale.sub,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) Primary else Sub2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

/** 金额区间的一个端点输入框：只收数字与小数点，空串 / 非法输入按 0（不限）处理 */
@Composable
private fun AmountBound(label: String, cents: Long, onChange: (Long) -> Unit) {
    var text by remember {
        mutableStateOf(if (cents > 0) Money.text(cents).replace(",", "") else "")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = TypeScale.sub, color = Sub2)
        Spacer(Modifier.width(6.dp))
        Surface(shape = RoundedCornerShape(Radius.sm), color = FieldBg) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("¥", fontSize = TypeScale.sub, color = Sub)
                TextField(
                    value = text,
                    onValueChange = { s ->
                        val clean = s.filter { it.isDigit() || it == '.' }.take(12)
                        text = clean
                        onChange(Money.parse(clean) ?: 0L)
                    },
                    modifier = Modifier.width(78.dp),
                    singleLine = true,
                    placeholder = { Text("不限", fontSize = TypeScale.sub, color = Muted) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = Ink,
                        unfocusedTextColor = Ink,
                        cursorColor = Primary
                    ),
                    textStyle = TextStyle(fontSize = TypeScale.sub)
                )
            }
        }
    }
}
