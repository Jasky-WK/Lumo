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
 * 卡面页（v2.91.0 建，v2.99.0 按存根 12-09 录屏复刻，**v3.0.1 改成「大卡 + 卡堆」两层**）。
 *
 * ## 为什么单独开一页
 * 账户页的职责是「一眼看清偿付能力」：一行一个账户、名称 + 余额，两秒扫完。
 * 整叠卡（卡面 228dp、只露 76dp、点开抽出来）是另一种读法 —— 好看、好玩，
 * 但一屏只读得到四个卡头，压在账户页上就把它变成了置物架。
 * 所以两件事分开：账户页保持简洁列表，想看卡就进这一页。
 *
 * ## 这一页对标存根的钱包页（v3.0.1 修正形态）
 * 10 篇 §4 实测：存根滚到顶时，**当前选中的那张卡单独完整展示**，下面才是卡堆。
 * v2.99 我们做的是「原地抽出一张、其余压成 12dp 色带」，那不是存根的形态 ——
 * 存根的大卡是**常驻**的，卡堆永远在它下面、永远露 76dp。
 *
 * 现在：
 * - 顶部一张**大卡**（[AccountCardMode.Full]，含余额 / 状态 / 下一笔 / 最近一笔）；
 * - 下面一叠**卡头**（[AccountCardMode.Head]，每张露 76dp），点哪张哪张升为大卡；
 * - 大卡跟手俯仰（yaw + pitch，松手回正），点「明细 ›」进账户详情。
 *
 * ## 顺带解决的性能问题
 * v2.92 起的「卡面页卡顿」最后一条是「19 张卡全量组合驻留」。改成两层之后，
 * 整页只有 **1 张 Full + N 张 Head**（Head 只画 76dp、不读卡面图、不跑扫光），
 * 组合成本与「19 张整卡」不是一个量级，所以不需要再改 `LazyColumn`。
 *
 * ## 与 313dp 的差异（有意为之）
 * 存根的大卡高约 313dp = 卡面 228 + 85 的独立信息区。我们的 228 卡面里**已经**
 * 装了余额、状态胶囊、「下一笔 xx」和底部最近一笔（v2.99 就并进去了），
 * 再单独拉一条 85dp 的信息区等于同一份信息写两遍。所以这里保持 228。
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

    /** 当前展示在大卡上的账户；null = 还没点过，默认第一张 */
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
     * 大卡右侧那行「下一笔 xx」（存根同款）：这个账户上最早要扣的那条周期账单。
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

    // 当前大卡：点过就用点的，没点过就第一张。账户被删 / 被隐藏时自动回到第一张
    val currentIndex = items.indexOfFirst { it.account.id == pickedId }
        .let { if (it >= 0) it else 0 }
    val current = items.getOrNull(currentIndex)
    // 卡堆里去掉当前这张 —— 同一张卡不该同时以大卡和卡头出现两次
    val rest = remember(items, currentIndex) {
        if (current == null) emptyList() else items.filterIndexed { i, _ -> i != currentIndex }
    }

    // 视差：**方向锁定**，横向占优才接管（纵向留给页面滚动），接管之后 x / y 都跟
    val deckMotion = LocalAppMotion.current
    var yawRaw by remember { mutableFloatStateOf(0f) }
    var pitchRaw by remember { mutableFloatStateOf(0f) }
    // 换一张时归零，否则下一张卡一出来就是歪的
    LaunchedEffect(currentIndex) { yawRaw = 0f; pitchRaw = 0f }
    val cardYaw by animateFloatAsState(yawRaw, deckMotion.deckExpand(), label = "cardYaw")
    val cardPitch by animateFloatAsState(pitchRaw, deckMotion.deckExpand(), label = "cardPitch")

    GlassPageScaffold(title = "卡面", onBack = onBack) { chromeTop ->
        if (items.isEmpty() || current == null) {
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

                // ---------- 第一层：当前卡（大） ----------
                val interaction = remember(current.account.id) { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .pointerInput(current.account.id) {
                            // 视差只给这张大卡。方向锁定：横向占优才接管，
                            // 接管后 x / y 都跟（yaw + pitch）；纵向占优一律不 consume，页面照常滚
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
                                        // 角度压到 ±7°，再大四角会被裁掉
                                        yawRaw = (yawRaw + dx / wpx * 30f).coerceIn(-7f, 7f)
                                        pitchRaw = (pitchRaw + dy / hpx * 30f).coerceIn(-7f, 7f)
                                    }
                                    if (!ch.pressed) break
                                }
                                // 松手回正（animateFloatAsState 负责把这一下做成弹簧）
                                if (locked == true) { yawRaw = 0f; pitchRaw = 0f }
                            }
                        }
                ) {
                    key(current.account.id) {
                        AccountCard(
                            account = current.account,
                            balanceCents = current.balanceCents,
                            mode = AccountCardMode.Full,
                            lastTxn = accountTxnIndex.first[current.account.id],
                            totalCount = accountTxnIndex.second[current.account.id] ?: 0,
                            catById = catById,
                            onOpen = { onOpenAccount(current.account.id) },
                            // 只有首屏几张错峰扫光，后面的扫了也看不到
                            gleamIndex = currentIndex.takeIf { it < 8 } ?: -1,
                            pressed = pressed,
                            tiltYaw = cardYaw,
                            tiltPitch = cardPitch,
                            cornerTop = true,
                            cornerBottom = true,
                            nextLine = nextByAccount[current.account.id]
                        )
                    }
                }

                // ---------- 第二层：卡堆（其余卡，只露 76 的卡头） ----------
                if (rest.isNotEmpty()) {
                    AccountDeck(count = rest.size, selected = null) {
                        rest.forEachIndexed { i, ab ->
                            key(ab.account.id) {
                                val id = ab.account.id
                                val rowInteraction = remember(id) { MutableInteractionSource() }
                                val rowPressed by rowInteraction.collectIsPressedAsState()
                                // 收起态：只有整摞最上沿和最下沿圆角，中间接缝走直角
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            interactionSource = rowInteraction,
                                            indication = null
                                        ) { pickedId = id }
                                ) {
                                    AccountCard(
                                        account = ab.account,
                                        balanceCents = ab.balanceCents,
                                        mode = AccountCardMode.Head,
                                        lastTxn = accountTxnIndex.first[id],
                                        totalCount = accountTxnIndex.second[id] ?: 0,
                                        catById = catById,
                                        onOpen = { onOpenAccount(id) },
                                        gleamIndex = if (i < 8) i else -1,
                                        pressed = rowPressed,
                                        cornerTop = i == 0,
                                        cornerBottom = i == rest.lastIndex,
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
}
