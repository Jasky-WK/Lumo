package com.qingjizhang.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 删除账单：先问一句「账户余额怎么处理」，再进回收站。
 *
 * v2.26.0：优先走**玻璃浮层**（`GlassOverlay`，玻璃边缘会把背后的账单吸进去），
 * 拿不到浮层通道时退回系统 Dialog。两条路的内容完全一致，只有按钮容器不同。
 *
 * ⚠️ [keepBalance] 必须留在本函数作用域里 remember，**不能挪进浮层的内容 lambda**：
 * 读到它的是浮层那次组合，挪进去之后每次 `show()` 都会重置成「余额跟着动」，
 * 用户刚选的选项会自己弹回去。
 */
@Composable
fun TxnDeleteDialog(
    summary: String,
    onDismiss: () -> Unit,
    onConfirm: (keepBalance: Boolean) -> Unit
) {
    var keepBalance by remember { mutableStateOf(false) }

    val overlay = LocalGlassOverlay.current
    // 浮层内容只创建一次，回调要用最新值，不能捕获首次组合时那个 lambda
    val confirmNow = rememberUpdatedState(onConfirm)
    val dismissNow = rememberUpdatedState(onDismiss)

    // v2.37.0：只有还在主窗口里才能走浮层。在 ModalBottomSheet / Dialog 里时浮层会被
    // 那个独立窗口整个盖住，必须落回系统 Dialog。
    if (overlay != null && inMainWindow()) {
        LaunchedEffect(Unit) {
            overlay.show("txn_delete", onDismiss = { dismissNow.value() }) {
                Text(
                    "删除这笔账单？",
                    fontSize = TypeScale.title,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
                Spacer(Modifier.height(12.dp))
                DeleteBody(summary, keepBalance) { keepBalance = it }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    GlassButton("取消", onClick = { dismissNow.value() }, primary = false)
                    Spacer(Modifier.width(10.dp))
                    GlassButton(
                        "确认删除",
                        onClick = { confirmNow.value(keepBalance) },
                        accentOverride = Expense
                    )
                }
            }
        }
        // 页面把弹窗状态置 false 时本组件会被移出组合，这里顺手收掉浮层
        DisposableEffect(Unit) { onDispose { overlay.dismiss() } }
        return
    }

    AppDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        shape = GlassShapes.Dialog,
        confirmButton = {
            Button(
                onClick = { onConfirm(keepBalance) },
                colors = ButtonDefaults.buttonColors(containerColor = Expense)
            ) {
                Text("确认删除", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Primary) }
        },
        title = { Text("删除这笔账单？", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = { DeleteBody(summary, keepBalance) { keepBalance = it } }
    )
}

/** 两条路径共用的问题正文 */
@Composable
private fun DeleteBody(summary: String, keepBalance: Boolean, onPick: (Boolean) -> Unit) {
    Column {
        if (summary.isNotBlank()) {
            Text(summary, fontSize = TypeScale.body, color = Sub)
            Spacer(Modifier.height(12.dp))
        }
        Text("删除后账户余额怎么处理？", fontSize = TypeScale.sub, color = Sub)
        Spacer(Modifier.height(8.dp))
        DeleteOption(
            selected = !keepBalance,
            title = "余额跟着动（推荐）",
            desc = "删除后账户余额自动回滚，就像这笔账没记过。",
            onClick = { onPick(false) }
        )
        Spacer(Modifier.height(8.dp))
        DeleteOption(
            selected = keepBalance,
            title = "余额保持不变",
            desc = "记录照删（收支统计里不再出现），同时补一笔「不计收支」的漏记款 · 余额调整，把余额补回现在的数值。",
            onClick = { onPick(true) }
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "删除的记录会进「回收站」，保留 30 天，期间可以随时还原。",
            fontSize = TypeScale.caption,
            color = Sub,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun DeleteOption(
    selected: Boolean,
    title: String,
    desc: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.md))
            .clickable { onClick() },
        shape = ContShapes.of(Radius.md),
        color = if (selected) PrimaryBg else FieldBgAlt,
        border = if (selected) BorderStroke(1.4.dp, Primary) else null
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, fontSize = TypeScale.section, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text(desc, fontSize = TypeScale.caption, color = Sub, lineHeight = 16.sp)
        }
    }
}
