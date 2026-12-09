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
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.qingjizhang.app.vm.NetWorth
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
    onSortAccounts: () -> Unit,
    /** v2.91.0：右上角第四颗按钮 —— 进「卡面」页（整页一叠卡，对标存根钱包页） */
    onOpenCards: () -> Unit,
    /** v2.99.0：余额推演（09 台账「余额推演图」，独立页） */
    onOpenForecast: () -> Unit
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

    // v2.30.0：分组折叠 / 箭头旋转的时长从这里取（跟随「动效」档位）
    val motion = LocalAppMotion.current
    // v2.66.0：分组展开状态只有一份真相（VM 里的 map），点击只改它。
    // 以前这里还有个 `mutableStateMapOf` 做「本次会话的临时值」，
    // 两套值一起参与 `?:` 判断 → 点完到底是哪个生效全看时序，用户看到的就是「点了没记住」
    val groupsOpen by vm.accountGroupsOpen.collectAsStateWithLifecycle()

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
            // 下面紧接着是净资产条，雾由它继续铺 0.58 —— 顶栏再淡出一次就是中间那道横杠
            tailFade = false,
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
                    // v2.91.0：第四颗 —— 卡面。账户页保持「一行一个账户」的简洁读法，
                    // 想看卡、想抽卡就进这一页；叠卡那套复杂交互不再压在本页上
                    GlassPillItem(
                        Icons.Rounded.CreditCard,
                        onOpenCards,
                        contentDescription = "卡面"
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

        // v2.94.0：净资产条和顶栏放在同一层 —— 同一段模糊、同一档雾，滚动时不动。
        // 它必须在 TopBar 之后、渐隐带之前：chrome 的总高度被 onSizeChanged 量走，
        // 内容层的 padding(top = chromeHeight) 会自动让开它。
        NetWorthStrip(
            net = net,
            showHidden = showHidden,
            onToggleHidden = { vm.toggleHiddenAccounts() }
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
            // v2.99.0：余额推演的入口行（09 台账）。账户页保持「一行一个账户」的读法，
            // 推演图本身放在独立页，这里只给一行入口 —— 不占首屏、不打断分组节奏。
            ForecastEntryRow(onOpenForecast)
            Spacer(Modifier.height(10.dp))

            // v2.95.0：说明行整行删除。
            // 「已显示 2 个隐藏账户 · 再次长按净资产可隐藏 · 19 个账户未计入净资产」
            // 三个信息里两个是操作提示（长按这件事长按一次就记住了），
            // 一个是状态复述（隐藏账户本身带「不计净资产」小标签，列表里天天看得见）。
            // 它占的却是一条正文高度的横带，还把净资产条和第一个分组标题顶开一大段。
            // 隐藏账户的提示改挂到净资产条的 contentDescription 上，读屏仍能听到。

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
                    if (totalAccounts.isNotEmpty()) "账户都被隐藏了，长按上方净资产可显示"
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
                                                    // v2.95.0：账户名升到 title、分组小计回 body —— 层级才正确
                                                    // （主标题 > 汇总）。本页内容层档位收敛为 display/title/body/caption 四档
                                                    fontSize = TypeScale.title,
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
 * 净资产条（v2.94.0）。
 *
 * ## 为什么从卡变成条
 * 原来那张 162dp 高的渐变卡首屏吃掉一大块，承载的却只有四个数（净资产 / 总资产 / 总负债 / 隐藏数量），
 * 而且它是**跟内容一起滚走**的：往下看账户列表就再也看不到净资产。
 *
 * ## 为什么放 chrome 层
 * 和顶栏放在同一层，才拿到同一段模糊（`Box(matchParentSize().topBarBlur())`）——
 * 自己画一层玻璃只会采到页面底色，糊不出内容。代价是必须在内容层
 * `padding(top = chromeHeight)` 里让开它的高度（`onSizeChanged` 已经量进去了）。
 *
 * ## 雾只在滚动后出现
 * 与 [com.qingjizhang.app.ui.components.TopBar] 同一条规则：没滚动时底下是纯底色，
 * 铺雾只会让这条比页面脏一块；滚动后内容从下面穿过，才需要雾把字压住。
 */
@Composable
private fun NetWorthStrip(
    net: NetWorth,
    showHidden: Boolean,
    onToggleHidden: () -> Unit
) {
    val collapsed by LocalChromeCollapsed.current
    // ⚠️ Bg / Ink 是 @Composable getter，不能在 drawBehind 的 DrawScope 里读，先取出来
    val veilColor = Bg
    val veil by animateFloatAsState(
        targetValue = if (collapsed) 0.58f else 0f,
        animationSpec = tween(220),
        label = "netStripVeil"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // ⚠️ 这里**不画分隔线**。v2.94 在底边画了一条 1px 的 `Ink` 10% ——
            // 用户看到的就是「净资产和底下账户之间有一条横杠」，很突兀。
            // 参照顶栏：整条 chrome 是一块连续材料，边界只由 `topBarBlur` 的下沿渐隐带表达。
            // 雾的浓度也必须和顶栏底部一致（0.58）：顶栏 0.58、这里 0.62，交界处就是一条色阶台阶。
            .drawBehind {
                if (veil <= 0.01f) return@drawBehind
                drawRect(veilColor.copy(alpha = veil))
            }
            // 长按切换「隐藏账户是否显示」—— 和原来长按总览卡是同一个动作
            .pointerInput(Unit) { detectTapGestures(onLongPress = { onToggleHidden() }) }
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左侧：标签在上、数字在下，数字用 display 档（28sp）——
        // 「净资产」是这一页唯一要一眼读到的数，和账户名（title 17）拉开两档才立得住
        Column {
            Text("净资产", fontSize = TypeScale.caption, color = Sub)
            Spacer(Modifier.height(1.dp))
            AmountText(
                net.netCents,
                color = Ink,
                fontSize = TypeScale.display,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(Modifier.weight(1f))
        Icon(
            if (showHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
            contentDescription = if (showHidden) "隐藏账户已显示，长按净资产条可再次隐藏"
            else "隐藏账户已隐藏，长按净资产条可显示",
            tint = Sub,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(10.dp))
        // 右对两行小字：总资产 / 总负债各自带标签，不用再猜哪个是哪个
        Column(horizontalAlignment = Alignment.End) {
            Text(
                "总资产 " + Money.text(net.assetsCents),
                fontSize = TypeScale.caption,
                color = Sub
            )
            Text(
                "总负债 " + Money.text(net.debtsCents),
                fontSize = TypeScale.caption,
                color = Sub
            )
        }
    }
}

/**
 * 余额推演入口行（v2.99.0 · 09 台账「余额推演图」）。
 *
 * 只给一行，不带数字 —— 推演要拿全量流水 + 周期规则现算，
 * 账户页首屏不该为了一句摘要多订阅一遍账单。想知道数字就点进去。
 */
@Composable
private fun ForecastEntryRow(onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.lg))
            .background(CardWhite)
            .clickable(onClickLabel = "余额推演") { onOpen() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.ShowChart, contentDescription = null, tint = Amber, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("余额推演", fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, color = Ink)
            Text("按已登记的周期账单推算" + forecastEntryHint(), fontSize = TypeScale.caption, color = Sub)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Sub2, modifier = Modifier.size(18.dp))
    }
}
