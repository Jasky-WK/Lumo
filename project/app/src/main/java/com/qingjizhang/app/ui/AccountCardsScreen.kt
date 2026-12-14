package com.qingjizhang.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.RecurringEngine
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.AccountCard
import com.qingjizhang.app.ui.components.AccountDeck
import com.qingjizhang.app.ui.components.GlassPageScaffold
import com.qingjizhang.app.ui.components.InlineEmpty
import com.qingjizhang.app.ui.theme.AppMotionLevel
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel

@Composable
fun AccountCardsScreen(vm: AppViewModel, onBack: () -> Unit, onOpenAccount: (Long) -> Unit) {
    val balances by vm.balances.collectAsStateWithLifecycle()
    val visible by vm.visibleAccounts.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val typeList by vm.accountTypes.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    var pickedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val scroll = rememberScrollState()
    val motion = LocalAppMotion.current
    val catById: Map<Long, Category> = remember(categories) { categories.associateBy { it.id } }
    val accountTxnIndex = remember(txns) {
        val first = HashMap<Long, Txn>()
        val total = HashMap<Long, Int>()
        fun record(accountId: Long, txn: Txn) {
            if (accountId == 0L) return
            first.putIfAbsent(accountId, txn)
            total[accountId] = (total[accountId] ?: 0) + 1
        }
        txns.forEach { txn ->
            record(txn.accountId, txn)
            if (txn.type == TxnType.TRANSFER && txn.transferToAccountId != txn.accountId) {
                record(txn.transferToAccountId, txn)
            }
        }
        first to total
    }
    val nextByAccount = remember(rules) {
        val now = System.currentTimeMillis()
        val best = HashMap<Long, Pair<Long, String>>()
        rules.forEach { rule ->
            if (rule.enabled && rule.accountId != 0L) {
                val next = RecurringEngine.nextRun(rule, now)
                if (next != null && (best[rule.accountId]?.first?.let { next < it } != false)) {
                    best[rule.accountId] = next to rule.name
                }
            }
        }
        best.mapValues { "下一笔 " + it.value.second }
    }
    val items = remember(balances, visible, typeList) {
        val visibleIds = visible.map { it.id }.toHashSet()
        val order = typeList.map { it.name }
        balances.filter { it.account.id in visibleIds }
            .sortedBy { balance -> order.indexOf(balance.account.type).takeIf { it >= 0 } ?: Int.MAX_VALUE }
    }
    val ids = remember(items) { items.map { it.account.id } }
    val byId = remember(items) { items.associateBy { it.account.id } }
    val selectedId = pickedId?.takeIf { it in ids }
    val totalCents = remember(items) { items.sumOf { it.balanceCents } }
    BackHandler(enabled = selectedId != null) { pickedId = null }
    LaunchedEffect(selectedId) {
        if (selectedId != null && scroll.value > 0) {
            val duration = when (motion.level) {
                AppMotionLevel.Off -> 0
                AppMotionLevel.Lite -> 200
                else -> 760
            }
            scroll.animateScrollTo(0, tween(durationMillis = duration, easing = CubicBezierEasing(.24f, .65f, .2f, 1f)))
        }
    }
    GlassPageScaffold(title = "卡面", onBack = { if (selectedId != null) pickedId = null else onBack() }) { chromeTop ->
        if (items.isEmpty()) {
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(chromeTop))
                InlineEmpty(Icons.Rounded.AccountBalanceWallet, "当前账本还没有账户", "账户都在「账户」页创建")
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll)
                    .padding(horizontal = 16.dp)
                    .padding(top = chromeTop, bottom = 100.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("合计 " + Money.text(totalCents), fontSize = TypeScale.body, color = Sub)
                    Text(items.size.toString() + " 张卡", fontSize = TypeScale.caption, color = Sub)
                }
                AccountDeck(ids = ids, selectedId = selectedId) { id, height, cardModifier ->
                    val item = byId.getValue(id)
                    AccountCard(
                        account = item.account,
                        balanceCents = item.balanceCents,
                        cardHeight = height,
                        // 收起时只有最上面的卡面完整可见；其余卡只露出色带，
                        // 不应为它们解码完整图片。抽出后只保留当前卡面图片。
                        showImage = selectedId == id || (selectedId == null && id == ids.lastOrNull()),
                        isSelected = selectedId == id,
                        lastTxn = accountTxnIndex.first[id],
                        totalCount = accountTxnIndex.second[id] ?: 0,
                        catById = catById,
                        onSelect = { pickedId = if (selectedId == id) null else id },
                        onOpen = { onOpenAccount(id) },
                        modifier = cardModifier,
                        nextLine = nextByAccount[id]
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        selectedId?.let { "已抽出 · " + byId.getValue(it).account.name } ?: "点击卡片查看完整卡面",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedId != null) {
                        TextButton(onClick = { pickedId = null }) {
                            Text("收回卡片", fontSize = TypeScale.caption)
                        }
                    }
                    Text(
                        ((ids.indexOf(selectedId).takeIf { it >= 0 } ?: 0) + 1).toString().padStart(2, '0') + " / " + ids.size.toString().padStart(2, '0'),
                        fontSize = TypeScale.caption,
                        color = Sub
                    )
                }
            }
        }
    }
}
