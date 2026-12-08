package com.qingjizhang.app.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.qingjizhang.app.data.*
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.setAccountGroupOpen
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
    // v2.90.0：账户页不再需要「卡面颜色是否同步到列表」—— 整张卡就是那个颜色。
    // 该偏好仍管「记一笔」选账户列表里的徽标色（见 EntryPickers.kt），设置项保留。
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
     * v2.90.0：被「抽出」的那张卡（全局同时只有一张）。
     *
     * 语义是「同一时刻只有一张卡离开牌堆」：点卡抽出，再点收回；
     * 点本组别的卡会换一张抽；点别的分组的卡 → 原来的组整体复位。
     *
     * ⚠️ 抽出**只在组内生效**：只有它所属那一组的其余卡被压成色带，
     * 其他分组照旧每张露 46dp，一条也不动。
     */
    var pickedId by remember { mutableStateOf<Long?>(null) }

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
    // v2.90.0：抽出的卡同理，滚动一开始就塞回牌堆（高度会变，留着会让人以为列表在跳）
    LaunchedEffect(scrollState.isScrollInProgress) {
        if (scrollState.isScrollInProgress) pickedId = null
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
                // v2.90.0：组内不再是一行行账户，而是一叠卡。
                // 折叠时整组不渲染（AccountDeck 自己没「折叠」态：折叠等于一张都没有）
                if (isOpen) {
                    val pickedIndex = items.indexOfFirst { it.account.id == pickedId }
                    // 抽出时「堆底那张」仍要露 46dp 的头，让人看得出这一叠还剩几张；
                    // 它必须是「除选中项之外的最后一张」，不是 items.last()
                    val lastOther = items.indices.lastOrNull { it != pickedIndex } ?: -1
                    Box(Modifier.padding(bottom = 6.dp)) {
                        AccountDeck(
                            count = items.size,
                            selected = pickedIndex.takeIf { it >= 0 }
                        ) {
                            items.forEachIndexed { i, ab ->
                                val id = ab.account.id
                                val mode = when {
                                    pickedIndex < 0 -> AccountCardMode.Head
                                    i == pickedIndex -> AccountCardMode.Full
                                    i == lastOther -> AccountCardMode.Head
                                    else -> AccountCardMode.Strip
                                }
                                // 卡面状态标签：业务判断留在页面，卡里只管画
                                val myHoldings = if (ab.account.isInvest) {
                                    holdings.filter { it.accountId == id }
                                } else emptyList()
                                val idleCash = if (ab.account.isInvest) {
                                    InvestLogic.idleCashCents(ab.balanceCents)
                                } else 0L
                                val tags = buildList {
                                    if (ab.account.hidden) add("已隐藏")
                                    if (!ab.account.countInNetWorth) add("不计净资产")
                                    if (myHoldings.isNotEmpty()) add("${myHoldings.size} 只持仓")
                                    if (idleCash > 0L) add("闲钱 " + Money.short(idleCash))
                                }
                                SwipeRow(
                                    onEdit = { onEditAccount(id) },
                                    onDelete = { deleteTarget = ab.account },
                                    // v2.90.0：点卡 = 抽出 / 收回；进详情走展开后底部条的「明细 ›」
                                    onTap = {
                                        pickedId = if (pickedId == id) null else id
                                        swipe.close()
                                    },
                                    expanded = swipe.isOpen(id),
                                    anyExpanded = swipe.id != null,
                                    onExpand = {
                                        // 左滑和抽出都是「临时摊开」，同时开着会互相挤
                                        pickedId = null
                                        swipe.setOpen(id, true)
                                    },
                                    onCollapse = { swipe.close() },
                                    // 卡堆的卡是 26 圆角、自己画渐变，SwipeRow 只负责水平位移。
                                    // 色带降到 8 圆角，否则 8dp 的露出只会看到一个弧顶
                                    cardShape = ContShapes.of(
                                        if (mode == AccountCardMode.Strip) Deck.PileCorner else Radius.hero
                                    ),
                                    cardBg = Color.Transparent
                                ) {
                                    AccountCard(
                                        account = ab.account,
                                        balanceCents = ab.balanceCents,
                                        mode = mode,
                                        lastTxn = accountTxnIndex.first[id],
                                        totalCount = accountTxnIndex.second[id] ?: 0,
                                        catById = catById,
                                        tags = tags,
                                        onOpen = { onOpenAccount(id) }
                                    )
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
