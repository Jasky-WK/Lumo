package com.qingjizhang.app.ui

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.*
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.accountMonths
import com.qingjizhang.app.vm.balanceOfAccount
import com.qingjizhang.app.vm.deleteTxn
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.pow
import com.qingjizhang.app.ui.components.GlassPageScaffold
import com.qingjizhang.app.ui.theme.ContShapes

/** 全息卡的倾斜幅度上限（度）。档案 04 §6.5 用的就是 ±14°，再大就看出是假 3D 了 */
private const val HOLO_MAX_DEG = 14f

/** 收起时露出的卡槽高度，与厘米记账的 `AccountCardDrawer` 一致（48dp） */
private val COLLAPSED_CARD_H = 48.dp

/**
 * 账户详情：先逐月流水总览，点某个月才展开该月的每一笔。
 * 不再展示「初始余额」——余额由「设置账户余额」维护并留痕在「漏记款」账单里。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AccountMonthlyScreen(
    vm: AppViewModel,
    accountId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenTxn: (Long) -> Unit
) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    // v2.13.1step：同上，账本过滤查不到时退到全量账户
    val accountsUnfiltered by vm.accountsUnfiltered.collectAsStateWithLifecycle()
    val allTxns by vm.txns.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val account = accounts.firstOrNull { it.id == accountId }
        ?: accountsUnfiltered.firstOrNull { it.id == accountId }

    var expanded by remember { mutableStateOf("") }
    // v2.15.1：流水筛选 0=全部 1=支出 2=收入 3=转账（含借贷）
    var filter by remember { mutableStateOf(0) }
    // v2.15.7：点一下翻面。v3.0.1-beta6：改成**累积角度** —— 甩一下可以多转半圈到一圈（04 §6.8）
    var cardAngle by remember { mutableFloatStateOf(0f) }
    // v2.48.0 · 照厘米记账把全息卡做成**抽屉**：平时只露 48dp 卡槽，点一下才抽出来。
    // 理由很实际 —— 卡是全高比例（1.752:1，与卡面页同一套），一块就吃掉首屏三分之一，
    // 而这一页真正要看的是下面的数字与流水。
    var cardExpanded by rememberSaveable { mutableStateOf(false) }
    // v2.15.18：按压缩放 + 按住跟手
    var cardPressed by remember { mutableStateOf(false) }
    val cardPressScale by animateFloatAsState(
        targetValue = if (cardPressed) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "cardPress"
    )
    var pressOffX by remember { mutableFloatStateOf(0f) }
    var pressOffY by remember { mutableFloatStateOf(0f) }
    var pressTiltX by remember { mutableFloatStateOf(0f) }
    var pressTiltY by remember { mutableFloatStateOf(0f) }
    // v3.0.1-beta2：拖动速度（低通 0.7/0.3，同底栏），喂给惯性拉伸
    var pressVel by remember { mutableFloatStateOf(0f) }
    val cardRotation by animateFloatAsState(
        targetValue = cardAngle,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "cardFlip"
    )
    var pendingDelete by remember { mutableStateOf<Txn?>(null) }
    var editing by remember { mutableStateOf<Txn?>(null) }

    val catById = remember(categories) { categories.associateBy { it.id } }
    // v2.53.0：含回收站账户，已删账户显示「名字（已删除）」而不是一句「已删除账户」
    val accById by vm.accountById.collectAsStateWithLifecycle()
    // N38：标签名（txnId -> 标签），列表副标题里展示
    val tagMap by vm.txnTagMap.collectAsStateWithLifecycle()
    // F20：左滑展开项由列表托管，滚动时自动收起
    val listState = rememberLazyListState()
    val swipe = rememberSwipeOpenState(listState.isScrollInProgress)
    // v2.48.0：抽屉与折叠的动画参数统一走动效档位
    val motion = LocalAppMotion.current

    val months = remember(account, allTxns) {
        if (account == null) emptyList() else vm.accountMonths(account)
    }
    LaunchedEffect(months) {
        if (expanded.isEmpty() && months.isNotEmpty()) expanded = months.first().monthKey
    }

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

    if (account == null) {
        GlassPageScaffold(title = "账户", onBack = onBack) { chromeTop ->
            Column(Modifier.fillMaxSize().padding(top = chromeTop)) {
                EmptyState(Icons.Rounded.SearchOff, "这个账户已经不存在了")
            }
        }
        return
    }

    val totalIncome = months.sumOf { it.incomeCents }
    val totalExpense = months.sumOf { it.expenseCents }

    // v2.15.1：筛选相关的统计（口径与列表一致：转账/借贷不算收支）
    val accountTxns = remember(months) { months.flatMap { it.txns } }
    val totalExpenseCount = remember(accountTxns) { accountTxns.count { it.type == TxnType.EXPENSE } }
    val totalIncomeCount = remember(accountTxns) { accountTxns.count { it.type == TxnType.INCOME } }
    val totalExpenseAvg = if (totalExpenseCount > 0) totalExpense / totalExpenseCount else 0L
    val totalIncomeAvg = if (totalIncomeCount > 0) totalIncome / totalIncomeCount else 0L
    val transferTxns = remember(accountTxns) {
        accountTxns.filter { it.type == TxnType.TRANSFER || it.type == TxnType.LEND_BORROW }
    }
    val totalTransferOut = remember(transferTxns) {
        transferTxns.filter { it.accountId == account.id }.sumOf { it.amountCents }
    }
    val totalTransferIn = remember(transferTxns) {
        // v2.43.0：互转可以两边不等额（跨行手续费），转入侧要按实际到账算
        transferTxns.filter { it.transferToAccountId == account.id }
            .sumOf { Repository.transferInCents(it) }
    }
    val totalTransferCount = transferTxns.size
    val totalCount = months.sumOf { it.txns.size }
    val balance = vm.balanceOfAccount(account)

    // v2.49.0 · bug 3：返回栏从列表第一个 item 挪到**滚动区之外**。
    // 之前一滑标题就没了 —— 翻到「7 月 / 8 月」那一段（整屏都是数字）时
    // 完全看不出自己在哪个账户里。`scrim = true` 给它一层与页底同色的渐隐，
    // 下面的账单滑上来是被渐渐吃掉，不会从标题上穿过去。
    // v2.65.0：真模糊 + 雾取代原来那层 `scrim = true` 的同色渐隐
    GlassPageScaffold(
        title = account.name,
        onBack = onBack,
        actions = { IconAction(Icons.Rounded.Edit, onEdit, tint = Primary) }
    ) { chromeTop ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = chromeTop, bottom = 32.dp)
        ) {
            item {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    // v2.15.1：账户卡面（样式由 account.cardStyle 决定，0 表示按类型自动分配）
                    // 全息卡：跟手倾斜（v2.23.0）。翻到侧面（90°）时权重 cos⁴ 趋近 0，
                    // 避免翻转动画和倾斜叠在一起抖动——这是档案 04 §6.5 的做法。
                    val holo = rememberHoloTilt()
                    val holoWeight = remember(cardRotation) {
                        cos(Math.toRadians(cardRotation.toDouble())).toFloat().pow(4)
                    }
                    // 抽屉：高度在 48dp 与整卡高之间走厘米那条 `spring(1.0, 340)`。
                    // 卡面本身始终按整卡高布局，只是被外面这层容器裁掉下半截 ——
                    // 所以抽出来的时候是「同一张卡被抽出来」，不是「换了一张卡」。
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val fullH = maxWidth / CARD_ASPECT
                        // ⚠️ 卡与「抽出/收起」那行必须放在 Column 里。
                        // BoxWithConstraints 的内容是 Box 叠放 —— 直接并排两个子节点，
                        // 提示行会被画在卡片左上角上（z 序叠加），不是排在下面。
                        Column {
                            val drawerH by animateDpAsState(
                                targetValue = if (cardExpanded) fullH else COLLAPSED_CARD_H,
                                animationSpec = motion.drawer(),
                                label = "accountCardDrawer"
                            )
                            // 只在收起 / 动画途中裁剪。整卡时不能裁：
                            // 跟手倾斜会把卡片四角转出边界，被容器一裁就成了缺角。
                            val clipping = drawerH < fullH - 0.5.dp
                            // 抽屉展开进度 0~1：卡面与「卡槽摘要」按它交叉淡入淡出。
                            // 不能只靠裁剪 —— 收起来时露出的那 48dp 是卡的最上沿（只有账户名和芯片），
                            // 用户看不到余额，而余额恰恰是这张卡唯一必须外露的信息（bug 2）。
                            val expand = ((drawerH - COLLAPSED_CARD_H) / (fullH - COLLAPSED_CARD_H))
                                .coerceIn(0f, 1f)
                            val paint = cardPaintOf(account)
                            // 卡槽底色（v2.49.0 · bug 2）：收起后卡面淡出，露出的必须是这张卡自己的颜色，
                            // 否则会闪一下页面底色。
                            val stripBrush = remember(paint.start, paint.end) {
                                Brush.linearGradient(listOf(paint.start, paint.end))
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(drawerH)
                                    .then(
                                        if (clipping) Modifier.clip(ContShapes.of(Radius.pill))
                                        else Modifier
                                    )
                                    // v2.50.0 · bug a：这层底色不再恒定存在，而是跟着抽屉进度淡出。
                                    //
                                    // 之前它是永远铺着的一层渐变，平时被卡面整个盖住、看不见；
                                    // 但翻面翻到 90° 的那几帧卡片侧对成一条线，这层底就**整块露出来** ——
                                    // 用户看到的是「卡片背后有一块颜色」，翻卡变成了「一张色板在转」。
                                    // 现在抽出即消失，只留收起那 48dp 卡槽用；翻面中间透出的是页面底色，
                                    // 和真实卡片翻转一样（侧对时本来就该几乎看不见）。
                                    .drawBehind {
                                        val a = 1f - expand
                                        if (a > 0.004f) {
                                            drawRoundRect(
                                                brush = stripBrush,
                                                alpha = a,
                                                cornerRadius = CornerRadius(
                                                    Radius.pill.toPx(),
                                                    Radius.pill.toPx()
                                                )
                                            )
                                        }
                                    }
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(fullH)
                                        .graphicsLayer {
                                            // 收起时卡面整体淡出，由卡槽摘要接手（见下方 strip）
                                            alpha = expand
                                            // 上下倾 → rotationX；左右倾 → rotationY，各自 ±14°
                                            val pitch = pressTiltX - holo.y * HOLO_MAX_DEG * holoWeight
                                            val yaw = cardRotation + pressTiltY +
                                                holo.x * HOLO_MAX_DEG * holoWeight
                                            // v3.0.1-beta2 ①：投影自适应。倾斜会把四角转出容器，
                                            // 按四角投影的最大外扩倍数整体缩回来（§6.4）。
                                            // 只缩不放 —— 90° 侧对时算出来会 >1，放大没有意义。
                                            val fit = cardProjectionFit(pitch, yaw).coerceIn(0.6f, 1f)
                                            // v3.0.1-beta2 ②：惯性拉伸。拖动越快横向拉得越长（§5），
                                            // 卡面给到 ±0.12 就够了，再大像橡皮筋。
                                            val (stretchX, stretchY) = barStretchAxes(
                                                pressVel.coerceIn(-0.12f, 0.12f)
                                            )
                                            scaleX = cardPressScale * fit * stretchX
                                            scaleY = cardPressScale * fit * stretchY
                                            translationX = pressOffX
                                            translationY = pressOffY
                                            rotationX = pitch
                                            rotationY = yaw
                                            cameraDistance = 18f * density
                                        }
                                        // 自己处理手势：按下缩 + 跟手偏移，抬起判断是点击还是拖动
                                        .pointerInput(Unit) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                cardPressed = true
                                                var moved = 0f
                                                var released = false

                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (ch.changedToUp()) { released = true; break }

                                                    val w = size.width.toFloat()
                                                    val h = size.height.toFloat()
                                                    if (w > 0f && h > 0f) {
                                                        val nx = (ch.position.x / w - 0.5f) * 2f
                                                        val ny = (ch.position.y / h - 0.5f) * 2f
                                                        val p = with(density) { 4.dp.toPx() }
                                                        pressOffX = nx * p
                                                        pressOffY = ny * p
                                                        pressTiltY = nx * 3.5f
                                                        pressTiltX = -ny * 2.5f
                                                        // 惯性拉伸的速度：横向位移 / 卡宽，一阶低通 0.7/0.3。
                                                        // ×6 是把「一帧移动 1% 卡宽」放大到能看见的量级
                                                        pressVel = pressVel * 0.7f +
                                                            (ch.positionChange().x / w) * 0.3f * 6f
                                                    }
                                                    moved += ch.positionChange().getDistance()
                                                }

                                                // 松手：位移立刻归零，缩放交给 spring 弹回
                                                // 甩速要先取出来 —— 下面 pressVel 会清零。
                                                // v3.0.1-beta9：增益 20000 → 30000。
                                                // 按 60fps、一帧滑 20px 估算，pressVel 稳态约 0.11，
                                                // 旧增益算出 2200 —— **刚好卡在 2400 死区下面**，
                                                // 正常甩动根本触发不了多转，用户会觉得「甩了没反应」
                                                val vEnd = pressVel * 30_000f
                                                pressOffX = 0f
                                                pressOffY = 0f
                                                pressTiltX = 0f
                                                pressTiltY = 0f
                                                pressVel = 0f
                                                cardPressed = false
                                                // 收在卡槽里时，点一下是「抽出来」而不是翻面 ——
                                                // 否则用户点一下只看到卡还在原地（翻面被裁掉看不见）
                                                if (released && moved < 14f) {
                                                    if (cardExpanded) cardAngle = nextFlipTarget(cardAngle)
                                                    else cardExpanded = true
                                                } else if (released && cardExpanded) {
                                                    // 甩一下：按甩速多转，最多多转一圈、至少半圈（04 §6.8）
                                                    if (kotlin.math.abs(vEnd) > SPIN_DEADZONE) {
                                                        cardAngle = flingFlipTarget(cardAngle, vEnd)
                                                    }
                                                }
                                            }
                                        }
                                ) {
                                    // 0~90° 显示正面，过了 90° 就是背面（角度可能累积到 540/720，用归一化判断）
                                    if (!isCardBack(cardRotation)) {
                                        AccountCardFace(
                                            account = account,
                                            balanceCents = balance,
                                            tilt = holo
                                        )
                                    } else {
                                        // 背面自身再转 180°，否则文字是镜像的
                                        Box(Modifier.graphicsLayer { rotationY = 180f }) {
                                            AccountCardBack(
                                                account = account,
                                                tilt = holo,
                                                mirrorTiltX = true
                                            )
                                        }
                                    }
                                }

                                // 卡槽摘要（v2.49.0 · bug 2）：收起时露出的 48dp 里必须能看到**余额**。
                                // 以前这里只写「抽出银行卡」，那行字把卡面最上面的账户名也盖住了 ——
                                // 收起之后这一块既不告诉你哪个账户，也不告诉你还剩多少钱，
                                // 等于白占 48dp。现在：左账户名、右余额，箭头表示可以抽出；
                                // 「抽出银行卡」这句提示下面的开关行已经有了，不用在卡上再写一遍。
                                if (expand < 0.99f) {
                                    Row(
                                        Modifier
                                            .matchParentSize()
                                            .graphicsLayer { alpha = 1f - expand }
                                            .padding(horizontal = 18.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            account.name,
                                            fontSize = TypeScale.caption,
                                            fontWeight = FontWeight.Medium,
                                            letterSpacing = 0.4.sp,
                                            color = Color.White.copy(alpha = 0.88f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            (if (balance < 0) "-¥" else "¥") + Money.text(kotlin.math.abs(balance)),
                                            fontSize = TypeScale.title,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = (-0.3).sp,
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.75f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            // 抽屉开关：收起 → 抽出，展开 → 收起。
                            // 收起来之后卡片上点一下也能抽，但**收起必须有个明确入口**，
                            // 否则用户只能靠猜（厘米是在卡下面放一个同名按钮）。
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(ContShapes.of(Radius.sm))
                                    .clickable { cardExpanded = !cardExpanded }
                                    .padding(vertical = 7.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (cardExpanded) "收起银行卡" else "抽出银行卡",
                                    fontSize = TypeScale.caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Sub
                                )
                                val arrow by animateFloatAsState(
                                    targetValue = if (cardExpanded) 180f else 0f,
                                    animationSpec = motion.rotate(),
                                    label = "cardDrawerArrow"
                                )
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = Sub,
                                    modifier = Modifier
                                        .size(15.dp)
                                        .graphicsLayer { rotationZ = arrow }
                                )
                            }
                            }
                    }

                    Spacer(Modifier.height(10.dp))
                    // 三按钮筛选：只筛下面的流水，不承担记账入口
                    AccountFilterBar(current = filter, onSelect = { filter = it })

                    Spacer(Modifier.height(12.dp))
                    CardBox {
                        Column(Modifier.padding(14.dp)) {
                            // 三个数字跟着筛选走——选「支出」时不该还显示收入
                            Row {
                                when (filter) {
                                    0 -> {
                                        HeadCell("累计收入", "+" + Money.text(totalIncome), Income, Modifier.weight(1f))
                                        HeadCell("累计支出", "-" + Money.text(totalExpense), Expense, Modifier.weight(1f))
                                        HeadCell("账单笔数", "$totalCount 笔", Ink, Modifier.weight(1f))
                                    }
                                    1 -> {
                                        HeadCell("支出合计", "-" + Money.text(totalExpense), Expense, Modifier.weight(1f))
                                        HeadCell("支出笔数", "$totalExpenseCount 笔", Ink, Modifier.weight(1f))
                                        HeadCell("平均每笔", Money.text(totalExpenseAvg), Sub2, Modifier.weight(1f))
                                    }
                                    2 -> {
                                        HeadCell("收入合计", "+" + Money.text(totalIncome), Income, Modifier.weight(1f))
                                        HeadCell("收入笔数", "$totalIncomeCount 笔", Ink, Modifier.weight(1f))
                                        HeadCell("平均每笔", Money.text(totalIncomeAvg), Sub2, Modifier.weight(1f))
                                    }
                                    else -> {
                                        HeadCell("转出", "-" + Money.text(totalTransferOut), Expense, Modifier.weight(1f))
                                        HeadCell("转入", "+" + Money.text(totalTransferIn), Income, Modifier.weight(1f))
                                        HeadCell("转账笔数", "$totalTransferCount 笔", Ink, Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // v2.41.0 · §4.2：信用卡摘要 + 花钱节奏 + 余额趋势
                    Spacer(Modifier.height(12.dp))
                    AccountStatsCard(
                        account = account,
                        txns = accountTxns,
                        balanceCents = balance
                    )
                }
            }

            if (months.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "这个账户还没有账单",
                        hint = "记一笔时选中这个账户就会出现在这里"
                    )
                }
            } else {
                item {
                    SectionTitle("逐月流水", trailing = "点月份展开每一笔 ›")
                }
                items(months, key = { it.monthKey }) { m ->
                    Column(Modifier.padding(horizontal = 14.dp)) {
                        CardBox(radius = 16.dp) {
                            Column {
                                MonthRow(
                                    monthKey = m.monthKey,
                                    income = m.incomeCents,
                                    expense = m.expenseCents,
                                    net = m.netCents,
                                    endBalance = m.endBalanceCents,
                                    opened = expanded == m.monthKey,
                                    onClick = {
                                        expanded = if (expanded == m.monthKey) "" else m.monthKey
                                    }
                                )
                                if (expanded == m.monthKey) {
                                    // v2.15.1：按顶部筛选过滤该月账单
                                    val monthTxns = remember(m.monthKey, filter) {
                                        m.txns.filter { t ->
                                            when (filter) {
                                                1 -> t.type == TxnType.EXPENSE
                                                2 -> t.type == TxnType.INCOME
                                                3 -> t.type == TxnType.TRANSFER || t.type == TxnType.LEND_BORROW
                                                else -> true
                                            }
                                        }
                                    }
                                    // 展开哪个月就只为那个月分组排序，并缓存住（N16）
                                    val byDay = remember(m.monthKey, filter) {
                                        monthTxns.groupBy { DateFmt.dateOf(it.dateMillis) }
                                            .toList()
                                            .sortedByDescending { it.first }
                                    }
                                    if (byDay.isEmpty()) {
                                        Text(
                                            "这个月没有" + when (filter) {
                                                1 -> "支出"
                                                2 -> "收入"
                                                else -> "转账"
                                            } + "记录",
                                            fontSize = TypeScale.sub,
                                            color = Sub,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                        )
                                    }
                                    byDay.forEach { (day, list) ->
                                        DayHeader(day, list)
                                        list.forEach { t ->
                                            Box(Modifier.padding(bottom = 6.dp)) {
                                                SwipeRow(
                                                    onEdit = { editing = t },
                                                    onDelete = { pendingDelete = t },
                                                    onTap = { onOpenTxn(t.id) },
                                                    expanded = swipe.isOpen(t.id),
                                                    anyExpanded = swipe.id != null,
                                                    onExpand = { swipe.setOpen(t.id, true) },
                                                    onCollapse = { swipe.close() }
                                                ) {
                                                    TxnRowContent(
                                                        title = txnTitle(t, catById),
                                                        subtitle = txnSubtitle(t, accById, tagMap[t.id].orEmpty()),
                                                        amountCents = displayAmount(t),
                                                        amountColor = amountColor(t),
                                                        bottomRight = txnBottomRight(t, accById),
                                                        tag = txnTag(t),
                                                        badge = { TxnBadge(t, catById) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun HeadCell(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = TypeScale.body, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MonthRow(
    monthKey: String,
    income: Long,
    expense: Long,
    net: Long,
    endBalance: Long,
    opened: Boolean,
    onClick: () -> Unit
) {
    val parts = monthKey.split("-")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(54.dp)) {
            Text(parts.getOrNull(0) ?: "", fontSize = TypeScale.caption, color = Sub)
            Text(
                (parts.getOrNull(1) ?: "").trimStart('0') + " 月",
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "收 " + Money.text(income) + " · 支 " + Money.text(expense),
                fontSize = TypeScale.caption,
                color = Sub2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "净 " + (if (net > 0) "+" else "") + Money.text(net),
                fontSize = TypeScale.caption,
                color = if (net < 0) Expense else Primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                Money.text(endBalance),
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                color = if (endBalance < 0) Expense else Ink
            )
            Spacer(Modifier.height(3.dp))
            Text("月末余额", fontSize = TypeScale.caption, color = Sub)
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            if (opened) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Sub,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * v2.15.1：账户详情页的筛选条（全部 / 支出 / 收入 / 转账）。
 *
 * 只做筛选，不承担记账入口——点了不会跳去记一笔。
 * 「全部」是额外加的：只有三个按钮时，用户一进来看到的不是完整流水，容易以为漏了数据。
 *
 * v2.71.0：整条换成 [GlassSegBar]（底栏同款玻璃 + 会滑的珠子 + 拖拽惯性拉伸）。
 * 以前是 `FieldBg` 槽 + `CardWhite` 色块，切换只是颜色跳一下。
 * 这页背后是页面底色（不是白卡），所以槽色仍传 `FieldBg`，让「槽」的轮廓和原来一致。
 */
@Composable
private fun AccountFilterBar(current: Int, onSelect: (Int) -> Unit) {
    GlassSegBar(
        items = listOf("全部", "支出", "收入", "转账"),
        selected = current.coerceIn(0, 3),
        onSelect = onSelect,
        height = 36.dp,
        fontSize = TypeScale.sub,
        slot = FieldBg
    )
}
