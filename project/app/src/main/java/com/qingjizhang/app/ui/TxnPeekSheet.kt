package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.IconAction
import com.qingjizhang.app.ui.components.InlineEmpty
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.StatsCaliber
import com.qingjizhang.app.vm.TxnListSpec
import com.qingjizhang.app.vm.buildScopeSummary
import com.qingjizhang.app.ui.theme.ContShapes

/** 面板里最多先显示几笔（再多也没人在这里翻，留给整页） */
private const val PEEK_LIMIT = 20

/**
 * 下钻预览面板（v2.40.0 · 总清单 §5.4「下钻减重」）。
 *
 * ### 以前的问题
 *
 * 总览里点任何图例 / 表格行 / 洞察条目，都会**整页跳走**到明细页。用户看完那几笔
 * 想回到刚才那张图，得按返回、再重新滚到位置、再确认还在原来的区间上 —— 一次下钻
 * 换来一次上下文重建。月份对比时来来回回点，体验最差。
 *
 * ### 现在的做法
 *
 * 先在本页弹一个玻璃浮层（[com.qingjizhang.app.ui.components.GlassOverlay]）：
 * 合计 + 前 20 笔，够判断「这个分类是不是我要看的」。真要逐笔整理，
 * 底部「查看全部 N 笔」再跳整页 —— 减重不等于砍功能。
 *
 * 纯展示、无输入框，符合玻璃浮层第⑦条铁律。宿主是总览页（主窗口），层级没问题。
 */
@Composable
internal fun TxnPeekBody(
    vm: AppViewModel,
    spec: TxnListSpec,
    onOpenTxn: (Long) -> Unit,
    onOpenFull: () -> Unit,
    onClose: () -> Unit
) {
    val txns by vm.txns.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val tagMap by vm.txnTagMap.collectAsStateWithLifecycle()

    val catById = remember(categories) { categories.associateBy { it.id } }
    // v2.53.0：含回收站账户，已删账户显示「名字（已删除）」而不是一句「已删除账户」
    val accById by vm.accountById.collectAsStateWithLifecycle()

    // 与明细页同一套谓词 + 同一份汇总（v2.86.0：两处各算一遍就会出现
    // 「面板 12 笔、点进整页变 9 笔」「小计加起来和大卡片差几百块」）
    val statsExcluded by vm.statsExcludedAccountIds.collectAsStateWithLifecycle()
    val refundAsIncome by vm.refundAsIncome.collectAsStateWithLifecycle()
    val caliber = remember(refundAsIncome) { StatsCaliber(refundAsIncome) }
    val summary = remember(txns, spec, catById, tagMap, statsExcluded, caliber) {
        buildScopeSummary(
            txns = txns,
            spec = spec,
            catById = catById,
            tagMap = tagMap,
            excludedAccountIds = statsExcluded,
            caliber = caliber,
            filter = spec.filter
        )
    }
    val list = remember(summary) { summary.rows.sortedByDescending { it.dateMillis } }
    val income = summary.incomeCents
    val expense = summary.expenseCents

    // ---- 标题行 ----
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                spec.title,
                fontSize = TypeScale.title,
                fontWeight = FontWeight.Bold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (spec.subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    spec.subtitle,
                    fontSize = TypeScale.caption,
                    color = Sub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconAction(Icons.Rounded.Close, onClose, tint = Sub, size = 18.dp)
    }

    Spacer(Modifier.height(12.dp))

    // ---- 合计 ----
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("合计", fontSize = TypeScale.caption, color = Sub)
            Spacer(Modifier.height(2.dp))
            Text(
                if (spec.lendOnly) Money.text(expense - income) else Money.text(income - expense),
                fontSize = TypeScale.large,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
        }
        PeekStat("收入", "+" + Money.text(income), Income)
        Spacer(Modifier.width(14.dp))
        PeekStat("支出", "-" + Money.text(expense), Expense)
        Spacer(Modifier.width(14.dp))
        PeekStat("笔数", "${summary.count}", Ink)
    }

    Spacer(Modifier.height(14.dp))

    if (list.isEmpty()) {
        // v2.73.0：面板内空态统一走 InlineEmpty（原来是手写的一行灰字）
        InlineEmpty(Icons.Rounded.ReceiptLong, "这个条件下还没有账单", "换个筛选条件试试")
        return
    }

    // ---- 前 N 笔 ----
    list.take(PEEK_LIMIT).forEachIndexed { index, t ->
        val catName = catTitleName(catById[t.categoryId], catById) ?: "未分类"
        // v2.53.0：走统一解析，已删账户显示「名字（已删除）」而不是空白
        val accName = accountLabel(accById, t.accountId)
        val tail = listOfNotNull(
            t.merchant.takeIf { it.isNotBlank() },
            t.note.takeIf { it.isNotBlank() },
            accName.takeIf { it.isNotBlank() && spec.accountId == 0L }
        ).joinToString(" · ")
        Row(
            Modifier
                .fillMaxWidth()
                .clip(ContShapes.of(Radius.md))
                .clickable { onOpenTxn(t.id) }
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(catStyle(catName).color)
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    catName,
                    fontSize = TypeScale.sub,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (tail.isNotBlank()) {
                    Text(
                        tail,
                        fontSize = TypeScale.caption,
                        color = Sub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    when (t.type) {
                        TxnType.EXPENSE -> "-" + Money.text(Repository.effectiveCents(t))
                        TxnType.INCOME -> "+" + Money.text(Repository.effectiveCents(t))
                        else -> Money.text(Repository.effectiveCents(t))
                    },
                    fontSize = TypeScale.sub,
                    fontWeight = FontWeight.Bold,
                    color = when (t.type) {
                        TxnType.EXPENSE -> Expense
                        TxnType.INCOME -> Income
                        else -> Sub2
                    }
                )
                Text(
                    DateFmt.isoDate(t.dateMillis).takeLast(5),
                    fontSize = TypeScale.caption,
                    color = Muted2
                )
            }
        }
        if (index != list.take(PEEK_LIMIT).lastIndex) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .height(1.dp)
                    .background(Line.copy(alpha = 0.6f))
            )
        }
    }

    if (list.size > PEEK_LIMIT) {
        Spacer(Modifier.height(10.dp))
        Text(
            "只显示最近 $PEEK_LIMIT 笔，共 ${summary.count} 笔",
            fontSize = TypeScale.caption,
            color = Muted2,
            modifier = Modifier.padding(start = 6.dp)
        )
    }

    Spacer(Modifier.height(12.dp))

    // ---- 看全部 ----
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.md))
            .background(PrimaryBg)
            .clickable { onOpenFull() }
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.ReceiptLong, null, tint = Primary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            "查看全部 ${summary.count} 笔",
            fontSize = TypeScale.sub,
            fontWeight = FontWeight.SemiBold,
            color = Primary
        )
    }
}

@Composable
private fun PeekStat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.End) {
        Text(label, fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = TypeScale.sub, fontWeight = FontWeight.Bold, color = color)
    }
}
