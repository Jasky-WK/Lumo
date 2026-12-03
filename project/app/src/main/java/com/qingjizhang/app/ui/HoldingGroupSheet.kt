package com.qingjizhang.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.HoldingGroup
import com.qingjizhang.app.ui.components.ConfirmDialog
import com.qingjizhang.app.ui.components.IconAction
import com.qingjizhang.app.ui.components.IconBadge
import com.qingjizhang.app.ui.components.InlineEmpty
import com.qingjizhang.app.ui.components.InputDialog
import com.qingjizhang.app.ui.components.RowDivider
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.PrimaryBg
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.Track
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.addHoldingGroup
import com.qingjizhang.app.vm.deleteHoldingGroup
import com.qingjizhang.app.vm.moveHoldingGroup
import com.qingjizhang.app.vm.renameHoldingGroup
import kotlinx.coroutines.launch
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 基金分组管理面板（v2.79.0）。
 *
 * 用户原话：「基金分组就和账户分类一样」。所以做法完全照 [AccountTypeManagerSheet]：
 * 每个账本一份列表，能新建 / 改名 / 上下调序 / 删除。
 *
 * 唯一的差别在删除：**账户类型删掉是把账户迁走**，分组删掉是把持仓**退回未分组** ——
 * 分组只是理财账户页上的一个「篮子」，篮子里装的东西不会被扔掉。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HoldingGroupManagerSheet(
    vm: AppViewModel,
    onDismiss: () -> Unit
) {
    val groups by vm.holdingGroups.collectAsStateWithLifecycle()
    val holdings by vm.holdings.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<HoldingGroup?>(null) }
    var deleting by remember { mutableStateOf<HoldingGroup?>(null) }

    fun close() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    if (creating) {
        InputDialog(
            title = "新建基金分组",
            initial = "",
            label = "分组名称",
            inSheet = true,
            onConfirm = {
                vm.addHoldingGroup(it)
                creating = false
            },
            onDismiss = { creating = false }
        )
    }
    renaming?.let { g ->
        InputDialog(
            title = "重命名分组",
            initial = g.name,
            label = "分组名称",
            inSheet = true,
            onConfirm = {
                vm.renameHoldingGroup(g, it)
                renaming = null
            },
            onDismiss = { renaming = null }
        )
    }
    deleting?.let { g ->
        val used = holdings.count { it.groupId == g.id }
        ConfirmDialog(
            title = "删除分组「${g.name}」？",
            text = if (used == 0) {
                "这个分组里还没有子账户，删除不影响任何数据。"
            } else {
                "组里 $used 只子账户会回到「未分组」，持仓、流水、金额一律不动 —— 删的只是篮子，不是篮子里的东西。"
            },
            confirmText = "删除",
            danger = true,
            inSheet = true,
            onConfirm = {
                vm.deleteHoldingGroup(g)
                deleting = null
            },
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
            Text("管理基金分组", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "分组按账本独立，只决定理财账户页怎么摆：把「指数」「债券」「黄金」这类分开放，一眼看得清。" +
                    "上下箭头调整顺序；删分组时里面的子账户会退回「未分组」，不会被删掉。",
                fontSize = TypeScale.caption,
                color = Sub,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(10.dp))

            groups.forEachIndexed { i, g ->
                val count = holdings.count { it.groupId == g.id }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconBadge(
                        Icons.Rounded.FolderOpen,
                        Primary,
                        size = 34.dp,
                        iconSize = 18.dp,
                        radius = 11.dp
                    )
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            g.name,
                            fontSize = TypeScale.body,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            if (count == 0) "还没有子账户" else "$count 只子账户",
                            fontSize = TypeScale.caption,
                            color = Sub
                        )
                    }
                    val canUp = i > 0
                    val canDown = i < groups.lastIndex
                    IconAction(
                        Icons.Rounded.KeyboardArrowUp,
                        { if (canUp) vm.moveHoldingGroup(g, -1) },
                        tint = if (canUp) Sub2 else Track,
                        size = 18.dp
                    )
                    IconAction(
                        Icons.Rounded.KeyboardArrowDown,
                        { if (canDown) vm.moveHoldingGroup(g, 1) },
                        tint = if (canDown) Sub2 else Track,
                        size = 18.dp
                    )
                    IconAction(Icons.Rounded.Edit, { renaming = g }, tint = Sub, size = 18.dp)
                    IconAction(Icons.Rounded.Delete, { deleting = g }, tint = Expense, size = 18.dp)
                }
                if (i < groups.lastIndex) RowDivider()
            }

            // 未分组不是可以编辑的分组，说明一下它永远在最后
            if (groups.isEmpty()) {
                InlineEmpty(
                    Icons.Rounded.FolderOpen,
                    "还没有分组",
                    "不建分组也能用：所有子账户就排在一起。想按「指数 / 债券 / 黄金」分开时再来建"
                )
            } else if (holdings.any { it.groupId == 0L }) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "还有 " + holdings.count { it.groupId == 0L } + " 只没分组，会排在最下面（「未分组」）",
                    fontSize = TypeScale.caption,
                    color = Sub,
                    lineHeight = 16.sp
                )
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
                    Text("新建分组", fontSize = TypeScale.body, fontWeight = FontWeight.Bold, color = Primary)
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
