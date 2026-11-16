package com.qingjizhang.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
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
import com.qingjizhang.app.vm.saveTemplate
import com.qingjizhang.app.vm.toggleTemplatePinned

/**
 * 记账模板管理（v2.42.0 · §8.6）。
 *
 * ## 为什么新建入口不在这里
 * 模板的内容就是「一笔账」，在空白表单里从零填分类、账户、备注，等于重记一遍账，
 * 而且填的时候看不到实际效果。所以**新建只能在记一笔面板里「存为模板」** ——
 * 用户刚记完那笔，字段都是对的，点一下就存下来。这个页面负责的是之后的整理：
 * 改名、置顶、改默认金额、删掉不再用的。
 *
 * ## 为什么不能改类型 / 分类 / 账户
 * 那些是「这个模板之所以是它」的部分。要换分类就重新存一个模板 —— 比在这里做一套
 * 完整的记账表单（分类树、账户余额、标签多选）轻得多，也不会让页面变成第二个记一笔。
 */
@Composable
internal fun TemplateScreen(vm: AppViewModel, onBack: () -> Unit) {
    val templates by vm.templates.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val catName = remember(categories) { categories.associate { it.id to it.name } }
    val accName = remember(accounts) { accounts.associate { it.id to it.name } }

    var renaming by remember { mutableStateOf<BillTemplate?>(null) }
    var editingAmount by remember { mutableStateOf<BillTemplate?>(null) }
    var deleting by remember { mutableStateOf<BillTemplate?>(null) }

    renaming?.let { t ->
        InputDialog(
            title = "重命名模板",
            initial = t.name,
            label = "只要改显示名，模板里的金额、分类、账户都不变。",
            onConfirm = { newName ->
                if (newName.isNotBlank()) vm.saveTemplate(t.copy(name = newName.trim()), isNew = false)
                renaming = null
            },
            onDismiss = { renaming = null }
        )
    }
    editingAmount?.let { t ->
        InputDialog(
            title = "模板默认金额",
            initial = if (t.amountCents > 0L) Money.text(t.amountCents).replace(",", "") else "",
            label = "留空表示套用模板时金额要自己输。",
            numberOnly = true,
            onConfirm = { text ->
                val cents = Money.parse(text.trim().replace(",", "")) ?: 0L
                vm.saveTemplate(t.copy(amountCents = cents), isNew = false)
                editingAmount = null
            },
            onDismiss = { editingAmount = null }
        )
    }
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
                    text = "模板在「记一笔」面板顶部。新建方式：记好一笔后点面板里的「存为模板」，" +
                        "金额、分类、账户、备注、商家与标签都会记住；日期不存，套用永远是今天。",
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
                                    "以后在面板顶部点一下就把字段填好，只剩金额要确认。",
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
                                    onRename = { renaming = t },
                                    onAmount = { editingAmount = t },
                                    onPin = { vm.toggleTemplatePinned(t) },
                                    onDelete = { deleting = t }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "排序：置顶 → 用得多的 → 新建的。套用过一次的模板会自动往前排，" +
                            "不用手动拖。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

/** 副标题：支出/收入 · 金额 · 分类 · 账户（缺的部分自动省掉，不留空档） */
private fun subtitleOf(
    t: BillTemplate,
    catName: Map<Long, String>,
    accName: Map<Long, String>
): String = buildList {
    add(if (t.type == TxnType.INCOME) "收入" else "支出")
    if (t.amountCents > 0L) add("¥" + Money.text(t.amountCents))
    catName[t.categoryId]?.let { add(it) }
    accName[t.accountId]?.let { add(it) }
}.joinToString(" · ")

@Composable
private fun TemplateRow(
    template: BillTemplate,
    subtitle: String,
    onRename: () -> Unit,
    onAmount: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onRename() }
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
                    maxLines = 1
                )
                if (template.pinned) {
                    Spacer(Modifier.width(5.dp))
                    Text("置顶", fontSize = TypeScale.caption, color = Primary)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(subtitle, fontSize = TypeScale.caption, color = Sub, maxLines = 1)
        }
        IconAction(
            Icons.Rounded.Payments,
            onAmount,
            tint = Sub,
            size = 17.dp
        )
        IconAction(
            Icons.Rounded.PushPin,
            onPin,
            tint = if (template.pinned) Primary else Sub,
            size = 17.dp
        )
        IconAction(Icons.Rounded.Delete, onDelete, tint = Expense, size = 17.dp)
    }
}
