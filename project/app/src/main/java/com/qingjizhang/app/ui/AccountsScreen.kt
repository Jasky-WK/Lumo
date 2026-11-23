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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.backdrops.layerBackdrop
import com.qingjizhang.app.data.*
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.setAccountGroupOpen
import com.qingjizhang.app.vm.setLendCardOpen
import com.qingjizhang.app.vm.TxnListSpec
import com.qingjizhang.app.vm.deleteAccount
import com.qingjizhang.app.vm.toggleHiddenAccounts
import com.qingjizhang.app.vm.txnCountOfAccount
import kotlinx.coroutines.launch

@Composable
fun AccountsScreen(
    vm: AppViewModel,
    onOpenAccount: (Long) -> Unit,
    onEditAccount: (Long) -> Unit,
    onAddAccount: () -> Unit,
    onSortAccounts: () -> Unit,
    /** v2.44.0 · IA：应收应付（备忘型往来） */
    onOpenArAp: () -> Unit = {},
    /** v2.44.0 · IA：借贷明细（真实账单型往来），传的 spec 是全量区间 */
    onOpenLend: (TxnListSpec) -> Unit = {}
) {
    val balances by vm.balances.collectAsStateWithLifecycle()
    val visible by vm.visibleAccounts.collectAsStateWithLifecycle()
    val net by vm.netWorth.collectAsStateWithLifecycle()
    val cardColorInList by vm.cardColorInList.collectAsStateWithLifecycle()
    val showHidden by vm.showHiddenAccounts.collectAsStateWithLifecycle()
    val totalAccounts = vm.accounts.collectAsStateWithLifecycle().value
    // 账户类型（N19）：分组顺序、分组名都跟着当前账本的类型列表走
    val typeList by vm.accountTypes.collectAsStateWithLifecycle()

    // ---- v2.44.0 · IA：往来款 ----
    // 借贷（真实账单，LEND/BORROW）与应收应付（备忘，结算时才生成账单）本质上都是
    // 「此刻还有多少钱在别人手里 / 我还欠别人多少」—— 和账户一样是**时点**数据。
    // 以前它们放在总览页，可总览顶部挂着区间条：切到「上个月」，这两块还是今天的数字，
    // 是逻辑错不是审美问题。现在统一收到账户页。
    val lend by vm.lendSummary.collectAsStateWithLifecycle()
    val arAps by vm.arAps.collectAsStateWithLifecycle()
    val advLend by vm.advLend.collectAsStateWithLifecycle()
    val advArAp by vm.advArAp.collectAsStateWithLifecycle()
    val arPendingCents = arAps
        .filter { it.direction == ArApDirection.RECEIVABLE }
        .sumOf { (it.amountCents - it.settledCents).coerceAtLeast(0L) }
    val apPendingCents = arAps
        .filter { it.direction == ArApDirection.PAYABLE }
        .sumOf { (it.amountCents - it.settledCents).coerceAtLeast(0L) }
    val lendIn = if (advLend) lend.first else 0L
    val lendOut = if (advLend) lend.second else 0L
    // ⚠️ 只要开了这两个功能就一直显示这张卡 —— 即使四格全是 0。
    // 一开始写的是「有数据才显示」，结果新用户永远看不到入口：
    // 应收应付的第一条就是在这张卡上点进去记的，卡不显示 → 永远没有数据 → 卡永远不显示。
    val showLendCard = advLend || advArAp

    // v2.30.0：分组折叠 / 箭头旋转的时长从这里取（跟随「动效」档位）
    val motion = LocalAppMotion.current
    // v2.66.0：分组展开状态只有一份真相（VM 里的 map），点击只改它。
    // 以前这里还有个 `mutableStateMapOf` 做「本次会话的临时值」，
    // 两套值一起参与 `?:` 判断 → 点完到底是哪个生效全看时序，用户看到的就是「点了没记住」
    val groupsOpen by vm.accountGroupsOpen.collectAsStateWithLifecycle()
    val lendOpen by vm.lendCardOpen.collectAsStateWithLifecycle()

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

    // v2.55.0 · 和总览页同一套：内容层与顶栏层并列，顶栏里的玻璃才有真折射可采。
    // ① 内容层自己录一块 backdrop（不含顶栏）；② 顶栏盖在上面，内容滚动时从玻璃下面穿过。
    // ⚠️ LocalBarGlassBackdrop 只能 provide 给顶栏那一层，provide 到内容层就是自己采自己（native 崩）。
    val bgColor = Bg
    // v2.60.0：玻璃关掉 / 性能降档时返回 null —— 这层全屏离屏图层就不录了
    val pageBackdrop = rememberPageGlassBackdrop(bgColor)
    // v2.59.0：chrome 层含一段 [TopChromeFade] 透明渐隐带（56 + 20）
    // v2.67.0：页面从屏幕顶起笔，chrome 含状态栏高度 —— 初始值直接算上它，
    // 否则第一帧内容会少让 32dp、被 onSizeChanged 修正时抖一下
    val statusInsets = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var chromeHeight by remember { mutableStateOf(statusInsets + 76.dp) }
    val density = LocalDensity.current

    Box(Modifier.fillMaxSize()) {
        // 顶栏固定不随内容滚动；长按标题回到顶部
        CompositionLocalProvider(LocalBarGlassBackdrop provides pageBackdrop) {
            // 模糊带整条盖住 chrome（含下沿渐隐带）；顶栏自己不再画模糊
            Box(
                Modifier
                    .fillMaxWidth()
                    .zIndex(1f)
                    .onSizeChanged { chromeHeight = with(density) { it.height.toDp() } }
            ) {
            Box(Modifier.matchParentSize().topBarBlur())
            Column(Modifier.fillMaxWidth()) {
        TopBar(
            title = "账户",
            // v2.44.0 · IA：抽屉删除，左侧不再有 ≡。
            // caret 也一起去掉 —— 那枚 ∨ 原本是「点开抽屉」的暗示，
            // 现在标题不可点，留着会让人以为按下去有下拉。
            onTitleLongPress = { scope.launch { scrollState.animateScrollTo(0) } },
            actions = {
                // v2.47.0：三颗按钮收进**同一颗椭圆胶囊**，和首页顶栏一致。
                // 三颗独立圆钮在顶栏上各带一圈边界，看着碎；一颗胶囊是一块连续的材料。
                GlassPillGroup {
                    GlassPillItem(Icons.Rounded.Add, onAddAccount, contentDescription = "添加账户")
                    // 管理账户类型（N19）：新建 / 重命名 / 删除当前账本的类型
                    GlassPillItem(
                        Icons.Rounded.Category,
                        { showTypes = true },
                        contentDescription = "账户类型"
                    )
                    // 排序入口：打开独立的全屏排序页（F21，避免与本页手势互斥）
                    GlassPillItem(
                        Icons.Rounded.FilterList,
                        onSortAccounts,
                        contentDescription = "账户排序"
                    )
                }
                // v2.29.0：删掉两个图标 ——
                // ① History：传的是空 lambda，点了什么都不发生，是个死按钮。
                //    账户没有独立的「历史」概念（逐月流水在账户详情里，回收站在设置里），
                //    与其硬塞一个语义不如去掉。
                // ② 调色板：它切的是「卡面颜色是否同步到列表」这个偏好（ui_card_color_in_list），
                //    设置 → 外观里已经有同一项，顶栏这份纯属重复，而且图标完全看不出这层意思。
                // 顶栏从 5 个降到 3 个，每个都名副其实。
            }
        )

        // 渐隐带：透明留白，模糊与雾在这里线性淡出（高度必须 = [TopChromeFade]）
        Spacer(Modifier.height(TopChromeFade))
            }
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                // 内容录成一层：顶栏那块玻璃的采样源
                .pageBackdropLayer(pageBackdrop)
                // ⚠️ 顺序不能反：nestedScroll 必须包在 verticalScroll **外层**，
                // 反了就成了 scrollable 的子节点，永远收不到滚动（v2.11.1 修复账户/总览不收缩）
                .chromeCollapseOnScroll()
                .verticalScroll(scrollState)
                // 首屏让开顶栏高度；滚动之后内容画进这段留白 = 从玻璃下面穿过。
                // 底部 96dp：底栏是悬浮胶囊不占位，内容仍要从它底下穿过（毛玻璃取样）
                .padding(top = chromeHeight, bottom = 96.dp)
        ) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            // v2.75.1：卡面文字色必须走 OnHero。以前这里写死 Color.White，
            // 新拟态/明黄这类「浅底结余卡」上白字等于隐形（净资产卡看不清）。
            val neuHero = IsNeumorph
            val heroGlow = if (neuHero) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.13f)
            val heroRule = OnHero.copy(alpha = if (neuHero) 0.14f else 0.26f)
            // 净资产卡：长按显示 / 隐藏隐藏账户
            Box(
                Modifier
                    .fillMaxWidth()
                    // 新拟态下卡面是同色系浅渐变，不给光影的话边界会糊进底色里
                    .then(if (neuHero) Modifier.neuRaised(Radius.pill) else Modifier)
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
                        .background(heroGlow)
                )
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("净资产", fontSize = TypeScale.sub, color = OnHero.copy(alpha = 0.9f))
                        Spacer(Modifier.weight(1f))
                        Icon(
                            if (showHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            // v2.9.1 无障碍：这个图标是唯一的「隐藏账户是否显示」指示，必须朗读出来
                            contentDescription = if (showHidden) "隐藏账户已显示" else "隐藏账户已隐藏",
                            tint = OnHero.copy(alpha = 0.9f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    AmountText(net.netCents, color = OnHero, fontSize = TypeScale.hero)
                    Spacer(Modifier.height(14.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(heroRule)
                    )
                    Spacer(Modifier.height(11.dp))
                    Row {
                        Column {
                            Text("总资产", fontSize = TypeScale.caption, color = OnHero.copy(alpha = 0.85f))
                            Spacer(Modifier.height(3.dp))
                            Text(
                                Money.text(net.assetsCents),
                                fontSize = TypeScale.body,
                                fontWeight = FontWeight.Bold,
                                color = OnHero
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("总负债", fontSize = TypeScale.caption, color = OnHero.copy(alpha = 0.85f))
                            Spacer(Modifier.height(3.dp))
                            Text(
                                Money.text(net.debtsCents),
                                fontSize = TypeScale.body,
                                fontWeight = FontWeight.Bold,
                                color = OnHero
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

            // ---- v2.44.0 · IA：往来款（借贷 + 应收应付）----
            // 没有任何往来时不占位：新用户不该看到一张全是 0 的卡。
            if (showLendCard) {
                LendCard(
                    lendIn = lendIn,
                    lendOut = lendOut,
                    arPending = arPendingCents,
                    apPending = apPendingCents,
                    showArAp = advArAp,
                    // v2.66.0：展开状态直接来自 VM（单一真相），卡内不再另存一份 remember
                    expanded = lendOpen,
                    onExpandedChange = { vm.setLendCardOpen(it) },
                    onOpenLend = { onOpenLend(TxnListSpecs.lendAll()) },
                    onOpenArAp = onOpenArAp
                )
            }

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
                // v2.61.0：折叠状态存进偏好 —— 以前是 `mutableStateMapOf`，退出页面再回来全又展开了
                val isOpen = groupsOpen[group] ?: true
                // v2.61.0：箭头改成「展开朝上、收起朝下」。
                // 以前是展开 0°（朝下）、收起 -90°（朝右），和「点标题展开」的直觉反着，
                // 用户点完得愣一下才知道发生了什么
                val arrow by animateFloatAsState(
                    targetValue = if (isOpen) 180f else 0f,
                    animationSpec = motion.quick(220),
                    label = "groupArrow"
                )
                SubtitleTitle(
                    text = group,
                    sup = if (items.isNotEmpty()) "(${items.size})" else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            // ⚠️ v2.61.1：这里原来写的是 `= isOpen`（把当前状态又写了一遍），
                            // 点下去状态不变 → 分组完全点不动。必须是取反后的值
                            // v2.66.0：只改 VM 那一份，不再同时改本地 map
                            vm.setAccountGroupOpen(group, !isOpen)
                        }
                        // v2.13.1step2：分组标题合成一句（原来会被读成四段）
                        .semantics(mergeDescendants = true) {}
                        .padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp),
                    trailing = {
                        Text(
                            Money.text(subtotal),
                            fontSize = TypeScale.body,
                            fontWeight = FontWeight.Bold,
                            color = Ink
                        )
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            null,
                            tint = Sub,
                            modifier = Modifier.size(18.dp).rotate(arrow)
                        )
                    }
                )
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

/**
 * v2.44.0 · IA：账户页的「往来款」卡。
 *
 * 四格对应四种「钱在别人手里 / 我欠着别人」：
 * - **待收回 / 待归还** —— 借贷（`TxnType.LEND_BORROW`），是真的账单，已经影响过账户余额；
 * - **应收款 / 应付款** —— 只是备忘，结算那一刻才生成账单。
 *
 * 两组点进去是两个不同页面：借贷走账单明细（按借贷类型挑出来），
 * 应收应付走 [ArApScreen]（有自己的一套结算流程）。
 *
 * 为什么不合并成一个「往来」概念：借贷有明确账户变动，应收应付没有，
 * 硬合并会让用户以为「应收款」已经算进余额了。
 */
@Composable
private fun LendCard(
    lendIn: Long,
    lendOut: Long,
    arPending: Long,
    apPending: Long,
    showArAp: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onOpenLend: () -> Unit,
    onOpenArAp: () -> Unit
) {
    // v2.45.0：可折叠。往来款是大块头（两行四格 + 两行说明），天天看的人嫌它占地方，
    // 偶尔看的人又需要它显眼 —— 折叠起来只留标题行与摘要，两种人都照顾到。
    // v2.61.0：默认值来自偏好（没存过 = 展开，新用户第一次进账户页得先知道这里有东西）。
    // v2.66.0：状态由调用方（VM）持有，这里只做纯展示 + 上报 ——
    // 卡内再 remember 一份，页面重组或偏好刷新时两套值就会打架
    val motion = LocalAppMotion.current
    val summary = if (lendIn + lendOut + arPending + apPending == 0L) "暂无" else
        "待收 " + Money.text(lendIn) + " · 待还 " + Money.text(lendOut)

    // v2.61.1：箭头方向和账户分组统一 —— 展开朝上（180）、收起朝下（0）
    val arrow by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motion.rotate(),
        label = "lendArrow"
    )

    Spacer(Modifier.height(2.dp))
    // v2.61.1：标题改用和账户分组同一套小标题（SubtitleTitle），
    // 以前这里自己写 15sp 加粗，和下面「网络账户」那排长得不一样，一屏两种标题
    SubtitleTitle(
        text = "往来款",
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.sm))
            // 标题行整行可点：只让箭头可点的话，命中区太小，用户会以为没反应
            .clickable {
                onExpandedChange(!expanded)
            }
            .semantics(mergeDescendants = true) {}
            .padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp),
        trailing = {
            Text(
                if (expanded) "点任意一格看明细 ›" else summary,
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1
            )
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "收起往来款" else "展开往来款",
                tint = Sub,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(arrow)
            )
        }
    )

    // v2.48.0：Column 必须留在 `if` 外面。
    // 以前它写在 `if (expanded)` 里 —— 展开那一刻容器自己才被创建，
    // animateContentSize 没有「变化前的尺寸」可比，于是收放全是瞬间跳变。
    // 现在容器常驻，只在里面的内容有无之间做弹簧插值，这才是折叠该有的手感。
    Column(Modifier.animateContentSize(motion.drawer())) {
        if (expanded) {
            CardBox {
                Row(Modifier.padding(14.dp)) {
                    LendCell("待收回", lendIn, Income, { onOpenLend() }, Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    LendCell("待归还", lendOut, Expense, { onOpenLend() }, Modifier.weight(1f))
                }
                if (showArAp) {
                    RowDivider()
                    Row(Modifier.padding(14.dp)) {
                        LendCell("应收款", arPending, Income, onOpenArAp, Modifier.weight(1f))
                        Spacer(Modifier.width(10.dp))
                        LendCell("应付款", apPending, Expense, onOpenArAp, Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                if (lendIn + lendOut + arPending + apPending == 0L) {
                    "还没有往来款。点「应收款 / 应付款」记一笔备忘；借出 / 借入在记一笔里选类型"
                } else {
                    "借贷是已发生的账单，应收应付收付后才生成账单；两者都不计入收支与预算"
                },
                fontSize = TypeScale.caption,
                color = Muted2,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun LendCell(
    label: String,
    cents: Long,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .clip(RoundedCornerShape(Radius.md))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
    ) {
        Text(label, fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.height(4.dp))
        Text(
            Money.text(cents),
            fontSize = TypeScale.body,
            fontWeight = FontWeight.Bold,
            color = if (cents == 0L) Muted2 else color
        )
    }
}

