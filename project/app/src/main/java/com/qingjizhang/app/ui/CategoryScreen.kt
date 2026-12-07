package com.qingjizhang.app.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import com.qingjizhang.app.data.Repository
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.addCategory
import com.qingjizhang.app.vm.deleteCategory
import com.qingjizhang.app.vm.demoteCategory
import com.qingjizhang.app.vm.moveCategory
import com.qingjizhang.app.vm.promoteCategory
import com.qingjizhang.app.vm.renameCategory
import com.qingjizhang.app.vm.setCategoryIcon
import com.qingjizhang.app.vm.toggleCategoryHidden
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 分类管理（N1 + N27）：
 * - 一级 / 二级都可以上移、下移（各自独立排序，持久化到 sortOrder）
 * - 可以隐藏 / 取消隐藏（隐藏项在选择入口不出现，这里仍全量展示并打「已隐藏」标签）
 * - 可以把某个分类合并到同类型的另一个分类（账单整体归入目标分类，原分类删除）
 *
 * ## v2.84.0：第四次修「点不动」—— 操作面板不再交给任何弹窗
 *
 * 前三版一直在「换个窗子弹面板」上打转，全都失败：
 *
 * | 版本 | 做法 | 结果 |
 * |---|---|---|
 * | v2.80.1 | 行内 `DropdownMenu`（Popup） | 滚动后锚点错位，菜单飘出屏幕 |
 * | v2.82.0 | 页面内玻璃浮层 / 居中 `AppDialog` | 窗口盖在列表中间，下面的行点不动 |
 * | v2.83.0 | `ModalBottomSheet`（整宽贴底） | 用户实测：点行尾 ⋯ 依然不弹面板 |
 *
 * 三次的共同点是**把「点了之后要看到的东西」放进了另一个窗口**。窗口在真机上的
 * 可见性受太多东西影响（Popup 的锚点、Dialog 的窗口尺寸、Sheet 的宿主与动画），
 * 一旦不可见，用户看到的就只有「点了没反应」—— 而且屏幕上没有任何线索可查。
 *
 * 所以这版把窗口彻底摘掉：**点行尾 ⋯，操作按钮就在这一行正下方展开**。
 * 它和二级分类一样，只是同一个 `Column` 里多出来的一段 —— 纯内存状态（`actionFor`），
 * 不建窗口、不建 Popup、不建遮罩，点了必然有视觉变化。
 *
 * | 位置 | 动作 |
 * |---|---|
 * | 整行（左侧内容区） | 展开 / 收起该一级分类的二级分类 |
 * | 行尾箭头 | 同上 |
 * | 行尾 ⋯ | 在行下方展开 / 收起操作区（编辑 / 加二级 / 上移 / 下移 / 隐藏 / 合并 / 删除） |
 * | 二级分类整行 | 在该二级行下方展开它自己的操作区 |
 *
 * 合并（选目标 + 确认）和删除（二次确认）也都在操作区内部就地完成，不再弹确认框。
 * 只有「改名字 / 新建分类」还用输入框 —— 那是必须弹键盘的场景，没有替代方案。
 *
 * ⚠️ 别把这里改回任何 `ModalBottomSheet` / `AppDialog` / `DropdownMenu`：
 * `CategoryTapRegressionTest` 会拦住。代码能编译、单测能过、真机上点不动的东西，
 * 这一页已经踩过三次了。
 *
 * ## v2.84.1：找到真凶 —— 不是窗口，是「长 Column + 滚动容器」和太薄的底部留白
 *
 * 用户补了一条决定性线索：**默认 10 个一级分类全展开时，第 9、10 个（及其二级）点不动；
 * 随手收起前面某个二级分类（整块上移 44dp）就又能点了。**
 *
 * 这说明三件事：
 * 1. 与「弹窗」完全无关 —— 前面四版改窗口的方向从一开始就是错的；
 * 2. 与**屏幕上的 y 位置**强相关，44dp 就能跨过边界；
 * 3. 这一页当时是全 App 唯一用 `Column + verticalScroll` 装几十行的页面（其他页都是
 *    `LazyColumn`）：一个两千多 dp 高的 Column 塞在一个七百 dp 的滚动容器里，
 *    内容长到一定程度后，落在视口外的那几行**看得见、滚得动，但触摸打不到**。
 *
 * 两条一起改：
 * - 列表换成 `LazyColumn`，一个一级分类一张卡（只对可见项做布局与命中测试）；
 * - 底部留白从 `navBottom + 26dp` 提到 `navBottom + 96dp`：手势导航最下面那条
 *   （导航条 + 系统边缘触摸区）会先吃掉触摸，列表最后 1~2 行贴在那儿就是「点了没反应」。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryScreen(
    vm: AppViewModel,
    onBack: () -> Unit
) {
    // 管理页需要看到全量（含隐藏），所以直接用 vm.categories，不做 hidden 过滤
    val categories by vm.categories.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(0) }
    val type = if (tab == 0) CategoryType.EXPENSE else CategoryType.INCOME

    var addTopLevel by remember { mutableStateOf(false) }
    var addParentFor by remember { mutableStateOf<Category?>(null) }
    var rename by remember { mutableStateOf<Category?>(null) }

    /**
     * 当前展开操作区的分类 id（null = 没展开）。
     *
     * 存 id 而不是 `Category` 对象：改完名字 / 换完排序后 Room 会推一份新对象，
     * 存对象就会拿着旧快照去操作（删除后 id 还在、名字还是旧的）。同一个时刻只展开一个。
     */
    var actionFor by remember { mutableStateOf<Long?>(null) }

    /** 一级分类的展开状态。默认展开（null 也算展开），只在内存里，不进数据库 */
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

    val level1 = categories.filter { it.type == type && it.parentId == 0L }
        .sortedWith(compareBy({ it.sortOrder }, { it.id }))

    // ⚠️ v2.84.1：底部留白必须够厚。手势导航时代，屏幕最下面那条（导航条 + 系统的边缘
    // 触摸区）会先把触摸吃掉，列表最后 1~2 行贴在那里就是「怎么点都没反应」。
    // 用户反馈正好对上：10 个分类全展开时第 9、10 个点不动，随手收起前面某个二级分类
    // （整块上移 44dp）就又能点了 —— 那 44dp 就是把它从那条带子里挪出来的距离。
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = navBottom.coerceAtLeast(24.dp) + 96.dp

    // v2.65.0：顶栏钉住 + 模糊，内容从下面穿过
    GlassPageScaffold(
        title = "分类管理",
        onBack = onBack,
        actions = { IconAction(Icons.Rounded.Add, { addTopLevel = true }) }
    ) { chromeTop ->
        // ⚠️ v2.84.1：必须是 LazyColumn，不能退回 `Column + verticalScroll`。
        //
        // 这一页曾是全 App 唯一用 `Column(verticalScroll)` 装几十行的页面：一个两千多 dp 高
        // 的 Column 挂在一个七百 dp 的滚动容器里。内容长到一定程度之后，落在视口外的
        // 那几行**视觉能看到、滚动也正常，但触摸打不到** —— 10 个分类全展开时正好是
        // 第 9、10 个（及其二级）。LazyColumn 只对可见项做布局与命中测试，
        // 和其他页面（账单 / 账户 / 设置）是同一套，不会有这个边界。
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = chromeTop,
                bottom = bottomPad
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "tabs") {
                Column {
                    SegTabs(listOf("支出分类", "收入分类"), tab) { tab = it }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "点整行展开 / 收起二级分类；点行尾的 ⋯，操作按钮会直接在下面展开。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            // 一个一级分类一张卡片（以前是全塞进一张大卡片再用分隔线串起来）：
            // 每张卡是独立的 item，展开 / 收起只影响它自己，长列表也不会堆成一个巨型 Column。
            itemsIndexed(level1, key = { _, c -> c.id }) { index, parent ->
                val kids = categories.filter { it.parentId == parent.id }
                    .sortedWith(compareBy({ it.sortOrder }, { it.id }))
                val icon = categoryIcon(parent) ?: Icons.Rounded.Circle
                val color = categoryColor(parent)
                val isOpen = expanded[parent.id] != false
                val actionOpen = actionFor == parent.id

                CardBox {
                    Column {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 左侧内容区 = 展开 / 收起。
                            // ⚠️ clickable 只挂在这一段（weight(1f)）上，不挂整行：
                            // 现在三个区域是并排的三个兄弟，互不重叠，出问题时能一眼定位
                            // 点击落到了哪一层。
                            Row(
                                Modifier
                                    .weight(1f)
                                    .clip(ContShapes.of(Radius.sm))
                                    .clickable { expanded[parent.id] = !isOpen }
                                    .padding(start = 15.dp, top = 11.dp, bottom = 11.dp),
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
                            }
                            IconAction(
                                if (isOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                { expanded[parent.id] = !isOpen },
                                tint = Chevron,
                                size = 20.dp,
                                contentDescription = if (isOpen) "收起二级分类" else "展开二级分类"
                            )
                            // v2.84.0：⋯ = 就地展开操作区（不是弹面板）；展开时图标转主题色
                            IconAction(
                                Icons.Rounded.MoreVert,
                                { actionFor = if (actionOpen) null else parent.id },
                                tint = if (actionOpen) Primary else Chevron,
                                size = 19.dp,
                                contentDescription = "编辑、排序、删除"
                            )
                        }

                        if (actionOpen) {
                            CategoryInlineActions(
                                c = parent,
                                categories = categories,
                                canUp = index > 0,
                                canDown = index < level1.lastIndex,
                                onEdit = { rename = parent },
                                onAddChild = { addParentFor = parent },
                                onUp = { vm.moveCategory(parent, true) },
                                onDown = { vm.moveCategory(parent, false) },
                                onToggleHidden = { vm.toggleCategoryHidden(parent) },
                                onMerge = { target ->
                                    vm.mergeCategory(parent, target)
                                    actionFor = null
                                },
                                onDelete = {
                                    vm.deleteCategory(parent)
                                    actionFor = null
                                },
                                onDemote = { target ->
                                    vm.demoteCategory(parent, target)
                                    actionFor = null
                                },
                                usageOf = { vm.categoryUsage(it) },
                                childCountOf = { vm.categoryChildCount(it) },
                                onClose = { actionFor = null }
                            )
                        }

                        if (isOpen) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 60.dp, end = 6.dp, bottom = 8.dp)
                            ) {
                                kids.forEach { k ->
                                    key(k.id) {
                                        val kOpen = actionFor == k.id
                                        Column {
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 44.dp)
                                                    .clip(ContShapes.of(Radius.sm))
                                                    // 二级行整行 = 展开它自己的操作区
                                                    .clickable { actionFor = if (kOpen) null else k.id }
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
                                                    tint = if (kOpen) Primary else Chevron,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                            if (kOpen) {
                                                val at = kids.indexOfFirst { it.id == k.id }
                                                CategoryInlineActions(
                                                    c = k,
                                                    categories = categories,
                                                    canUp = at > 0,
                                                    canDown = at >= 0 && at < kids.lastIndex,
                                                    onEdit = { rename = k },
                                                    onAddChild = null,
                                                    onUp = { vm.moveCategory(k, true) },
                                                    onDown = { vm.moveCategory(k, false) },
                                                    onToggleHidden = { vm.toggleCategoryHidden(k) },
                                                    onMerge = { target ->
                                                        vm.mergeCategory(k, target)
                                                        actionFor = null
                                                    },
                                                    onDelete = {
                                                        vm.deleteCategory(k)
                                                        actionFor = null
                                                    },
                                                    onPromote = {
                                                        vm.promoteCategory(k)
                                                        actionFor = null
                                                    },
                                                    usageOf = { vm.categoryUsage(it) },
                                                    childCountOf = { vm.categoryChildCount(it) },
                                                    onClose = { actionFor = null }
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    Modifier
                                        .heightIn(min = 38.dp)
                                        .clip(ContShapes.of(Radius.sm))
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
                    }
                }
            }

            if (level1.isEmpty()) {
                item(key = "empty") {
                    CardBox {
                        InlineEmpty(Icons.Rounded.Category, "还没有分类", "点右上角 ＋ 添加")
                    }
                }
            }

            item(key = "add") {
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
            }
        }
    }
}

/** 行内操作区内部的几种形态：按钮 / 选合并目标 / 确认合并 / 选新的父级 / 确认移入 / 确认删除 */
private enum class InlineMode { ACTIONS, MERGE_PICK, MERGE_CONFIRM, MOVE_PICK, MOVE_CONFIRM, DELETE_CONFIRM }

/**
 * 行内操作区（v2.84.0）。
 *
 * 就是一块**在行下面就地展开的普通 `Column`**：不建窗口、不建 Popup、不建遮罩。
 * 前三版的面板都活在另一个窗口里，在那个窗口不可见时用户只能看到「点了没反应」，
 * 而屏幕上没有任何线索 —— 这里不会再出现那种情况，展开就是列表变长一段。
 *
 * 编辑名称 / 添加二级要弹输入框（必须弹键盘），那是唯一还需要窗口的动作；
 * 合并目标选择、合并确认、删除确认全部在面板内部切换形态完成。
 *
 * @param usageOf 该分类下的账单笔数（合并确认时要告诉用户影响多大）
 * @param childCountOf 该分类的二级分类数量（合并一级分类时会整体挂到目标下）
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryInlineActions(
    c: Category,
    categories: List<Category>,
    canUp: Boolean,
    canDown: Boolean,
    onEdit: () -> Unit,
    /** 只有一级分类能「添加二级分类」，二级分类传 null */
    onAddChild: (() -> Unit)?,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onToggleHidden: () -> Unit,
    onMerge: (Category) -> Unit,
    onDelete: () -> Unit,
    /** 二级分类 → 一级分类；一级分类传 null（v2.86.0） */
    onPromote: (() -> Unit)? = null,
    /** 一级分类 → 某个一级分类之下；二级分类传 null（v2.86.0） */
    onDemote: ((Category) -> Unit)? = null,
    usageOf: (Long) -> Int,
    childCountOf: (Long) -> Int,
    onClose: () -> Unit
) {
    // 形态状态按分类 id 记忆：切换行时回到「按钮」而不是停在上一次的确认页
    var mode by remember(c.id) { mutableStateOf(InlineMode.ACTIONS) }
    var target by remember(c.id) { mutableStateOf<Category?>(null) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 15.dp, end = 8.dp, bottom = 10.dp)
            .clip(ContShapes.of(Radius.md))
            .background(FieldBg.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        when (mode) {
            InlineMode.ACTIONS -> {
                Text(
                    if (c.parentId == 0L) "「${c.name}」" else "二级分类「${c.name}」",
                    fontSize = TypeScale.caption,
                    color = Sub2
                )
                Spacer(Modifier.height(7.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ActionChip("编辑", Icons.Rounded.Edit, onClick = onEdit)
                    if (onAddChild != null) {
                        ActionChip("加二级", Icons.Rounded.AddCircleOutline, onClick = onAddChild)
                    }
                    ActionChip("上移", Icons.Rounded.KeyboardArrowUp, enabled = canUp, onClick = onUp)
                    ActionChip("下移", Icons.Rounded.KeyboardArrowDown, enabled = canDown, onClick = onDown)
                    ActionChip(
                        if (c.hidden) "取消隐藏" else "隐藏",
                        if (c.hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        onClick = onToggleHidden
                    )
                    ActionChip("合并", Icons.AutoMirrored.Rounded.MergeType, onClick = { mode = InlineMode.MERGE_PICK })
                    // v2.86.0：一级 / 二级互转。「无」是系统占位，不给这两个动作
                    // （把它变成一级或挪走都不会让它多带一点信息，只会多出一行怪东西）
                    if (c.name != Repository.PLACEHOLDER_CHILD) {
                        if (onDemote != null) {
                            ActionChip(
                                "移到分类下",
                                Icons.Rounded.SubdirectoryArrowRight,
                                onClick = { mode = InlineMode.MOVE_PICK }
                            )
                        }
                        if (onPromote != null) {
                            ActionChip("转为一级", Icons.Rounded.ArrowUpward, onClick = onPromote)
                        }
                    }
                    ActionChip("删除", Icons.Rounded.Delete, danger = true, onClick = {
                        mode = InlineMode.DELETE_CONFIRM
                    })
                    ActionChip("收起", Icons.Rounded.Close, onClick = onClose)
                }
            }

            InlineMode.MERGE_PICK -> {
                val options = mergeTargetsOf(c, categories)
                Text("把「${c.name}」合并到", fontSize = TypeScale.caption, color = Sub2)
                Spacer(Modifier.height(6.dp))
                if (options.isEmpty()) {
                    Text("没有可合并到的分类", fontSize = TypeScale.body, color = Sub2)
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 208.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        options.forEach { t ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 40.dp)
                                    .clip(ContShapes.of(Radius.sm))
                                    .clickable {
                                        target = t
                                        mode = InlineMode.MERGE_CONFIRM
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (t.parentId == 0L) t.name else "　└ " + t.name,
                                    fontSize = TypeScale.body,
                                    color = Ink,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    if (t.parentId == 0L) "一级" else "二级",
                                    fontSize = TypeScale.caption,
                                    color = Muted
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    ActionChip("返回", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onClick = { mode = InlineMode.ACTIONS })
                    ActionChip("收起", Icons.Rounded.Close, onClick = onClose)
                }
            }

            InlineMode.MERGE_CONFIRM -> {
                val t = target
                if (t == null) {
                    // 只有「选了目标又把它删了」这种极端情况下才会走到这里；
                    // 不能在组合里改 mode（那是副作用），给一个回退入口就行
                    Text("目标分类不见了，重新选一个", fontSize = TypeScale.caption, color = Sub)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ActionChip("重选", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onClick = { mode = InlineMode.MERGE_PICK })
                        ActionChip("收起", Icons.Rounded.Close, onClick = onClose)
                    }
                } else {
                    val n = usageOf(c.id)
                    val kids = childCountOf(c.id)
                    Text(
                        if (c.parentId == 0L)
                            "「${c.name}」下有 $n 笔账单，将全部归入「${t.name}」；它下面的 $kids 个二级分类会整体挂到「${t.name}」下，之后「${c.name}」会被删除。"
                        else
                            "「${c.name}」下有 $n 笔账单，将全部归入「${t.name}」，「${c.name}」会被删除。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ActionChip("确认合并", Icons.AutoMirrored.Rounded.MergeType, danger = true, onClick = { onMerge(t) })
                        ActionChip("返回", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onClick = { mode = InlineMode.MERGE_PICK })
                        ActionChip("收起", Icons.Rounded.Close, onClick = onClose)
                    }
                }
            }

            InlineMode.MOVE_PICK -> {
                val options = moveTargetsOf(c, categories)
                Text("把「${c.name}」移到哪个一级分类下", fontSize = TypeScale.caption, color = Sub2)
                Spacer(Modifier.height(6.dp))
                if (options.isEmpty()) {
                    Text("没有其他一级分类可以放它", fontSize = TypeScale.body, color = Sub2)
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 208.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        options.forEach { t ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 40.dp)
                                    .clip(ContShapes.of(Radius.sm))
                                    .clickable {
                                        target = t
                                        mode = InlineMode.MOVE_CONFIRM
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(t.name, fontSize = TypeScale.body, color = Ink, modifier = Modifier.weight(1f))
                                Text(
                                    "${childCountOf(t.id)} 个二级",
                                    fontSize = TypeScale.caption,
                                    color = Muted
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    ActionChip("返回", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onClick = { mode = InlineMode.ACTIONS })
                    ActionChip("收起", Icons.Rounded.Close, onClick = onClose)
                }
            }

            InlineMode.MOVE_CONFIRM -> {
                val t = target
                if (t == null) {
                    Text("目标分类不见了，重新选一个", fontSize = TypeScale.caption, color = Sub)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ActionChip("重选", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onClick = { mode = InlineMode.MOVE_PICK })
                        ActionChip("收起", Icons.Rounded.Close, onClick = onClose)
                    }
                } else {
                    val n = usageOf(c.id)
                    val kids = childCountOf(c.id)
                    Text(
                        "「${c.name}」下有 $n 笔账单。移到「${t.name}」下之后，它自己的 $kids 个二级分类" +
                            "会并入它自己 —— 账单不丢，但那些细分名字没了；「${c.name}」成为「${t.name}」的二级分类。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ActionChip(
                            "确认移入",
                            Icons.Rounded.SubdirectoryArrowRight,
                            danger = true,
                            onClick = { onDemote?.invoke(t) }
                        )
                        ActionChip("返回", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onClick = { mode = InlineMode.MOVE_PICK })
                        ActionChip("收起", Icons.Rounded.Close, onClick = onClose)
                    }
                }
            }

            InlineMode.DELETE_CONFIRM -> {
                Text(
                    if (c.parentId == 0L) "删除「${c.name}」？它下面的二级分类会一起删除。"
                    else "删除「${c.name}」？",
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "已记账的账单会变成「未分类」，金额不受影响。",
                    fontSize = TypeScale.caption,
                    color = Sub
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    ActionChip("确认删除", Icons.Rounded.Delete, danger = true, onClick = onDelete)
                    ActionChip("取消", Icons.Rounded.Close, onClick = { mode = InlineMode.ACTIONS })
                }
            }
        }
    }
}

/**
 * 操作区里的一个按钮。
 *
 * 高度 36dp（14sp 文字 + 上下 8dp）：比 32dp 的「小标签」好点，又不会把一行挤成两行。
 * `danger` 用淡红底而不是纯红字 —— 删除是**这一块里唯一**需要被认出来的动作。
 */
@Composable
private fun ActionChip(
    text: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val tint = when {
        !enabled -> Muted
        danger -> Expense
        else -> Ink
    }
    Row(
        Modifier
            .heightIn(min = 36.dp)
            .clip(ContShapes.of(Radius.sm))
            .background(if (danger) Expense.copy(alpha = 0.10f) else CardWhite)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, fontSize = TypeScale.body, color = tint, fontWeight = FontWeight.SemiBold)
    }
}

/** 合并候选：同类型、不是自己；一级分类只能并入一级分类（这样它的二级分类才有地方挂） */
private fun mergeTargetsOf(from: Category, all: List<Category>): List<Category> {
    val sameType = all.filter { it.type == from.type && it.id != from.id }
    return if (from.parentId == 0L) sameType.filter { it.parentId == 0L } else sameType
}

/** 「移到分类下」的候选：同类型的其他一级分类（不含自己）——分类只允许两层，不能再往二级里塞 */
private fun moveTargetsOf(from: Category, all: List<Category>): List<Category> =
    all.filter { it.type == from.type && it.parentId == 0L && it.id != from.id }
        .sortedWith(compareBy({ it.sortOrder }, { it.id }))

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
            .clip(ContShapes.of(Radius.sm))
            .background(FieldBg)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    )
}
