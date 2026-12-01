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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
 * ## v2.83.0：第三次修「点不动」——把窗口从点击链路上彻底摘掉
 *
 * 用户第三次反馈，并附了录屏。录屏里一个细节定案了：
 * **行尾那颗箭头（最右边 44dp）在列表的任何位置都点得动，而行名 / 图标那片区域点不动。**
 * 全宽遮罩会连箭头一起吃掉，所以「被一层全屏遮罩盖住」这个假设排除 ——
 * 被盖住的是**屏幕中间一块矩形**，最右边留了一条缝。
 *
 * 那个矩形的尺寸正好是 `AppDialog` 默认窗口（280dp 宽、居中）：操作面板弹出后，
 * 卡片盖在列表中间，用户点列表时手指落在**上面那层窗口**里，事件根本到不了列表，
 * 表现就是「点了没反应」，而且屏幕上完全看不出多了个东西。
 *
 * 所以这版不再用「居中弹窗」当操作面板，改成**底部面板**（`ModalBottomSheet`）：
 * 整宽、贴底、带遮罩，弹出来就是一大块，不存在「弹了但看不见 / 看不见还在吃触摸」。
 * 同时把点击语义改回用户直觉：
 *
 * | 位置 | 动作 |
 * |---|---|
 * | 整行 | **展开 / 收起二级分类**（纯内存状态，不建窗口，点了必有反应） |
 * | 行尾箭头 | 同上（点歪了结果也一样，不会误触别的） |
 * | 行尾 ⋯ | 底部操作面板：编辑 / 加二级 / 上移 / 下移 / 隐藏 / 合并 / 删除 |
 * | 二级分类整行 | 该二级分类的操作面板 |
 *
 * 合并目标选择（`CategoryPickSheet`）同理从居中弹窗改成底部面板。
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
        CategoryPickSheet(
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

    // 操作面板：底部面板，整宽贴底，不依赖任何锚点 / 浮层
    actionsFor?.let { c ->
        val isTop = c.parentId == 0L
        val siblings = categories
            .filter { it.type == c.type && it.parentId == c.parentId }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
        val at = siblings.indexOfFirst { it.id == c.id }
        CategoryActionsSheet(
            c = c,
            childCount = categories.count { it.parentId == c.id },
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
                "点整行展开 / 收起二级分类；点行尾的 ⋯ 可以编辑、加二级、排序、隐藏、合并、删除。",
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
                                        // v2.83.0：**整行点击 = 展开 / 收起**。
                                        // 这是用户对「点开分类」的直觉动作，而且它只是改一个内存里的
                                        // 布尔值 —— 不弹窗、不建窗口、不依赖任何浮层，点了必有反应。
                                        // 操作面板挪到行尾最右边的 ⋯（44dp 独立目标）。
                                        // ⚠️ 别再把「添加 / 上移 / 下移」也塞回行内：一行四颗图标
                                        // （合计 164dp）会互相抢触摸，用户报过「点了没反应」。
                                        .clickable { expanded[parent.id] = !isOpen }
                                        .padding(start = 15.dp, end = 2.dp, top = 11.dp, bottom = 11.dp),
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
                                    // 展开 / 收起：和整行同一个动作（点歪了结果也一样，不会误触别的）
                                    IconAction(
                                        if (isOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                        { expanded[parent.id] = !isOpen },
                                        tint = Chevron,
                                        size = 20.dp,
                                        contentDescription = if (isOpen) "收起二级分类" else "展开二级分类"
                                    )
                                    // 操作面板：**贴在行尾最右边**（这一带的触摸一直是可靠的，
                                    // 也是用户手指最自然落下的位置）
                                    IconAction(
                                        Icons.Rounded.MoreVert,
                                        { actionsFor = parent },
                                        tint = Chevron,
                                        size = 19.dp,
                                        contentDescription = "编辑、排序、删除"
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
 * 分类操作面板（v2.83.0 起改成**底部面板**）。
 *
 * 这块地方连着翻过三次车，别退回旧做法：
 *
 * 1. **行内 `DropdownMenu`（Popup）**：锚点在滚动容器里，滚动后锚点矩形与真实落点错开，
 *    菜单飘到屏幕外 = 点了没反应。
 * 2. **页面内玻璃浮层**：遮罩是一层全屏 `clickable` 的 Box，面板本体一旦没画出来
 *    （动画停在 alpha 0），就留下一块**看不见却会吃掉所有触摸**的透明板。
 * 3. **居中 `AppDialog`**：窗口只有 280dp 宽、盖在列表正中间，用户点列表时手指落在这层
 *    窗口上，事件根本到不了列表 —— 表现还是「点了没反应」，而且屏幕上完全看不出多了东西。
 *
 * 现在的选择是**底部面板**：整宽、贴底、带遮罩，弹出来就是一大块，绝不会「弹了但看不见」；
 * 每项行高 52dp，动作之外不留可点空区。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryActionsSheet(
    c: Category,
    childCount: Int,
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CardWhite
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                if (c.parentId == 0L) c.name else "　└ ${c.name}",
                fontSize = TypeScale.title,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
            Spacer(Modifier.height(3.dp))
            Text(
                if (c.parentId == 0L) {
                    if (childCount == 0) "暂无二级分类" else "$childCount 个二级分类"
                } else {
                    "二级分类"
                },
                fontSize = TypeScale.caption,
                color = Sub
            )
            Spacer(Modifier.height(10.dp))
            ActionRow(Icons.Rounded.Edit, "编辑名称", onClick = onEdit, close = onDismiss)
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
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(Radius.md))
                    .background(FieldBg)
                    .clickable { onDismiss() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("取消", fontSize = TypeScale.body, color = Sub2, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** 操作面板里的一行：整行可点，高度 52dp（触摸目标够大，不会和相邻项抢） */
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
            .heightIn(min = 52.dp)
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

/**
 * 合并目标选择（v2.83.0：和操作面板一样改成底部面板）。
 *
 * 原来走 `AppDialog`（280dp 居中卡片）。既然操作面板已经证实「居中窗口盖在列表上」
 * 会让下面的列表点不动，这个同源的弹窗也一并换掉 —— 分类可能有几十个，
 * 底部面板还顺便给了它一个能滚的容器。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPickSheet(
    title: String,
    subtitle: String,
    options: List<Category>,
    onPick: (Category) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CardWhite
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(title, fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = TypeScale.caption, color = Sub, lineHeight = 17.sp)
            Spacer(Modifier.height(10.dp))
            if (options.isEmpty()) {
                Text("没有可合并到的分类", fontSize = TypeScale.body, color = Sub2)
            } else {
                Column(
                    Modifier
                        .heightIn(max = 420.dp)
                        // ⚠️ 面板里的滚动区必须挂 consumeSheetDrag（写在 verticalScroll 之前）：
                        // M3 会把内层没吃掉的纵向位移交给面板，内容不满一屏时面板会跟着手指
                        // 下坠再弹回 —— 就是用户说的「抽搐」
                        .consumeSheetDrag()
                        .verticalScroll(rememberScrollState())
                ) {
                    options.forEach { c ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clip(RoundedCornerShape(Radius.md))
                                .clickable { onDismiss(); onPick(c) }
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
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(Radius.md))
                    .background(FieldBg)
                    .clickable { onDismiss() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("取消", fontSize = TypeScale.body, color = Sub2, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
