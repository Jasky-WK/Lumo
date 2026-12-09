package com.qingjizhang.app.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.BillTemplate
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.deleteTemplate
import com.qingjizhang.app.vm.newTemplateDraft
import com.qingjizhang.app.vm.reorderTemplates
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * v2.97.0 · 随手记管理页（= 原「记账模板」页，与首页随手记是**同一份数据**）。
 *
 * ## 为什么合并
 * 存根的随手记是「记住上次的服务 + 金额，一点即记」，我们手里现成的东西就是记账模板
 * （`bill_template`）：一条模板 = 一笔常用的账。再造一套新表只会让同一个东西有两个入口、
 * 两份排序、两套备份规则。所以这一版只做三件事：把标题/文案换成随手记的话术、
 * 补上「＋ 新建」、把排序从「用得多的靠前」改成**可拖拽**（存根右侧那颗 ≡）。
 *
 * ## 版式（照存根截图）
 * 顶栏左返回 / 右加号 → 大标题「随手记」→ 一段说明 → 卡片列表：
 * 图标 · 名称 · 「分类 · 账户」 · 金额 · 拖拽把手。列表干净，**不常驻删除按钮**：
 * 左滑露出「修改 / 删除」（全站 [SwipeRow] 那一套），点一行是编辑。
 *
 * ## 三条实现约束
 * 1. 新建只能在这里（`＋`）：记一笔面板里「存为模板」照旧保留，两个入口写同一张表。
 * 2. 拖拽只改 `sortOrder`，**不改任何别的字段**（拖拽期间别的字段可能刚被改过）。
 * 3. 列表用 `Column + verticalScroll`：模板数量级只有十几条，不需要懒加载，
 *    被拖的行靠 `graphicsLayer` 位移 + `zIndex` 画在上面（与 [AccountSortScreen] 同一套）。
 */
private val ROW_HEIGHT = 62.dp
private val ROW_GAP = 8.dp

@Composable
internal fun TemplateScreen(vm: AppViewModel, onBack: () -> Unit) {
    val templates by vm.templates.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val catById = remember(categories) { categories.associateBy { it.id } }
    val accName = remember(accounts) { accounts.associate { it.id to it.name } }

    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val swipe = rememberSwipeOpenState(scrollState.isScrollInProgress)

    var editing by remember { mutableStateOf<BillTemplate?>(null) }
    var newDraft by remember { mutableStateOf<BillTemplate?>(null) }
    var deleting by remember { mutableStateOf<BillTemplate?>(null) }

    // ---- 拖拽会话（列表只在「没在拖」时跟随数据源重建） ----
    val rows = remember { mutableStateListOf<BillTemplate>() }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    val dragOffset = remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val density = LocalDensity.current
    val rowPx = with(density) { (ROW_HEIGHT + ROW_GAP).toPx() }
    val swapThreshold = rowPx * 0.5f

    LaunchedEffect(templates) {
        if (draggingId != null) return@LaunchedEffect
        rows.clear()
        rows.addAll(templates)
    }

    /** 跟手时换位：越过半行就与邻居对调，并把这半行从位移里扣掉（行始终贴在手指下） */
    fun applyDrag() {
        val id = draggingId ?: return
        var idx = rows.indexOfFirst { it.id == id }
        if (idx < 0) return
        var guard = rows.size + 1
        while (guard-- > 0 && dragOffset.value > swapThreshold && idx < rows.lastIndex) {
            val tmp = rows[idx]
            rows[idx] = rows[idx + 1]
            rows[idx + 1] = tmp
            idx++
            dragOffset.value -= rowPx
        }
        guard = rows.size + 1
        while (guard-- > 0 && dragOffset.value < -swapThreshold && idx > 0) {
            val tmp = rows[idx]
            rows[idx] = rows[idx - 1]
            rows[idx - 1] = tmp
            idx--
            dragOffset.value += rowPx
        }
    }

    deleting?.let { t ->
        ConfirmDialog(
            title = "删除随手记「${t.name}」？",
            text = "只删这一条，已经记过的账单不受任何影响。",
            confirmText = "删除",
            danger = true,
            onConfirm = { vm.deleteTemplate(t); deleting = null },
            onDismiss = { deleting = null }
        )
    }

    // 编辑：复用记一笔面板（分类树 / 账户 / 标签 / 口径那里本来就齐）
    editing?.let { t ->
        AddEntrySheet(
            vm = vm,
            request = AddSheetRequest(editingTemplate = t),
            onDismiss = { editing = null }
        )
    }
    // 新建：id = 0 的草稿，面板据此走「插入」而不是「更新」
    newDraft?.let { t ->
        AddEntrySheet(
            vm = vm,
            request = AddSheetRequest(editingTemplate = t),
            onDismiss = { newDraft = null }
        )
    }

    GlassPageScaffold(
        title = "随手记",
        onBack = onBack,
        actions = {
            IconAction(
                Icons.Rounded.Add,
                onClick = { scope.launch { newDraft = vm.newTemplateDraft() } },
                contentDescription = "新建随手记"
            )
        }
    ) { chromeTop ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = chromeTop, bottom = 32.dp)
        ) {
            Text(
                "常买的小东西设好金额和付款账户，在首页点一下就记一笔（时间是现在）。" +
                    "金额留空的那几条，点一下会打开记一笔面板让你补。",
                fontSize = TypeScale.body,
                color = Sub,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            Spacer(Modifier.height(10.dp))

            if (rows.isEmpty()) {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    CardBox {
                        InlineEmpty(
                            icon = Icons.Rounded.Bookmark,
                            title = "还没有随手记",
                            hint = "点右上角 ＋ 新建一条；也可以在记一笔面板顶部把刚记的那笔「存为模板」。"
                        )
                    }
                }
            } else {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    rows.forEach { t ->
                        // 稳定 key：换位后 Compose 移动节点而不是按位置复用，
                        // 否则 pointerInput 会被重建、拖动途中手势直接断掉
                        key(t.id) {
                            val dragging = t.id == draggingId
                            Box(
                                Modifier
                                    .zIndex(if (dragging) 1f else 0f)
                                    .graphicsLayer {
                                        // 只在绘制阶段读，不触发重组
                                        if (dragging) translationY = dragOffset.value
                                    }
                            ) {
                                SwipeRow(
                                    onEdit = { editing = t },
                                    onDelete = { deleting = t },
                                    expanded = swipe.isOpen(t.id),
                                    anyExpanded = swipe.id != null,
                                    onExpand = { swipe.setOpen(t.id, true) },
                                    onCollapse = { swipe.setOpen(t.id, false) },
                                    onTap = { editing = t },
                                    cardShape = ContShapes.of(Radius.row),
                                    modifier = Modifier.padding(bottom = ROW_GAP)
                                ) {
                                    QuickRowContent(
                                        template = t,
                                        category = catById[t.categoryId],
                                        accountName = accName[t.accountId].orEmpty(),
                                        dragging = dragging,
                                        onDragStart = {
                                            settleJob?.cancel()
                                            draggingId = t.id
                                            dragOffset.value = 0f
                                        },
                                        onDrag = { dy ->
                                            dragOffset.value += dy
                                            applyDrag()
                                        },
                                        onDragEnd = {
                                            // 松手才落库：拖动期间只改本地顺序
                                            vm.reorderTemplates(rows.toList())
                                            val leftover = dragOffset.value
                                            settleJob = scope.launch {
                                                animate(leftover, 0f, animationSpec = tween(110)) { v, _ ->
                                                    dragOffset.value = v
                                                }
                                                draggingId = null
                                                dragOffset.value = 0f
                                            }
                                        },
                                        onDragCancel = {
                                            settleJob?.cancel()
                                            draggingId = null
                                            dragOffset.value = 0f
                                            rows.clear()
                                            rows.addAll(templates)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "拖动右侧 ≡ 调整顺序，首页那条横带跟着变；左滑一行可以修改或删除。",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

/** 一行随手记：图标 · 名称 / 「分类 · 账户」 · 金额 · 拖拽把手（照存根截图） */
@Composable
private fun QuickRowContent(
    template: BillTemplate,
    category: Category?,
    accountName: String,
    dragging: Boolean,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(
            categoryIcon(category, template.name) ?: Icons.Rounded.Bookmark,
            categoryColor(category, template.name),
            size = 40.dp,
            iconSize = 20.dp,
            radius = Radius.cell
        )
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                template.name.ifBlank { "未命名" },
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                quickRowSubtitle(template, category, accountName),
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            if (template.amountCents > 0L) "¥" + Money.text(template.amountCents) else "未设金额",
            fontSize = TypeScale.body,
            fontWeight = FontWeight.SemiBold,
            color = if (template.amountCents > 0L) Ink else Sub,
            maxLines = 1
        )
        Spacer(Modifier.width(4.dp))
        // 只有这块把手接收拖动手势，行的其它区域留给「左滑 / 点击」
        Box(
            Modifier
                .size(width = 44.dp, height = 44.dp)
                .clip(ContShapes.of(Radius.md))
                .pointerInput(template.id) {
                    detectDragGestures(
                        onDragStart = { onDragStart() },
                        onDrag = { change, delta ->
                            change.consume()
                            onDrag(delta.y)
                        },
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragCancel() }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.DragHandle,
                contentDescription = "按住拖动排序",
                tint = if (dragging) Primary else Sub2,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * 副标题：分类 · 账户（存根截图里就是「咖啡饮品 · 微信」）。
 *
 * 收入模板前面补一个「收入」—— 同一张列表里两类混着，光看分类名分不出是收是支。
 * 分类 / 账户被删过的写「未选」，不写空白：空白会被读成「这一行没内容」。
 */
private fun quickRowSubtitle(
    t: BillTemplate,
    category: Category?,
    accountName: String
): String = buildList {
    if (t.type == TxnType.INCOME) add("收入")
    add(category?.name ?: "未选分类")
    add(accountName.ifBlank { "未选账户" })
}.joinToString(" · ")
