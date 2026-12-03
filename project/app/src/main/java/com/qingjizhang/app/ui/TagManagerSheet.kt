package com.qingjizhang.app.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.TagEntity
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.deleteTag
import com.qingjizhang.app.vm.renameTag
import com.qingjizhang.app.vm.saveTag
import com.qingjizhang.app.vm.setTagColor
import com.qingjizhang.app.vm.tagUsage
import kotlinx.coroutines.launch
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 标签管理面板（N38）：对当前账本的标签做新建 / 重命名 / 删除。
 * 样式与「互转类型管理」（TransferKindManagerSheet）保持一致。
 * 删除只影响账单与标签的关联，账单本身、金额与统计都不受影响。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TagManagerSheet(
    vm: AppViewModel,
    onDismiss: () -> Unit,
    /** N54：点某个标签查看它名下的全部账单 */
    onOpenTag: (TagEntity) -> Unit = {}
) {
    val tags by vm.tags.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<TagEntity?>(null) }
    var deleting by remember { mutableStateOf<TagEntity?>(null) }
    // v2.43.0：标签颜色 —— 点徽标打开调色板
    var coloring by remember { mutableStateOf<TagEntity?>(null) }

    coloring?.let { t ->
        TagColorDialog(
            tagName = t.name,
            current = t.colorIndex,
            onPick = { idx ->
                vm.setTagColor(t, idx)
                coloring = null
            },
            onDismiss = { coloring = null }
        )
    }

    fun close() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    if (creating) {
        InputDialog(
            title = "新建标签",
            initial = "",
            label = "标签名称，如：出差",
            onConfirm = { name -> scope.launch { vm.saveTag(name) } },
            onDismiss = { creating = false }
        )
    }
    renaming?.let { t ->
        InputDialog(
            title = "重命名标签",
            initial = t.name,
            label = "标签名称",
            onConfirm = { vm.renameTag(t, it) },
            onDismiss = { renaming = null }
        )
    }
    deleting?.let { t ->
        val used = vm.tagUsage(t)
        ConfirmDialog(
            title = "删除标签「${t.name}」？",
            text = if (used == 0) {
                "该标签还没有用在任何账单上，删除后不会影响任何账单。"
            } else {
                "已有 $used 笔账单用了这个标签。删除后这些账单会同时移除该标签；" +
                    "账单本身、金额与收支统计都不受影响。"
            },
            confirmText = "删除",
            danger = true,
            // 弹窗写在 ModalBottomSheet 外面，组合上算「主窗口」→ 必须显式关浮层（v2.37.1）
            inSheet = true,
            onConfirm = { vm.deleteTag(t) },
            onDismiss = { deleting = null }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardWhite
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Text("标签管理", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "标签按账本独立，可新建 / 重命名 / 删除，点调色板可改颜色。" +
                    "记一笔时可为每笔账单选择多个标签；" +
                    "删除标签只会移除账单上的该标签，账单本身不受影响。",
                fontSize = TypeScale.caption,
                color = Sub,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(10.dp))

            tags.forEachIndexed { i, t ->
                val count = vm.tagUsage(t)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // N54：点标签主体（图标 + 名称）查看该标签下的全部账单
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(ContShapes.of(Radius.md))
                            .clickable(enabled = count > 0) {
                                close()
                                onOpenTag(t)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconBadge(
                            Icons.Rounded.Label,
                            tagColor(t),
                            size = 34.dp,
                            iconSize = 18.dp,
                            radius = 11.dp
                        )
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.name, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                if (count == 0) "暂无账单" else "$count 笔账单 · 点击查看",
                                fontSize = TypeScale.caption,
                                color = Sub
                            )
                        }
                    }
                    // v2.43.0：调色板按钮（放在这里而不是藏在徽标上 —— 徽标在可点区域里，点它等于「看账单」）
                    IconAction(
                        Icons.Rounded.Palette,
                        { coloring = t },
                        tint = tagColor(t),
                        size = 17.dp,
                        contentDescription = "改颜色"
                    )
                    IconAction(Icons.Rounded.Edit, { renaming = t }, tint = Sub, size = 18.dp)
                    IconAction(Icons.Rounded.Delete, { deleting = t }, tint = Expense, size = 18.dp)
                }
                if (i < tags.lastIndex) RowDivider()
            }

            if (tags.isEmpty()) {
                InlineEmpty(Icons.Rounded.Label, "还没有标签", "点下面的「新建标签」添加")
            }

            Spacer(Modifier.height(12.dp))
            Surface(
                Modifier
                    .fillMaxWidth()
                    .clickable { creating = true },
                shape = ContShapes.of(Radius.md),
                color = PrimaryBg
            ) {
                Row(
                    Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, null, tint = Primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("新建标签", fontSize = TypeScale.body, fontWeight = FontWeight.Bold, color = Primary)
                }
            }
            Spacer(Modifier.height(10.dp))
            Surface(
                Modifier
                    .fillMaxWidth()
                    .clickable { close() },
                shape = ContShapes.of(Radius.md),
                color = FieldBg
            ) {
                Text(
                    "完成",
                    textAlign = TextAlign.Center,
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.Bold,
                    color = Sub2,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        }
    }
}

/**
 * 标签调色板（v2.43.0 · §3.3）：8 个色点，点一下立即生效、关窗。
 *
 * 为什么不放在标签行里直接展开：标签行整体是可点区域（点它 = 看该标签的账单），
 * 往行里再塞 8 个色点会变成「点哪都跳转」，所以走独立弹窗。
 * 弹窗写在 `ModalBottomSheet { }` 之外 → 组合上算主窗口，**必须显式 `inSheet = true`**（弹窗宿主铁律）。
 */
@Composable
private fun TagColorDialog(
    tagName: String,
    current: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        inSheet = true,
        containerColor = CardWhite,
        title = { Text("标签颜色", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "「$tagName」的颜色只用于展示（徽标、色点），不影响金额与统计。",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(12.dp))
                // 两行四列：8 个一行在小屏上会被挤扁
                TagPalette.indices.chunked(4).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { idx ->
                            val on = idx == Math.floorMod(current, TagPalette.size)
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(CircleShape)
                                    .clickable { onPick(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(tagColor(idx)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (on) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = TagColorNames[idx],
                                            tint = OnPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    "当前：${TagColorNames[Math.floorMod(current, TagColorNames.size)]}",
                    fontSize = TypeScale.caption,
                    color = Muted2
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = Primary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
