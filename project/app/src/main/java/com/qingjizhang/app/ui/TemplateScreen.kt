package com.qingjizhang.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.BillTemplate
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.deleteTemplate
import com.qingjizhang.app.vm.toggleTemplatePinned

/**
 * 记账模板管理（v2.42.0 · §8.6，v2.50.0 改为可编辑）。
 *
 * ## 新建入口仍然不在这里
 * 模板的内容就是「一笔账」，在空白表单里从零填分类、账户、备注等于重记一遍，
 * 而且填的时候看不到实际效果。所以**新建**只能在记一笔面板里「存为模板」——
 * 用户刚记完那笔，字段都是对的，点一下就存下来。
 *
 * ## 但编辑必须完整（v2.50.0）
 * v2.42.0 只允许改名字和金额，理由写在当时的注释里：「分类 / 账户是『这个模板之所以是它』的部分」。
 * 真用起来这个理由站不住 —— 换一张卡付房租、把「不计入预算」补上、给模板加个标签，
 * 每一件都只能「删了重存」，而重存又要求你把那笔账先记一遍。模板于是变成了易耗品。
 *
 * 现在点一行直接进**记账面板**去改：分类树、账户、标签多选、口径开关、退款手续费优惠
 * 那里本来就齐全，另写一套编辑表单只会两边都难用。保存写回 `bill_template`，
 * 不写账单、不动余额 —— 面板顶部会明写「只改模板，不影响已记的账」。
 */
@Composable
internal fun TemplateScreen(vm: AppViewModel, onBack: () -> Unit) {
    val templates by vm.templates.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val catName = remember(categories) { categories.associate { it.id to it.name } }
    val accName = remember(accounts) { accounts.associate { it.id to it.name } }

    // 编辑：直接复用记一笔面板（见类注释）
    var editing by remember { mutableStateOf<BillTemplate?>(null) }
    var deleting by remember { mutableStateOf<BillTemplate?>(null) }

    deleting?.let { t ->
        ConfirmDialog(
            title = "删除模板「${t.name}」？",
            text = "只删除这个模板，已经记过的账单不受任何影响。",
            confirmText = "删除",
            danger = true,
            onConfirm = { vm.deleteTemplate(t); deleting = null },
            onDismiss = { deleting = null }
        )
    }

    editing?.let { t ->
        AddEntrySheet(
            vm = vm,
            request = AddSheetRequest(editingTemplate = t),
            onDismiss = { editing = null }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item {
            BackTopBar(title = "记账模板", onBack = onBack) {
                Text(
                    "${templates.size} 个",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    modifier = Modifier.padding(end = 10.dp)
                )
            }
        }

        item {
            Column(Modifier.padding(horizontal = 14.dp)) {
                TipBanner(
                    text = "点某一行可以改它的全部内容：金额、分类、账户、商家、标签、" +
                        "「不计入收支 / 预算」以及退款、手续费、优惠。改模板不会影响已经记过的账。",
                    icon = Icons.Rounded.Bookmark
                )
                Spacer(Modifier.height(14.dp))
            }
        }

        if (templates.isEmpty()) {
            item {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    CardBox {
                        Column(Modifier.padding(16.dp)) {
                            Text("还没有模板", fontSize = TypeScale.body, color = Ink)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "每月固定那几笔（房租、话费、通勤卡充值）最适合做成模板，" +
                                    "以后在面板顶部点一下就把字段填好，只剩金额要确认。\n" +
                                    "新建方式：记好一笔后点面板顶部的「存为模板」。",
                                fontSize = TypeScale.caption,
                                color = Sub,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }
        } else {
            item {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    SectionTitle("全部（${templates.size}）")
                    CardBox {
                        Column {
                            templates.forEachIndexed { i, t ->
                                if (i > 0) RowDivider()
                                TemplateRow(
                                    template = t,
                                    subtitle = subtitleOf(t, catName, accName),
                                    onEdit = { editing = t },
                                    onPin = { vm.toggleTemplatePinned(t) },
                                    onDelete = { deleting = t }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "排序：置顶 → 用得多的 → 新建的。套用过一次的模板会自动往前排，" +
                            "不用手动拖。编辑模板不计入使用次数。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * 副标题：类型 · 金额 · 分类 · 账户 · 商家 · 标签 · 口径。
 *
 * v2.50.0：把「不计入收支 / 不计入预算」也写出来。这两个开关现在是模板的一部分，
 * 但它们在列表里看不见的话，用户会以为模板只记住了金额 —— 于是又去面板里重拨一遍。
 */
private fun subtitleOf(
    t: BillTemplate,
    catName: Map<Long, String>,
    accName: Map<Long, String>
): String = buildList {
    add(if (t.type == TxnType.INCOME) "收入" else "支出")
    if (t.amountCents > 0L) add("¥" + Money.text(t.amountCents))
    catName[t.categoryId]?.let { add(it) }
    accName[t.accountId]?.let { add(it) }
    if (t.merchant.isNotBlank()) add(t.merchant)
    if (t.tagIdsCsv.isNotBlank()) add("标签")
    if (t.excludeFromStats) add("不计收支")
    if (t.excludeFromBudget) add("不计预算")
}.joinToString(" · ")

@Composable
private fun TemplateRow(
    template: BillTemplate,
    subtitle: String,
    onEdit: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onEdit() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(
            Icons.Rounded.Bookmark,
            if (template.pinned) Primary else Sub,
            size = 32.dp,
            iconSize = 15.dp,
            radius = 11.dp
        )
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    template.name,
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (template.pinned) {
                    Spacer(Modifier.width(5.dp))
                    Text("置顶", fontSize = TypeScale.caption, color = Primary)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle,
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // 不再单独放一个「改金额」的图标：金额是编辑面板里的第一项，
        // 两个入口做同一件事只会让人多点一次
        IconAction(
            Icons.Rounded.PushPin,
            onPin,
            tint = if (template.pinned) Primary else Sub,
            size = 17.dp,
            contentDescription = if (template.pinned) "取消置顶" else "置顶"
        )
        IconAction(
            Icons.Rounded.Delete,
            onDelete,
            tint = Expense,
            size = 17.dp,
            contentDescription = "删除模板"
        )
    }
}
