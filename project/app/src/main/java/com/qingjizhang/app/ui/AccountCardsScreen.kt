package com.qingjizhang.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.RecurringEngine
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.ui.components.AccountCard
import com.qingjizhang.app.ui.components.AccountCardMode
import com.qingjizhang.app.ui.components.AccountDeck
import com.qingjizhang.app.ui.components.GlassPageScaffold
import com.qingjizhang.app.ui.components.InlineEmpty
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import kotlin.math.abs

/**
 * 卡面页（v2.91.0 建，v2.99.0 按存根 12-09 录屏复刻）。
 *
 * ## 为什么单独开一页
 * 账户页的职责是「一眼看清偿付能力」：一行一个账户、名称 + 余额，两秒扫完。
 * 整叠卡（卡面 228dp、只露 76dp、点开抽出来）是另一种读法 —— 好看、好玩，
 * 但一屏只读得到四个卡头，压在账户页上就把它变成了置物架。
 * 所以两件事分开：账户页保持简洁列表，想看卡就进这一页。
 *
 * ## 这一页对标存根的钱包页
 * - 整页**一叠**，不分组，按「账户类型顺序 → 用户排序」铺下来；
 * - 点任意一张：它顶边钉住、往下长到整卡高，其余压成 12dp 色带（整摞内缩 17dp、四角圆），
 *   堆底那张留一个头；展开卡与色带摞之间留 12dp；
 * - 展开后拖动卡片，卡面跟手俯仰（yaw + pitch，松手回正）；
 * - 再点收回；点展开卡底部的「明细 ›」进账户详情。
 *
 * 抽出**在同一时刻只有一张**。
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
    val typeList by vm.accountTypes.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()

    /** 被抽出的那张卡；null = 全部收在牌堆里 */
    var pickedId by remember { mutableStateOf<Long?>(null) }

    val catById: Map<Long, Category> = remember(categories) { categories.associateBy { it.id } }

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
     * 展开卡右侧那行「下一笔 xx」（存根同款）：这个账户上最早要扣的那条周期账单。
     * 没有周期账单就不给这行，卡里退回「共 N 笔」。
     */
    val nextByAccount: Map<Long, String> = remember(rules) {
        val now = System.currentTimeMillis()
        val best = HashMap<Long, Pair<Long, String>>()
        rules.forEach { r ->
            if (!r.enabled || r.accountId == 0L) return@forEach
            val next = RecurringEngine.nextRun(r, now) ?: return@forEach
            val cur = best[r.accountId]
            if (cur == null || next < cur.first) best[r.accountId] = next to r.name
        }
        best.mapValues { "下一笔 " + it.value.second }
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

    // 卡堆视差：展开那张跟着手指转。**方向锁定**：横向占优才接管（纵向留给页面滚动），
    // 接管之后 x / y 两个分量都跟 —— yaw 看横向位移，pitch 看纵向位移（v2.99.0 补上）。
    val deckMotion = LocalAppMotion.current
    var yawRaw by remember { mutableFloatStateOf(0f) }
    var pitchRaw by remember { mutableFloatStateOf(0f) }
    // 换一张 / 收回时归零，否则下一张卡一出来就是歪的
    LaunchedEffect(pickedId) { yawRaw = 0f; pitchRaw = 0f }
    val cardYaw by animateFloatAsState(yawRaw, deckMotion.deckExpand(), label = "cardYaw")
    val cardPitch by animateFloatAsState(pitchRaw, deckMotion.deckExpand(), label = "cardPitch")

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
                // 色带摞的最上一条：只有它圆上沿，整摞四角才是圆的（存根那摞色带四角是圆的）
                val firstOther = items.indices.firstOrNull { it != pickedIndex } ?: -1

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
                        // 点卡 = 抽出 / 收回。色带（Strip）不给点击：它只有 12dp 高，
                        // 让它可点等于在两张卡之间埋一排 12dp 的雷
                        val interaction = remember(id) { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        // 一叠只在最上沿和最下沿圆角，中间接缝走直角 ——
                        // 否则相邻两卡各挖两个月牙，看着就是「卡与卡之间有缝」
                        val cornerTop = when {
                            pickedIndex < 0 -> i == 0
                            i == pickedIndex -> true
                            i == firstOther -> true
                            else -> false
                        }
                        val cornerBottom = when {
                            pickedIndex < 0 -> i == items.lastIndex
                            i == pickedIndex -> true
                            i == lastOther -> true
                            else -> false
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
                                // 视差只给展开那张。方向锁定：横向占优才接管，
                                // 接管后 x / y 都跟（yaw + pitch）；纵向占优一律不 consume，页面照常滚
                                .then(
                                    if (mode == AccountCardMode.Full) Modifier.pointerInput(id) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val slop = viewConfiguration.touchSlop
                                            var locked: Boolean? = null
                                            var last = down.position
                                            var totalX = 0f
                                            var totalY = 0f
                                            while (true) {
                                                val ev = awaitPointerEvent()
                                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                                val dx = ch.position.x - last.x
                                                val dy = ch.position.y - last.y
                                                last = ch.position
                                                totalX += dx
                                                totalY += dy
                                                if (locked == null &&
                                                    (abs(totalX) > slop || abs(totalY) > slop)
                                                ) {
                                                    locked = abs(totalX) > abs(totalY)
                                                }
                                                if (locked == true) {
                                                    ch.consume()
                                                    val wpx = size.width.coerceAtLeast(1)
                                                    val hpx = size.height.coerceAtLeast(1)
                                                    // 角度压到 ±7°，再大四角会被卡堆的 clipToBounds 切掉
                                                    yawRaw = (yawRaw + dx / wpx * 30f).coerceIn(-7f, 7f)
                                                    pitchRaw = (pitchRaw + dy / hpx * 30f).coerceIn(-7f, 7f)
                                                }
                                                if (!ch.pressed) break
                                            }
                                            // 松手回正（animateFloatAsState 负责把这一下做成弹簧）
                                            if (locked == true) { yawRaw = 0f; pitchRaw = 0f }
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
                                onOpen = { onOpenAccount(id) },
                                // 只有首屏几张错峰扫光，后面的扫了也看不到（首屏就已经扫完）
                                gleamIndex = if (i < 8) i else -1,
                                pressed = pressed,
                                tiltYaw = if (mode == AccountCardMode.Full) cardYaw else 0f,
                                tiltPitch = if (mode == AccountCardMode.Full) cardPitch else 0f,
                                cornerTop = cornerTop,
                                cornerBottom = cornerBottom,
                                nextLine = nextByAccount[id]
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}
