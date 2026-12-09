package com.qingjizhang.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.InvestLogic
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.ui.components.AccountCard
import com.qingjizhang.app.ui.components.AccountCardMode
import com.qingjizhang.app.ui.components.AccountDeck
import com.qingjizhang.app.ui.components.GlassPageScaffold
import com.qingjizhang.app.ui.components.InlineEmpty
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel

/**
 * 卡面页（v2.91.0）。
 *
 * ## 为什么单独开一页
 * 账户页的职责是「一眼看清偿付能力」：一行一个账户、名称 + 余额，两秒扫完。
 * 整叠卡（卡面 228dp、只露 76dp、点开抽出来）是另一种读法 —— 好看、好玩，
 * 但一屏只读得到四个卡头，压在账户页上就把它变成了置物架。
 * 所以两件事分开：账户页保持简洁列表，想看卡就进这一页。
 *
 * ## 这一页完全对标存根的钱包页
 * - 整页**一叠**，不分组，按「账户类型顺序 → 用户排序」铺下来；
 * - 点任意一张：它顶边钉住、往下长到整卡高，其余压成 12dp 色带，堆底那张留一个头；
 * - 展开后左右拖动卡片，卡面会跟手俯仰（视差，松手回正）；
 * - 再点收回；点展开卡底部的「明细 ›」进账户详情。
 *
 * 抽出**在同一时刻只有一张**，和账户页 v2.90 时期的语义一致。
 */
@Composable
fun AccountCardsScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenAccount: (Long) -> Unit
) {
    val balances by vm.balances.collectAsStateWithLifecycle()
    val visible by vm.visibleAccounts.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val holdings by vm.holdings.collectAsStateWithLifecycle()
    val typeList by vm.accountTypes.collectAsStateWithLifecycle()

    /** 被抽出的那张卡；null = 全部收在牌堆里 */
    var pickedId by remember { mutableStateOf<Long?>(null) }

    val catById: Map<Long, Category> = remember(categories) { categories.associateBy { it.id } }

    /** 持仓按账户分组一次，别在 forEach 里对每张卡各 filter 一遍（19 × N） */
    val holdingsByAccount = remember(holdings) { holdings.groupBy { it.accountId } }

    /**
     * 每个账户的「最近一笔」+「总笔数」。
     *
     * `vm.txns` 的 SQL 已经是 `ORDER BY dateMillis DESC, id DESC`，第一次撞见的就是最近一笔。
     * 19 个账户各查一次库就是 19 次全表扫，这里是**一次** O(n) 遍历。
     */
    val accountTxnIndex: Pair<HashMap<Long, Txn>, HashMap<Long, Int>> = remember(txns) {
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

    /**
     * 卡堆顺序：先按账本的类型顺序，再保持账户自己的排序。
     *
     * `sortedBy` 是稳定排序，所以同一类型内部仍是用户拖动过的顺序。
     * 类型对不上的账户（跨账本共用、在别的账本被改过名）排到最后，不会被吞掉。
     */
    val items = remember(balances, visible, typeList) {
        val visIds = visible.map { it.id }.toHashSet()
        val order = typeList.map { it.name }
        balances
            .filter { it.account.id in visIds }
            .sortedBy { ab -> order.indexOf(ab.account.type).let { if (it < 0) Int.MAX_VALUE else it } }
    }

    val totalCents = remember(items) { items.sumOf { it.balanceCents } }

    // v2.94 卡堆视差：展开那张跟着手指左右翻（只接管**水平**拖动，纵向滚动仍归页面）。
    // 角度用 raw 值直接喂动画：拖动时跟手、松手回正，不需要在 pointerInput 里起协程。
    val deckMotion = LocalAppMotion.current
    var yawRaw by remember { mutableFloatStateOf(0f) }
    // 换一张 / 收回时归零，否则下一张卡一出来就是歪的
    LaunchedEffect(pickedId) { yawRaw = 0f }
    val cardYaw by animateFloatAsState(yawRaw, deckMotion.deckExpand(), label = "cardYaw")

    GlassPageScaffold(title = "卡面", onBack = onBack) { chromeTop ->
        if (items.isEmpty()) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.padding(top = chromeTop))
                InlineEmpty(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    title = "当前账本还没有账户",
                    hint = "账户都在「账户」页创建"
                )
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    // 左右各 16 = 卡宽 361（存根实测卡宽就是屏宽 −32），
                    // 配 Deck.CardH 228 正好是 1.586 —— 和详情页卡面同尺寸
                    .padding(horizontal = 16.dp)
                    .padding(top = chromeTop, bottom = 100.dp)
            ) {
                Text(
                    "${items.size} 张卡 · 合计 " + Money.text(totalCents),
                    fontSize = TypeScale.caption,
                    color = Sub,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 10.dp)
                )

                val pickedIndex = items.indexOfFirst { it.account.id == pickedId }
                // 抽出时「堆底那张」仍要露 76dp 的头，让人看得出这一叠还剩几张；
                // 它必须是「除选中项之外的最后一张」，不是 items.last()
                val lastOther = items.indices.lastOrNull { it != pickedIndex } ?: -1

                AccountDeck(
                    count = items.size,
                    selected = pickedIndex.takeIf { it >= 0 }
                ) {
                    items.forEachIndexed { i, ab ->
                        key(ab.account.id) {
                        val id = ab.account.id
                        val mode = when {
                            pickedIndex < 0 -> AccountCardMode.Head
                            i == pickedIndex -> AccountCardMode.Full
                            i == lastOther -> AccountCardMode.Head
                            else -> AccountCardMode.Strip
                        }
                        // 卡面状态标签：业务判断留在页面，卡里只管画
                        val myHoldings = if (ab.account.isInvest) {
                            holdingsByAccount[id].orEmpty()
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
                        // 点卡 = 抽出 / 收回。色带（Strip）不给点击：它只有 12dp 高，
                        // 让它可点等于在两张卡之间埋一排 12dp 的雷
                        val interaction = remember(id) { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        // v2.96.0：一叠只在最上沿和最下沿圆角，中间接缝走直角 ——
                        // 否则相邻两卡各挖两个月牙，看着就是「卡与卡之间有缝」
                        val cornerTop = when {
                            pickedIndex < 0 -> i == 0
                            i == pickedIndex -> true
                            else -> false
                        }
                        val cornerBottom = when {
                            pickedIndex < 0 -> i == items.lastIndex
                            i == pickedIndex -> true
                            else -> i == lastOther
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .then(
                                    if (mode == AccountCardMode.Strip) Modifier
                                    else Modifier.clickable(
                                        interactionSource = interaction,
                                        indication = null
                                    ) {
                                        pickedId = if (pickedId == id) null else id
                                    }
                                )
                                // 视差只给展开那张：横向拖 = 左右转，松手回正。
                                // 角度压到 ±7°，再大四角会被卡堆的 clipToBounds 切掉
                                .then(
                                    if (mode == AccountCardMode.Full) Modifier.pointerInput(id) {
                                        // ⚠️ onHorizontalDrag 的第二参是 Float（水平位移），不是 Offset
                                        detectHorizontalDragGestures(
                                            onDragEnd = { yawRaw = 0f },
                                            onDragCancel = { yawRaw = 0f }
                                        ) { change: PointerInputChange, dragAmount: Float ->
                                            change.consume()
                                            val wpx = size.width.coerceAtLeast(1)
                                            yawRaw = (yawRaw + dragAmount / wpx * 30f).coerceIn(-7f, 7f)
                                        }
                                    } else Modifier
                                )
                        ) {
                            AccountCard(
                                account = ab.account,
                                balanceCents = ab.balanceCents,
                                mode = mode,
                                lastTxn = accountTxnIndex.first[id],
                                totalCount = accountTxnIndex.second[id] ?: 0,
                                catById = catById,
                                tags = tags,
                                onOpen = { onOpenAccount(id) },
                                // 只有首屏几张错峰扫光，后面的扫了也看不到（首屏就已经扫完）
                                gleamIndex = if (i < 8) i else -1,
                                pressed = pressed,
                                tiltYaw = if (mode == AccountCardMode.Full) cardYaw else 0f,
                                cornerTop = cornerTop,
                                cornerBottom = cornerBottom
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}
