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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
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
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.setAccountGroupOpen
import com.qingjizhang.app.vm.TxnListSpec
import com.qingjizhang.app.vm.deleteAccount
import com.qingjizhang.app.vm.toggleHiddenAccounts
import com.qingjizhang.app.vm.txnCountOfAccount
import kotlinx.coroutines.launch
import com.qingjizhang.app.ui.theme.ContShapes

@Composable
fun AccountsScreen(
    vm: AppViewModel,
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
    // v2.76.0：投资理财账户行要显示「N 只持仓」，数据从持仓表来
    val holdings by vm.holdings.collectAsStateWithLifecycle()
    // v2.88.0：账户卡抽出后要露出「最近一笔」。全账本账单流已经在 VM 里共享，
    // 这里只做一次归纳（不是每个账户各查一次库）
    val txns by vm.txns.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()

    // v2.30.0：分组折叠 / 箭头旋转的时长从这里取（跟随「动效」档位）
    val motion = LocalAppMotion.current
    // v2.66.0：分组展开状态只有一份真相（VM 里的 map），点击只改它。
    // 以前这里还有个 `mutableStateMapOf` 做「本次会话的临时值」，
    // 两套值一起参与 `?:` 判断 → 点完到底是哪个生效全看时序，用户看到的就是「点了没记住」
    val groupsOpen by vm.accountGroupsOpen.collectAsStateWithLifecycle()

    var deleteTarget by remember { mutableStateOf<Account?>(null) }
    var showTypes by remember { mutableStateOf(false) }

    /**
     * v2.88.0：抽屉柜里被「抽出来」的那一张。
     *
     * 语义是「同一时刻只有一张卡离开槽位」：点行尾的金额区抽出，再点塞回；
     * 点别的行会把前一张推回去；滚动、折叠分组、左滑都会塞回 ——
     * 抽出的卡比别的卡高，滚动中留着它会让人以为列表在跳。
     */
    var pumpedId by remember { mutableStateOf<Long?>(null) }

    val catById = remember(categories) { categories.associateBy { it.id } }

    /**
     * 每个账户的「最近一笔」+「总笔数」。
     *
     * `vm.txns` 的 SQL 已经是 `ORDER BY dateMillis DESC, id DESC`，所以第一次撞见的
     * 就是最近一笔。19 个账户各查一次库是 19 次全表扫，这里是**一次** O(n) 遍历。
     */
    val accountTxnIndex = remember(txns) {
        val first = HashMap<Long, Txn>()
        val total = HashMap<Long, Int>()
        txns.forEach { t ->
            if (t.accountId != 0L) {
                if (!first.containsKey(t.accountId)) first[t.accountId] = t
                total[t.accountId] = (total[t.accountId] ?: 0) + 1
            }
        }
        first to total
    }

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
    // v2.88.0：抽出的卡同理，滚动一开始就塞回槽里
    LaunchedEffect(scrollState.isScrollInProgress) {
        if (scrollState.isScrollInProgress) pumpedId = null
    }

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
                    .clip(ContShapes.of(Radius.pill))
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

            // ---- v2.76.0：往来款卡已下线 ----
            // 借贷有独立的「借贷」账户分组，应收应付有首页模块 —— 这块是重复入口，
            // 而且挂在净资产卡下面，让账户页首屏始终空占一大块。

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
                            val id = ab.account.id
                            val isPumped = pumpedId == id
                            // 抽出距离 / 抬起量走同一个动效档位；关掉动效时是直接跳变
                            val shift by animateFloatAsState(
                                targetValue = if (isPumped) -9f else 0f,
                                animationSpec = motion.press(),
                                label = "pumpShift"
                            )
                            val lift by animateFloatAsState(
                                targetValue = if (isPumped) 1f else 0f,
                                animationSpec = motion.press(),
                                label = "pumpLift"
                            )
                            Box(
                                Modifier
                                    .padding(bottom = 8.dp)
                                    // 整张卡向左让 9dp：左边距 14 → 5、右边空出 23，
                                    // 读作「从槽里抽出来一截」，而不是「整行往左跑偏」
                                    .graphicsLayer { translationX = shift.dp.toPx() }
                                    // 软影自己画：squircle + Modifier.shadow 在 minSdk 26 上会丢阴影
                                    .pumpShadow(lift)
                            ) {
                                SwipeRow(
                                    onEdit = { onEditAccount(id) },
                                    // 删除按钮一直用的整条 Account，抽不抽出不影响
                                    onDelete = { deleteTarget = ab.account },
                                    onTap = { onOpenAccount(id) },
                                    expanded = swipe.isOpen(id),
                                    anyExpanded = swipe.id != null,
                                    onExpand = {
                                        // 左滑和抽出都是「临时摊开」，同时开着会互相挤
                                        pumpedId = null
                                        swipe.setOpen(id, true)
                                    },
                                    onCollapse = { swipe.close() }
                                ) {
                                    Column {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                // v2.15.4：加竖色条那次误删了这行 padding，行高被吃成一条扁条，
                                                // 去掉竖条时又没补回来——恢复成原来的 14 / 12
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            // ── 主区：色条 + 徽标 + 名称/标签。点它进详情（和以前一样）──
                                            Row(
                                                Modifier
                                                    .weight(1f)
                                                    // v2.13.1step2：账户行合成一句给读屏。
                                                    // v2.88.0：范围从「整行」缩到「主区」——
                                                    // 右侧金额现在带一个「展开」动作，合进来会被读成一个节点
                                                    .semantics(mergeDescendants = true) {},
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // v2.15.4：色条加回来——之前显得乱不是色条的错，是行高被压扁了；
                                                // 行高修好后色条看着是「标签感」而不是「糊在一起」
                                                if (cardColorInList) {
                                                    Box(
                                                        Modifier
                                                            .width(3.dp)
                                                            .height(34.dp)
                                                            .clip(ContShapes.of(Radius.xs))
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
                                                    // v2.76.0：投资理财账户补一句持仓数；
                                                    // v2.78.0：账户 = 整个基金账户，持仓 = 子账户。
                                                    // 余额是「现金」，还没买成产品的就是闲钱，提醒去分配。
                                                    val mineHoldings =
                                                        if (ab.account.isInvest) holdings.filter { it.accountId == ab.account.id }
                                                        else emptyList()
                                                    val investCount = mineHoldings.size
                                                    val idleCash = if (ab.account.isInvest) {
                                                        InvestLogic.idleCashCents(ab.balanceCents)
                                                    } else 0L
                                                    if (ab.account.hidden || !ab.account.countInNetWorth ||
                                                        (ab.account.isInvest && investCount > 0) || idleCash > 0L
                                                    ) {
                                                        Spacer(Modifier.height(3.dp))
                                                        Row {
                                                            if (ab.account.isInvest && investCount > 0 && idleCash > 0L) {
                                                                TagChip("$investCount 只 · 闲钱 " + Money.short(idleCash))
                                                                Spacer(Modifier.width(5.dp))
                                                            } else if (idleCash > 0L) {
                                                                TagChip("闲钱 " + Money.short(idleCash))
                                                                Spacer(Modifier.width(5.dp))
                                                            } else if (ab.account.isInvest && investCount > 0) {
                                                                TagChip("$investCount 只持仓")
                                                                Spacer(Modifier.width(5.dp))
                                                            }
                                                            if (ab.account.hidden) {
                                                                TagChip("已隐藏")
                                                                Spacer(Modifier.width(5.dp))
                                                            }
                                                            if (!ab.account.countInNetWorth) TagChip("不计净资产")
                                                        }
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            // ── 存根位：余额 + 一枚朝向箭头。点这里把卡抽出来 ──
                                            // 右侧点按区至少 36dp 高（无障碍），宽度由内容撑开但不小于 64dp
                                            Column(
                                                horizontalAlignment = Alignment.End,
                                                modifier = Modifier
                                                    .clip(ContShapes.of(Radius.sm))
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null
                                                    ) {
                                                        pumpedId = if (isPumped) null else id
                                                    }
                                                    .semantics {
                                                        role = Role.Button
                                                        contentDescription =
                                                            if (isPumped) "收起最近一笔" else "展开最近一笔"
                                                    }
                                                    .padding(start = 6.dp, top = 1.dp, bottom = 1.dp)
                                                    .heightIn(min = 36.dp),
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                AmountText(
                                                    ab.balanceCents,
                                                    fontSize = TypeScale.title,
                                                    color = if (ab.balanceCents < 0) Expense else Ink
                                                )
                                                Spacer(Modifier.height(1.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        if (isPumped) "收起" else "最近",
                                                        fontSize = TypeScale.caption,
                                                        color = Sub2
                                                    )
                                                    Icon(
                                                        if (isPumped) Icons.Rounded.KeyboardArrowUp
                                                        else Icons.Rounded.KeyboardArrowDown,
                                                        null,
                                                        tint = Sub2,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }
                                        // ── 抽出区：这张卡下面压着的那一层 ──
                                        AnimatedVisibility(
                                            visible = isPumped,
                                            enter = expandVertically(motion.expand()),
                                            exit = shrinkVertically(motion.expand())
                                        ) {
                                            AccountPumpExtra(
                                                last = accountTxnIndex.first[id],
                                                totalCount = accountTxnIndex.second[id] ?: 0,
                                                catById = catById,
                                                onOpen = { onOpenAccount(id) }
                                            )
                                        }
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
    Surface(shape = ContShapes.of(Radius.sm), color = FieldBg) {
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
 * 账户卡抽出后露出的那一层（v2.88.0）。
 *
 * 它和主卡面是**同一张卡**：底色换 [FieldBgAlt]（比卡片白冷一档）、上方压一条 1dp 分界线，
 * 读作「卡里还夹着一层纸」，而不是「列表里凭空多出一行」。
 *
 * 刻意不做撕口 / 锯齿 / 存根：v2.87 那套票根被否掉了，这里只靠底色差 + 一道线分层，
 * 一屏里仍然只有一种纸的轮廓。
 */
@Composable
private fun AccountPumpExtra(
    last: Txn?,
    totalCount: Int,
    catById: Map<Long, Category>,
    onOpen: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(FieldBgAlt)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Line)
        )
        Row(
            Modifier
                .fillMaxWidth()
                // 整层可点：抽出之后最想看的就是「这笔是怎么记的」，别再让他去找入口
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onOpen() }
                .padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                if (last == null) {
                    Text("这个账户还没有账单", fontSize = TypeScale.body, color = Sub, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Text("点这里进账户详情", fontSize = TypeScale.caption, color = Sub2, maxLines = 1)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "最近一笔 · " + txnTitle(last, catById),
                            fontSize = TypeScale.body,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(8.dp))
                        AmountText(
                            cents = Repository.effectiveCents(last),
                            fontSize = TypeScale.body,
                            fontWeight = FontWeight.Bold,
                            color = when (last.type) {
                                TxnType.EXPENSE -> Expense
                                TxnType.INCOME -> Income
                                else -> Ink
                            },
                            forceSign = last.type == TxnType.INCOME
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        DateFmt.friendly(last.dateMillis) + " · 共 " + totalCount + " 笔",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                "明细 ›",
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.SemiBold,
                color = Primary
            )
        }
    }
}

/**
 * 抽出态的软影（v2.88.0）。
 *
 * 用 4 层圆角矩形自己画，不用 `Modifier.shadow`：全站外形是 squircle，
 * squircle + shadow 在 minSdk 26 上会丢阴影（拟态那版踩过一次）。
 * [lift] 由 0→1 的动画驱动，塞回槽里时阴影同步消失。
 */
private fun Modifier.pumpShadow(lift: Float): Modifier = drawBehind {
    if (lift <= 0.01f) return@drawBehind
    val r = 18.dp.toPx()
    for (i in 1..4) {
        val e = i * 2.2f
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.020f * lift),
            topLeft = Offset(-e * 0.3f, e * 0.55f),
            size = Size(size.width + e * 0.6f, size.height + e * 0.15f),
            cornerRadius = CornerRadius(r + e, r + e)
        )
    }
}
