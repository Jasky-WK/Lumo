package com.qingjizhang.app.ui

import com.qingjizhang.app.ui.components.AppDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 分类的新建 / 修改对话框（N1）。
 * 一级分类可以在这里选预设图标；不选就按现有数量自动分配一个，"—" 表示不显示图标。
 *
 * F19：点「保存」后立即收起弹窗（回调 onConfirm 之后再 onDismiss），回到分类列表，
 * 列表会随 Room Flow 立刻显示新名称 / 新图标；同时用 submitted 防抖，
 * 避免按钮在收起前的连点被写入两次。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryDialog(
    title: String,
    initialName: String,
    initialIconKey: String,
    withIcon: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, iconKey: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var iconKey by remember { mutableStateOf(initialIconKey) }
    // 已经提交过就不再响应点击：防止一次操作写入两条
    var submitted by remember { mutableStateOf(false) }
    val canSave = name.isNotBlank() && !submitted

    AppDialog(
        keyboard = true,
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    submitted = true
                    onConfirm(name.trim(), iconKey)
                    // 保存后自动收起：既有的成功提示（vm 的 _snack）此时才不会被弹窗挡住
                    onDismiss()
                }
            ) {
                Text(
                    "保存",
                    color = if (canSave) Primary else Muted,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Sub) }
        },
        title = { Text(title, fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("分类名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (withIcon) {
                    Spacer(Modifier.height(14.dp))
                    IconPicker(
                        selected = iconKey,
                        onSelect = { key -> iconKey = key }
                    )
                }
            }
        }
    )
}

/**
 * 图标选择器（v2.23.0）：搜索 + 15 个场景分组 + 179 个图标。
 *
 * 为什么不做成「一页平铺」：179 个图标平铺是 9 屏，用户找不到。
 * 分组让人按「我这是哪类支出」往下翻，搜索让人直接打字（支持中文名和拼音）。
 *
 * 高度固定 240dp 并内部滚动，避免图标多到把「保存」按钮顶出屏幕。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconPicker(
    selected: String,
    onSelect: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val groups = remember(query) { searchCategoryIcons(query) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("图标（不选则自动分配）", fontSize = TypeScale.sub, color = Sub)
        Spacer(Modifier.weight(1f))
        Text("${countIcons(groups)} 个", fontSize = TypeScale.caption, color = Sub2)
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("搜索：咖啡 / 房租 / 话费", fontSize = TypeScale.sub) },
        singleLine = true,
        leadingIcon = {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = Sub2,
                modifier = Modifier.size(18.dp)
            )
        },
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 240.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // 「不显示图标」只在没搜索时出现（搜索「不显示」也能搜到）
        if (query.isBlank()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconTile(
                    icon = noIconOption.second,
                    label = "不显示图标",
                    on = selected == noIconOption.first,
                    onClick = { onSelect(noIconOption.first) }
                )
            }
            Spacer(Modifier.height(10.dp))
        }
        groups.forEach { group ->
            Text(
                group.title,
                fontSize = TypeScale.caption,
                color = Sub2,
                modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                group.icons.forEach { item ->
                    IconTile(
                        icon = item.icon,
                        label = item.label,
                        on = selected == item.key,
                        onClick = { onSelect(if (selected == item.key) "" else item.key) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (groups.isEmpty()) {
            Text(
                "没找到，换个词试试（也可以直接用拼音）",
                fontSize = TypeScale.sub,
                color = Sub2,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        }
    }
}

@Composable
private fun IconTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    on: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(40.dp)
            .clip(ContShapes.of(Radius.md))
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        shape = ContShapes.of(Radius.md),
        color = if (on) PrimaryBg else FieldBg,
        border = if (on) BorderStroke(1.4.dp, Primary) else null
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (on) Primary else Sub2,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

/**
 * 记一笔面板里「＋ 新建分类」的轻量对话框（v2.57.0）。
 *
 * 和 [CategoryDialog] 的区别：
 * - 只有「新建」语义，没有重命名 / 修改图标；
 * - 多一个**位置切换**：挂到当前选中的一级分类下，还是直接建一个新的一级分类；
 * - 图标选择只在「建一级」时出现 —— 二级分类在列表里显示的是父级图标，选图标没有意义。
 *
 * 为什么要这个入口：以前加分类必须退出记账、去「设置 → 分类管理」，再回来重开面板。
 * 记账时发现「这个月多了一类开销」是最需要新增分类的时刻，偏偏那时候最难加。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickAddCategoryDialog(
    /** 「支出」/「收入」，只用于文案 */
    typeLabel: String,
    /** 当前已选的一级分类名；null = 还没选，只能建一级 */
    currentTopName: String?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, asTopLevel: Boolean, iconKey: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    // 已经选着一级分类时，默认挂到它下面 —— 绝大多数新增都是「再细分一类」
    var asTop by remember { mutableStateOf(currentTopName == null) }
    var iconKey by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    val canSave = name.isNotBlank() && !submitted

    AppDialog(
        keyboard = true,
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    submitted = true
                    onConfirm(name.trim(), asTop, iconKey)
                }
            ) {
                Text(
                    "添加",
                    color = if (canSave) Primary else Muted,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Sub) }
        },
        title = { Text("新建${typeLabel}分类", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("分类名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (currentTopName != null) {
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        PlaceChip("加到「${currentTopName}」下", !asTop) { asTop = false }
                        PlaceChip("建为一级分类", asTop) { asTop = true }
                    }
                }
                if (asTop) {
                    Spacer(Modifier.height(14.dp))
                    IconPicker(selected = iconKey, onSelect = { iconKey = it })
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    if (asTop) "会建在「${typeLabel}分类」的顶层，并自动挂一个「无」子分类"
                    else "会挂在「${currentTopName}」下面，和它的其它二级分类并列",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 16.sp
                )
            }
        }
    )
}

/** 位置切换的一枚小胶囊：选中 = 品牌色实心 */
@Composable
private fun PlaceChip(text: String, on: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(ContShapes.of(Radius.lg)).clickable(onClick = onClick),
        shape = ContShapes.of(Radius.lg),
        color = if (on) Primary else FieldBg
    ) {
        Text(
            text,
            fontSize = TypeScale.caption,
            color = if (on) androidx.compose.material3.MaterialTheme.colorScheme.onPrimary else Sub2,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
