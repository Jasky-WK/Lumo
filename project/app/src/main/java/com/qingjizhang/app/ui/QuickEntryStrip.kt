package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.data.BillTemplate
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.ui.components.IconBadge
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Muted
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money

/**
 * v2.97.0 · 首页「随手记」横滑带（对标存根 `quick.dart`）。
 *
 * ## 它是什么
 * 存根的随手记 = 「记住上次的服务 + 金额，一点即记」。我们没有 113 个品牌目录，
 * 但我们有**记账模板**（`bill_template`），语义完全对得上：一条模板就是「一笔常用的账」。
 * 所以这一版是**合并**而不是新造一套数据 —— 随手记就是模板在首页的另一个出口，
 * 在记一笔面板顶部照旧能套用，在设置里也还是同一份列表。
 *
 * ## 为什么放在日牌堆下面
 * 用户 12-09 指定：日牌堆下方、最近五笔上方。牌堆讲「今天」，随手记讲「我现在要记一笔」，
 * 两件事连着；最近五笔是「刚发生什么」，放在它上面才顺手。
 *
 * ## 点击语义
 * [quickReadyIds] 里的模板 = 金额 / 分类 / 账户三样齐全 → 点一下**直接落库**（时间是现在），
 * 顶部弹玻璃提示并给「撤销」；不在里面的（金额留空、分类或账户被删）→ 点一下**退回记一笔面板**，
 * 由用户补齐。绝不替用户猜一个值写进账本。
 */
@Composable
internal fun QuickEntryStrip(
    templates: List<BillTemplate>,
    catById: Map<Long, Category>,
    accById: Map<Long, Account>,
    /** 能一键落库的模板 id（见 [com.qingjizhang.app.data.quickEntryOrNull]） */
    quickReadyIds: Set<Long>,
    onQuickAdd: (BillTemplate) -> Unit,
    onOpenManage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth()) {
        // ---- 标题行：左「随手记 · 点一下就记一笔」，右「编辑 ›」（对标存根截图）----
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .height(36.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "随手记",
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (templates.isEmpty()) "还没有" else "点一下就记一笔",
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(
                Modifier
                    .clip(ContShapes.of(Radius.sm))
                    .clickable { onOpenManage() }
                    // 触摸目标 ≥36dp：整行 36dp 高，视觉上只有一行字
                    .height(36.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (templates.isEmpty()) "添加" else "编辑",
                    fontSize = TypeScale.caption,
                    color = Primary
                )
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = Primary,
                    modifier = Modifier.width(14.dp)
                )
            }
        }

        if (templates.isEmpty()) {
            Text(
                "在记一笔面板顶部点「存为模板」，常用的那几笔就会出现在这里。",
                fontSize = TypeScale.caption,
                color = Muted,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
            )
            return@Column
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(templates, key = { it.id }) { t ->
                QuickEntryCard(
                    template = t,
                    category = catById[t.categoryId],
                    accountName = accById[t.accountId]?.name.orEmpty(),
                    ready = t.id in quickReadyIds,
                    onTap = { onQuickAdd(t) }
                )
            }
        }
    }
}

/**
 * 一张随手记小卡。
 *
 * 形状按存根 07 篇实测的「快速记小卡 18dp」走语义档 [Radius.chip]；
 * 图标底 40dp / 12dp 圆角（同「日期格」那档），不是品牌 logo —— 用户 12-09 已否决品牌图标，
 * 这里用分类自己的图标 + 颜色，认得出是哪一类就够。
 */
@Composable
private fun QuickEntryCard(
    template: BillTemplate,
    category: Category?,
    accountName: String,
    ready: Boolean,
    onTap: () -> Unit
) {
    val color = categoryColor(category, template.name)
    Row(
        Modifier
            .widthIn(min = 148.dp, max = 230.dp)
            .clip(ContShapes.of(Radius.chip))
            .background(CardWhite)
            .clickable { onTap() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(
            categoryIcon(category, template.name) ?: Icons.Rounded.Bookmark,
            color,
            size = 40.dp,
            iconSize = 20.dp,
            radius = Radius.cell
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                template.name,
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                quickSubtitle(template, accountName, ready),
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 第二行：金额 · 账户（存根截图里就是「¥15.90 · 微信」这一行）。
 *
 * 不能一键记的那几条不写金额 —— 写出来会让人以为点一下就记了，其实会打开面板。
 */
private fun quickSubtitle(t: BillTemplate, accountName: String, ready: Boolean): String = when {
    !ready && t.amountCents <= 0L -> "点一下补金额"
    !ready -> "点一下重选分类或账户"
    accountName.isBlank() -> "¥" + Money.text(t.amountCents)
    else -> "¥" + Money.text(t.amountCents) + " · " + accountName
}
