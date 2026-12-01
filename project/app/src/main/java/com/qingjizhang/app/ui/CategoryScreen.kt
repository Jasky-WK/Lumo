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
 * ## v2.82.0：再修一次「滑到下面点不动」（v2.80.1 没修干净）
 *
 * 用户第二次反馈，并且确认了现象：**上面几行点得动，往下滑之后下面的行点不动**。
 * 说明点击链条本身是通的，是「下面那一片被什么东西吃掉了」。三个原因，全改：
 *
 * 1. **操作面板走的是「页面内玻璃浮层」**。浮层的遮罩是一层全屏 `clickable` 的 Box，
 *    面板本体一旦因为绘制 / 采样 / 动画没显示出来（alpha 停在 0 就是全透明），
 *    屏幕中间就留下一个**看不见但吃所有触摸**的遮罩 —— 点哪都没反应。
 *    现在这两块面板都 `forceWindow = true`，走独立窗口（系统 Dialog）：
 *    窗口在就必然可见，窗口一关触摸立刻回到页面。
 *
 * 2. **面板里套了一层 `verticalScroll`，而它的滚动范围是 0**。滚动容器会先抢走
 *    手指位移，点击只要抖几像素就被判成拖动 → 行点不动。已经去掉，交给
 *    AppDialog 自己的滚动容器。
 *
 * 3. **一行两个点击区还紧挨着**（整行＝展开/收起，行尾 ⋯＝面板）。现在**整行只做一件事：
 *    打开操作面板**；展开/收起挪到行尾那颗独立的 44dp 箭头，是唯一的内层目标。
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
                                        // v2.82.0：**整行就是操作入口**（点一下弹操作面板）。
                                        // 以前整行是「展开/收起」，面板藏在行尾那颗 ⋯ 里 ——
                                        // 一行两个目标、还紧挨着，滚到下面之后点歪一点就没反应。
                                        // 现在整行只做一件事：弹面板；展开收起挪到行尾那颗独立的
                                        // 44dp 箭头（它是唯一的内层点击区，目标大、形状明确）。
                                        .clickable { actionsFor = parent }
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
                                    // 展开 / 收起：独立 44dp 目标，只有它做这件事
                                    IconAction(
                                        if (isOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                        { expanded[parent.id] = !isOpen },
                                        tint = Chevron,
                                        size = 20.dp,
                                        contentDescription = if (isOpen) "收起二级分类" else "展开二级分类"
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
 * 分类操作面板（v2.80.1 起不用行内 `DropdownMenu`，v2.82.0 起强制独立窗口）。
 *
 * 为什么不用行内 `DropdownMenu`：它是独立 Popup 窗口，位置靠锚点矩形算出来的，
 * 而锚点在一个 `verticalScroll` 容器里 —— 滚动之后锚点坐标和菜单真实位置会错开，
 * 菜单飘到屏幕外，用户看到的就是「点了没反应」。
 *
 * 为什么现在连玻璃浮层也不用：浮层的遮罩是全屏 `clickable`，面板一旦没画出来
 * （alpha 停在 0）就成了「看不见但吃触摸」的透明板，半个屏幕都点不动。
 * `forceWindow = true` 走系统 Dialog —— 窗口可见性由 WindowManager 保证，
 * 关掉即消失，不会有残留遮罩。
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
        // v2.82.0：强制独立窗口。浮层那条路一旦面板没画出来，会留下一块
        // 全屏的透明遮罩把下面所有触摸都吃掉（用户说的「点了没反应」）。
        forceWindow = true,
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
            // v2.82.0：去掉内层 `verticalScroll`。AppDialog 自己的容器已经能滚，
            // 这里再套一层「有范围 = 0 的滚动容器」会把手抖几像素的点击判成拖动，
            // 行点不动有很大一部分是它（滚动容器抢了 clickable 的手势）。
            Column {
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
        // 同上：合并目标列表也可能很长，走独立窗口，靠 AppDialog 自己的容器滚动
        forceWindow = true,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = Sub) } },
        title = { Text(title, fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(subtitle, fontSize = TypeScale.caption, color = Sub, lineHeight = 17.sp)
                Spacer(Modifier.height(10.dp))
                if (options.isEmpty()) {
                    Text("没有可合并到的分类", fontSize = TypeScale.body, color = Sub2)
                } else {
                    options.forEach { c ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp)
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
