package com.qingjizhang.app.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.addCategory
import com.qingjizhang.app.vm.deleteCategory
import com.qingjizhang.app.vm.moveCategory
import com.qingjizhang.app.vm.renameCategory
import com.qingjizhang.app.vm.setCategoryIcon
import com.qingjizhang.app.vm.toggleCategoryHidden

/**
 * 分类管理（N1 + N27）：
 * - 一级 / 二级都可以上移、下移（各自独立排序，持久化到 sortOrder）
 * - 可以隐藏 / 取消隐藏（隐藏项在选择入口不出现，这里仍全量展示并打「已隐藏」标签）
 * - 可以把某个分类合并到同类型的另一个分类（账单整体归入目标分类，原分类删除）
 *
 * ## v2.80.1：修「滑到下面点不动」
 *
 * 用户反馈：列表往下滚之后，下面那部分分类的「添加 / 修改 / 删除」点了没反应。
 *
 * 根因有两个，都是这版一起改掉的：
 *
 * 1. **一排放了 4 个 44dp 的点击区**（＋ / ↑ / ↓ / ⋯），加起来 164dp 压在卡片右侧，
 *    行首还有 34dp 图标 + 11dp 间距，一行里可点目标挤成一团；再加上外层还有一层
 *    `Row.clickable`（展开/收起），手指稍微偏一点就落到相邻按钮或整行上 ——
 *    表现就是「点了没反应」（其实是点到了别的动作）。
 *    现在行内只留「⋯」一项，其余动作全部收进操作面板。
 *
 * 2. **行内用的是 `DropdownMenu`（Popup）**。它不是画在页面里的，而是独立窗口，
 *    位置靠锚点矩形算；锚点在 `verticalScroll` 容器里时，滚动后锚点坐标与菜单实际
 *    显示位置会错开，菜单弹到屏幕外就是「点了没反应」。
 *    现在换成页面级 `AppDialog`（走玻璃浮层，位置固定居中，不受滚动影响）。
 *
 * 另外底部补了系统导航栏内边距：以前末尾只有 30dp，滚到底时最后一行正好压在
 * 手势条上，那一条系统会先吃掉触摸。
 */
@Composable
fun CategoryScreen(
    vm: AppViewModel,
    onBack: () -> Unit
) {
    // 管理页需要看到全量（含隐藏），所以直接用 vm.categories，不做 hidden 过滤
    val categories by vm.categories.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(0) }
    val type = if (tab == 0) CategoryType.EXPENSE else CategoryType.INCOME

    var addParentFor by remember { mutableStateOf<Category?>(null) }
    var addTopLevel by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<Category?>(null) }
    var delete by remember { mutableStateOf<Category?>(null) }
    var mergeFrom by remember { mutableStateOf<Category?>(null) }
    var mergeTo by remember { mutableStateOf<Category?>(null) }
    /** 操作面板：点行尾「⋯」打开，null = 关闭。以前是 Long 的 openMenu + 行内 DropdownMenu */
    var actionsFor by remember { mutableStateOf<Category?>(null) }
    val expanded = remember { mutableStateMapOf<Long, Boolean>() }

    if (addTopLevel) {
        CategoryDialog(
            title = "添加一级分类",
            initialName = "",
            initialIconKey = "",
            withIcon = true,
            onDismiss = { addTopLevel = false },
            onConfirm = { n, key -> vm.addCategory(n, type, 0L, key) }
        )
    }
    addParentFor?.let { p ->
        InputDialog(
            title = "在「${p.name}」下添加二级分类",
            initial = "",
            label = "二级分类名称",
            onConfirm = { if (it.isNotBlank()) vm.addCategory(it, type, p.id) },
            onDismiss = { addParentFor = null }
        )
    }
    rename?.let { c ->
        CategoryDialog(
            title = if (c.parentId == 0L) "修改一级分类" else "重命名分类",
            initialName = c.name,
            initialIconKey = c.iconKey,
            withIcon = c.parentId == 0L,
            onDismiss = { rename = null },
            onConfirm = { n, key ->
                if (n != c.name) vm.renameCategory(c, n)
                if (key != c.iconKey) vm.setCategoryIcon(c, key)
            }
        )
    }
    delete?.let { c ->
        ConfirmDialog(
            title = "删除分类「${c.name}」？",
            text = if (c.parentId == 0L) "它下面的二级分类会一起删除，已记账的账单会变成「未分类」，金额不受影响。"
            else "已使用该分类的账单会变成「未分类」，金额不受影响。",
            confirmText = "删除",
            danger = true,
            onConfirm = { vm.deleteCategory(c) },
            onDismiss = { delete = null }
        )
    }

    // 合并第一步：选一个同类型的目标分类
    val pickingFrom = mergeFrom
    val pickedTo = mergeTo
    if (pickingFrom != null && pickedTo == null) {
        CategoryPickDialog(
            title = "把「${pickingFrom.name}」合并到",
            subtitle = if (pickingFrom.parentId == 0L) "只能合并到一级分类；原有的二级分类会整体挂到目标分类下"
            else "可合并到一级或二级分类",
            options = mergeTargetsOf(pickingFrom, categories),
            onPick = { mergeTo = it },
            onDismiss = { mergeFrom = null }
        )
    }
    // 合并第二步：明确告知影响后再执行，禁止静默操作
    if (pickingFrom != null && pickedTo != null) {
        val n = vm.categoryUsage(pickingFrom.id)
        val kids = vm.categoryChildCount(pickingFrom.id)
        ConfirmDialog(
            title = "合并分类「${pickingFrom.name}」？",
            text = if (pickingFrom.parentId == 0L)
                "「${pickingFrom.name}」下有 $n 笔账单，将全部归入「${pickedTo.name}」；它下面的 $kids 个二级分类会整体挂到「${pickedTo.name}」下，之后「${pickingFrom.name}」会被删除。"
            else
                "「${pickingFrom.name}」下有 $n 笔账单，将全部归入「${pickedTo.name}」，「${pickingFrom.name}」会被删除。",
            confirmText = "合并",
            danger = true,
            onConfirm = {
                vm.mergeCategory(pickingFrom, pickedTo)
                mergeFrom = null
            },
            onDismiss = { mergeTo = null }
        )
    }

    val level1 = categories.filter { it.type == type && it.parentId == 0L }
        .sortedWith(compareBy({ it.sortOrder }, { it.id }))

    // 操作面板：位置固定居中，不依赖锚点，滚动到什么位置都不影响
    actionsFor?.let { c ->
        val isTop = c.parentId == 0L
        val siblings = categories
            .filter { it.type == c.type && it.parentId == c.parentId }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
        val at = siblings.indexOfFirst { it.id == c.id }
        CategoryActionsDialog(
            c = c,
            canUp = at > 0,
            canDown = at >= 0 && at < siblings.lastIndex,
            onEdit = { rename = c },
            onAddChild = if (isTop) ({ addParentFor = c }) else null,
            onUp = { vm.moveCategory(c, true) },
            onDown = { vm.moveCategory(c, false) },
            onToggleHidden = { vm.toggleCategoryHidden(c) },
            onMerge = { mergeFrom = c },
            onDelete = { delete = c },
            onDismiss = { actionsFor = null }
        )
    }

    // 底部要避开系统手势条：以前只有 30dp，滚到底时最后一行正好压在手势条上
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // v2.65.0：顶栏钉住 + 模糊，内容从下面穿过
    GlassPageScaffold(
        title = "分类管理",
        onBack = onBack,
        actions = { IconAction(Icons.Rounded.Add, { addTopLevel = true }) }
    ) { chromeTop ->
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Column(Modifier.padding(horizontal = 14.dp).padding(top = chromeTop)) {
            SegTabs(listOf("支出分类", "收入分类"), tab) { tab = it }
            Spacer(Modifier.height(12.dp))
            Text(
                "预设分类可以直接删除，也可以自己加；每个分类都能上移 / 下移、隐藏或合并到同类分类。",
                fontSize = TypeScale.caption,
                color = Sub,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Spacer(Modifier.height(12.dp))

            CardBox {
                Column {
                    level1.forEachIndexed { index, parent ->
                        val kids = categories.filter { it.parentId == parent.id }
                            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
                        val icon = categoryIcon(parent) ?: Icons.Rounded.Circle
                        val color = categoryColor(parent)
                        val isOpen = expanded[parent.id] != false
                        key(parent.id) {
                            Column {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 58.dp)
                                        .clickable { expanded[parent.id] = !isOpen }
                                        .padding(start = 15.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconBadge(icon, color, size = 34.dp, iconSize = 18.dp, radius = 11.dp)
                                    Spacer(Modifier.width(11.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                parent.name,
                                                fontSize = TypeScale.body,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (parent.hidden) Sub2 else Ink
                                            )
                                            if (parent.hidden) HiddenTag()
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            if (kids.isEmpty()) "暂无二级分类" else "${kids.size} 个二级分类",
                                            fontSize = TypeScale.caption,
                                            color = Sub
                                        )
                                    }
                                    Icon(
                                        if (isOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = Chevron,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    // v2.80.1：一行只留一个操作入口，其它动作收进操作面板
                                    IconAction(
                                        Icons.Rounded.MoreVert,
                                        { actionsFor = parent },
                                        tint = Sub,
                                        size = 19.dp
                                    )
                                }
                                if (isOpen) {
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(start = 60.dp, end = 6.dp, bottom = 8.dp)
                                    ) {
                                        kids.forEachIndexed { kIndex, k ->
                                            key(k.id) {
                                                Row(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 44.dp)
                                                        .clip(RoundedCornerShape(Radius.sm))
                                                        .clickable { actionsFor = k }
                                                        .padding(start = 9.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        k.name,
                                                        fontSize = TypeScale.body,
                                                        color = if (k.hidden) Muted else Sub2,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (k.hidden) HiddenTag()
                                                    Spacer(Modifier.width(2.dp))
                                                    Icon(
                                                        Icons.Rounded.MoreVert,
                                                        contentDescription = "更多",
                                                        tint = Chevron,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            Modifier
                                                .heightIn(min = 38.dp)
                                                .clip(RoundedCornerShape(Radius.sm))
                                                .background(PrimaryBg)
                                                .clickable { addParentFor = parent }
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Rounded.Add, null, tint = Primary, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("添加", fontSize = TypeScale.sub, color = Primary, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                if (index != level1.lastIndex) RowDivider()
                            }
                        }
                    }
                    if (level1.isEmpty()) {
                        InlineEmpty(Icons.Rounded.Category, "还没有分类", "点右上角 ＋ 添加")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            CardBox {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { addTopLevel = true }
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, null, tint = Primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("添加一级分类", fontSize = TypeScale.body, color = Primary, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(navBottom + 26.dp))
        }
    }
    }
}

/**
 * 分类操作面板（v2.80.1）。
 *
 * 为什么不用行内 `DropdownMenu`：它是独立 Popup 窗口，位置靠锚点矩形算出来的，
 * 而锚点在一个 `verticalScroll` 容器里 —— 滚动之后锚点坐标和菜单真实位置会错开，
 * 菜单飘到屏幕外，用户看到的就是「点了没反应」。
 * 这里走 `AppDialog`（玻璃浮层，画在主窗口里、位置固定居中），滚动与否都不受影响。
 */
@Composable
private fun CategoryActionsDialog(
    c: Category,
    canUp: Boolean,
    canDown: Boolean,
    onEdit: () -> Unit,
    /** 只有一级分类能「添加二级分类」，二级分类传 null */
    onAddChild: (() -> Unit)?,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onToggleHidden: () -> Unit,
    onMerge: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = Sub) } },
        title = {
            Text(
                if (c.parentId == 0L) c.name else "　└ " + c.name,
                fontSize = TypeScale.title,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
        },
        text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                ActionRow(Icons.Rounded.Edit, "编辑", onClick = onEdit, close = onDismiss)
                if (onAddChild != null) {
                    ActionRow(Icons.Rounded.AddCircleOutline, "添加二级分类", onClick = onAddChild, close = onDismiss)
                }
                ActionRow(Icons.Rounded.KeyboardArrowUp, "上移", enabled = canUp, onClick = onUp, close = onDismiss)
                ActionRow(Icons.Rounded.KeyboardArrowDown, "下移", enabled = canDown, onClick = onDown, close = onDismiss)
                ActionRow(
                    if (c.hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    if (c.hidden) "取消隐藏" else "隐藏",
                    onClick = onToggleHidden,
                    close = onDismiss
                )
                ActionRow(Icons.Rounded.CallMerge, "合并到其他分类…", onClick = onMerge, close = onDismiss)
                ActionRow(Icons.Rounded.Delete, "删除", danger = true, onClick = onDelete, close = onDismiss)
            }
        }
    )
}

/** 操作面板里的一行：整行可点，高度 48dp（触摸目标够大，不会和相邻项抢） */
@Composable
private fun ActionRow(
    icon: ImageVector,
    text: String,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit,
    close: () -> Unit
) {
    val tint = when {
        danger -> Expense
        !enabled -> Muted
        else -> Ink
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(Radius.md))
            .then(if (enabled) Modifier.clickable { close(); onClick() } else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(11.dp))
        Text(text, fontSize = TypeScale.body, color = tint)
    }
}

/** 合并候选：同类型、不是自己；一级分类只能并入一级分类（这样它的二级分类才有地方挂） */
private fun mergeTargetsOf(from: Category, all: List<Category>): List<Category> {
    val sameType = all.filter { it.type == from.type && it.id != from.id }
    return if (from.parentId == 0L) sameType.filter { it.parentId == 0L } else sameType
}

/** 「已隐藏」小标签 */
@Composable
private fun HiddenTag() {
    Spacer(Modifier.width(5.dp))
    Text(
        "已隐藏",
        fontSize = TypeScale.caption,
        fontWeight = FontWeight.SemiBold,
        color = Muted,
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.sm))
            .background(FieldBg)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    )
}

/** 合并目标选择弹窗 */
@Composable
private fun CategoryPickDialog(
    title: String,
    subtitle: String,
    options: List<Category>,
    onPick: (Category) -> Unit,
    onDismiss: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = Sub) } },
        title = { Text(title, fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Text(subtitle, fontSize = TypeScale.caption, color = Sub, lineHeight = 17.sp)
                Spacer(Modifier.height(10.dp))
                if (options.isEmpty()) {
                    Text("没有可合并到的分类", fontSize = TypeScale.body, color = Sub2)
                } else {
                    options.forEach { c ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(Radius.md))
                                .clickable { onPick(c) }
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (c.parentId == 0L) c.name else "　└ " + c.name,
                                fontSize = TypeScale.body,
                                color = Ink,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                Icons.Rounded.KeyboardArrowRight,
                                null,
                                tint = Chevron,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    )
}
