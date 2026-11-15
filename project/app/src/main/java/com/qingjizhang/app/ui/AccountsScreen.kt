package com.qingjizhang.app.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.*
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.deleteAccount
import com.qingjizhang.app.vm.toggleHiddenAccounts
import com.qingjizhang.app.vm.txnCountOfAccount
import kotlinx.coroutines.launch

@Composable
fun AccountsScreen(
    vm: AppViewModel,
    onMenu: () -> Unit,
    onOpenAccount: (Long) -> Unit,
    onEditAccount: (Long) -> Unit,
    onAddAccount: () -> Unit,
    onSortAccounts: () -> Unit
) {
    val balances by vm.balances.collectAsStateWithLifecycle()
    val visible by vm.visibleAccounts.collectAsStateWithLifecycle()
    val net by vm.netWorth.collectAsStateWithLifecycle()
    val cardColorInList by vm.cardColorInList.collectAsStateWithLifecycle()
    val showHidden by vm.showHiddenAccounts.collectAsStateWithLifecycle()
    val totalAccounts = vm.accounts.collectAsStateWithLifecycle().value
    // 账户类型（N19）：分组顺序、分组名都跟着当前账本的类型列表走
    val typeList by vm.accountTypes.collectAsStateWithLifecycle()

    // v2.30.0：分组折叠 / 箭头旋转的时长从这里取（跟随「动效」档位）
    val motion = LocalAppMotion.current
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    var deleteTarget by remember { mutableStateOf<Account?>(null) }
    var showTypes by remember { mutableStateOf(false) }

    if (showTypes) {
        AccountTypeManagerSheet(vm) { showTypes = false }
    }

    deleteTarget?.let { acc ->
        // N35：删除前先显示该账户下的账单数量，让用户选「保留账单」还是「删除账单」
        DeleteAccountDialog(
            accountName = acc.name,
            txnCount = vm.txnCountOfAccount(acc),
            onKeepTxns = {
                vm.deleteAccount(acc, keepTxns = true)
                deleteTarget = null
            },
            onDeleteTxns = {
                vm.deleteAccount(acc, keepTxns = false)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }

    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    // F20：左滑展开项由本页列表统一托管 —— 列表一滚动、点别处或别的行滑开，就自动收起
    val swipe = rememberSwipeOpenState(scrollState.isScrollInProgress)

    // 顶栏固定不随内容滚动；长按标题回到顶部
    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = "账户",
            onMenu = onMenu,
            caret = true,
            onTitleLongPress = { scope.launch { scrollState.animateScrollTo(0) } },
            actions = {
                IconAction(Icons.Rounded.Add, onAddAccount)
                // 管理账户类型（N19）：新建 / 重命名 / 删除当前账本的类型
                IconAction(Icons.Rounded.Category, { showTypes = true })
                // 排序入口：打开独立的全屏排序页（F21，避免与本页手势互斥）
                IconAction(Icons.Rounded.FilterList, onSortAccounts)
                // v2.29.0：删掉两个图标 ——
                // ① History：传的是空 lambda，点了什么都不发生，是个死按钮。
                //    账户没有独立的「历史」概念（逐月流水在账户详情里，回收站在设置里），
                //    与其硬塞一个语义不如去掉。
                // ② 调色板：它切的是「卡面颜色是否同步到列表」这个偏好（ui_card_color_in_list），
                //    设置 → 外观里已经有同一项，顶栏这份纯属重复，而且图标完全看不出这层意思。
                // 顶栏从 5 个降到 3 个，每个都名副其实。
            }
        )

        Column(
            Modifier
                .fillMaxSize()
                // ⚠️ 顺序不能反：nestedScroll 必须包在 verticalScroll **外层**，
                // 反了就成了 scrollable 的子节点，永远收不到滚动（v2.11.1 修复账户/总览不收缩）
                .chromeCollapseOnScroll()
                .verticalScroll(scrollState)
                // P1：底栏改成悬浮胶囊后不再占位，页面自己留出底部空间，
                // 内容滚动时仍会从胶囊底下穿过（毛玻璃取样）
                .padding(bottom = 96.dp)
        ) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            // 净资产卡：长按显示 / 隐藏隐藏账户
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.pill))
                    .background(HeroGradient)
                    .pointerInput(Unit) {
                        detectTapGestures(onLongPress = { vm.toggleHiddenAccounts() })
                    }
            ) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 44.dp, y = (-56).dp)
                        .size(160.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.13f))
                )
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("净资产", fontSize = TypeScale.sub, color = Color.White.copy(alpha = 0.9f))
                        Spacer(Modifier.weight(1f))
                        Icon(
                            if (showHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            // v2.9.1 无障碍：这个图标是唯一的「隐藏账户是否显示」指示，必须朗读出来
                            contentDescription = if (showHidden) "隐藏账户已显示" else "隐藏账户已隐藏",
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    AmountText(net.netCents, color = Color.White, fontSize = TypeScale.hero)
                    Spacer(Modifier.height(14.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.26f))
                    )
                    Spacer(Modifier.height(11.dp))
                    Row {
                        Column {
                            Text("总资产", fontSize = TypeScale.caption, color = Color.White.copy(alpha = 0.85f))
                            Spacer(Modifier.height(3.dp))
                            Text(
                                Money.text(net.assetsCents),
                                fontSize = TypeScale.body,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("总负债", fontSize = TypeScale.caption, color = Color.White.copy(alpha = 0.85f))
                            Spacer(Modifier.height(3.dp))
                            Text(
                                Money.text(net.debtsCents),
                                fontSize = TypeScale.body,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            val hiddenCount = totalAccounts.count { it.hidden }
            Spacer(Modifier.height(9.dp))
            Text(
                buildString {
                    if (showHidden) {
                        append("已显示 ")
                        append(hiddenCount)
                        append(" 个隐藏账户 · 再次长按总览卡可隐藏")
                    } else {
                        append("长按上方总览卡可显示隐藏账户")
                        if (hiddenCount > 0) {
                            append("（")
                            append(hiddenCount)
                            append(" 个）")
                        }
                    }
                    if (net.excludedCount > 0) {
                        append(" · ")
                        append(net.excludedCount)
                        append(" 个账户未计入净资产")
                    }
                },
                fontSize = TypeScale.caption,
                color = Sub,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            // 分组顺序按本账本的类型列表；类型列表之外的（例如跨账本共用的账户在别的账本被改名）
            // 追加在后面，保证不会有账户因为类型对不上而从账户页消失
            val typeNames = typeList.map { it.name }
            val sections = (typeNames + balances.map { it.account.type }.filter { it !in typeNames }.distinct())
                .map { name ->
                    name to balances.filter {
                        it.account.type == name && visible.any { v -> v.id == it.account.id }
                    }
                }
                // 需求：没有账户的类型在分组展示时默认隐藏
                .filter { it.second.isNotEmpty() }

            if (sections.isEmpty()) {
                EmptyState(
                    Icons.Rounded.AccountBalanceWallet,
                    "当前账本还没有账户",
                    if (totalAccounts.isNotEmpty()) "账户都被隐藏了，长按上方总览卡可显示"
                    else "点右上角的 ＋ 添加账户"
                )
            }

            sections.forEach { (group, items) ->
                val subtotal = items.sumOf { it.balanceCents }
                val isOpen = collapsed[group] != true
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { collapsed[group] = isOpen }
                        // v2.13.1step2：分组标题合成一句（原来会被读成四段）
                        .semantics(mergeDescendants = true) {}
                        .padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(group, fontSize = TypeScale.body, fontWeight = FontWeight.Bold, color = Ink)
                    if (items.isNotEmpty()) {
                        Spacer(Modifier.width(4.dp))
                        Text("(${items.size})", fontSize = TypeScale.caption, color = Sub)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(Money.text(subtotal), fontSize = TypeScale.body, fontWeight = FontWeight.Bold, color = Ink)
                    // v2.30.0：一枚下箭头转 -90° 表示收起，不再切换两枚图标
                    val arrow by animateFloatAsState(
                        targetValue = if (isOpen) 0f else -90f,
                        animationSpec = motion.quick(220),
                        label = "groupArrow"
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        null,
                        tint = Sub,
                        modifier = Modifier.size(18.dp).rotate(arrow)
                    )
                }
                // v2.30.0：分组折叠也走弹簧（原来是整组账户一瞬间消失 / 出现）
                Column(
                    Modifier
                        .fillMaxWidth()
                        .animateContentSize(motion.expand())
                ) {
                    if (isOpen) {
                        items.forEach { ab ->
                            Box(Modifier.padding(bottom = 8.dp)) {
                                SwipeRow(
                                    onEdit = { onEditAccount(ab.account.id) },
                                    onDelete = { deleteTarget = ab.account },
                                    onTap = { onOpenAccount(ab.account.id) },
                                    expanded = swipe.isOpen(ab.account.id),
                                    anyExpanded = swipe.id != null,
                                    onExpand = { swipe.setOpen(ab.account.id, true) },
                                    onCollapse = { swipe.close() }
                                ) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            // v2.13.1step2：账户行合成一句给读屏
                                            .semantics(mergeDescendants = true) {}
                                            // v2.15.4：加竖色条那次误删了这行 padding，行高被吃成一条扁条，
                                            // 去掉竖条时又没补回来——恢复成原来的 14 / 12
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // v2.15.4：色条加回来——之前显得乱不是色条的错，是行高被压扁了；
                                        // 行高修好后色条看着是「标签感」而不是「糊在一起」
                                        if (cardColorInList) {
                                            Box(
                                                Modifier
                                                    .width(3.dp)
                                                    .height(34.dp)
                                                    .clip(RoundedCornerShape(Radius.xs))
                                                    .background(cardAccentOf(ab.account))
                                            )
                                            Spacer(Modifier.width(9.dp))
                                        }
                                        val badge = accountBadge(ab.account.type, ab.account.name)
                                        val tint = if (cardColorInList) cardAccentOf(ab.account) else accountColor(ab.account.type)
                                        if (badge != null) {
                                            TextBadge(badge, tint)
                                        } else {
                                            IconBadge(accountIcon(ab.account.type), tint)
                                        }
                                        Spacer(Modifier.width(11.dp))
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    ab.account.name,
                                                    fontSize = TypeScale.body,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Ink,
                                                    maxLines = 1
                                                )
                                                if (ab.account.note.isNotBlank()) {
                                                    Spacer(Modifier.width(5.dp))
                                                    Text(
                                                        ab.account.note,
                                                        fontSize = TypeScale.caption,
                                                        color = Sub,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            if (ab.account.hidden || !ab.account.countInNetWorth) {
                                                Spacer(Modifier.height(3.dp))
                                                Row {
                                                    if (ab.account.hidden) {
                                                        TagChip("已隐藏")
                                                        Spacer(Modifier.width(5.dp))
                                                    }
                                                    if (!ab.account.countInNetWorth) TagChip("不计净资产")
                                                }
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        AmountText(
                                            ab.balanceCents,
                                            fontSize = TypeScale.title,
                                            color = if (ab.balanceCents < 0) Expense else Ink
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(100.dp))
        }
        }
    }
}

@Composable
internal fun TagChip(text: String) {
    Surface(shape = RoundedCornerShape(Radius.sm), color = FieldBg) {
        Text(
            text,
            fontSize = TypeScale.caption,
            color = Sub,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
