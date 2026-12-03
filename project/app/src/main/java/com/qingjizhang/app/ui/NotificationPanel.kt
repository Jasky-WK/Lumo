package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.components.IconAction
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.vm.AppNotice
import com.qingjizhang.app.vm.NoticeLevel
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 通知面板内容（v2.39.0 · 总清单 §9）。
 *
 * 放进 `GlassOverlay` 的浮层里显示 —— 纯列表、无输入框，符合玻璃浮层的第⑦条铁律
 * （带输入框的弹窗绝不走浮层）。宿主是主页（主窗口），所以不会有层级问题。
 *
 * 三级分组的意义：让用户一眼知道「哪些必须动手」「哪些看一眼就行」「哪些只是顺便说说」。
 */
@Composable
internal fun NotificationPanelBody(
    notices: List<AppNotice>,
    unreadCount: Int,
    onAction: (AppNotice) -> Unit,
    onSecondary: (AppNotice) -> Unit,
    onAckAll: () -> Unit,
    onClose: () -> Unit
) {
    // 标题行
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("通知", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
        if (unreadCount > 0) {
            Spacer(Modifier.width(6.dp))
            Text(
                unreadCount.toString(),
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.Bold,
                color = OnPrimary,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Expense)
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        if (unreadCount > 0) {
            Text(
                "全部已读",
                fontSize = TypeScale.sub,
                fontWeight = FontWeight.SemiBold,
                color = Primary,
                modifier = Modifier
                    .clip(ContShapes.of(Radius.sm))
                    .clickable { onAckAll() }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
        IconAction(Icons.Rounded.Close, onClose, tint = Sub, size = 18.dp)
    }

    if (notices.isEmpty()) {
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier.fillMaxWidth().padding(vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("没有需要处理的事", fontSize = TypeScale.body, color = Sub)
            Spacer(Modifier.height(4.dp))
            Text(
                "补记、未选账户、异常账单、月末结账都会收在这里",
                fontSize = TypeScale.caption,
                color = Muted2
            )
        }
        return
    }

    Spacer(Modifier.height(12.dp))

    NoticeLevel.entries.forEach { level ->
        val group = notices.filter { it.level == level }
        if (group.isEmpty()) return@forEach
        Spacer(Modifier.height(if (level == NoticeLevel.TODO) 0.dp else 14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(
                        when (level) {
                            NoticeLevel.TODO -> Expense
                            NoticeLevel.REMIND -> Orange
                            NoticeLevel.FIND -> Sky
                        }
                    )
            )
            Spacer(Modifier.width(6.dp))
            Text(
                level.label,
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.Bold,
                color = Sub
            )
            Spacer(Modifier.width(6.dp))
            Text("${group.size}", fontSize = TypeScale.caption, color = Muted2)
        }
        Spacer(Modifier.height(6.dp))
        group.forEach { n ->
            NoticeRow(n, onAction = { onAction(n) }, onSecondary = { onSecondary(n) })
            Spacer(Modifier.height(6.dp))
        }
    }

    Spacer(Modifier.height(4.dp))
    Text(
        "「发现」不计入角标：只是顺便告诉你，不需要处理",
        fontSize = TypeScale.caption,
        color = Muted2,
        lineHeight = 16.sp
    )
}

@Composable
private fun NoticeRow(
    n: AppNotice,
    onAction: () -> Unit,
    onSecondary: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.md))
            .background(FieldBgAlt)
            .padding(horizontal = 11.dp, vertical = 10.dp)
    ) {
        Text(
            n.title,
            fontSize = TypeScale.sub,
            fontWeight = FontWeight.SemiBold,
            color = Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (n.detail.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                n.detail,
                fontSize = TypeScale.caption,
                color = Sub,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (n.action != null || n.secondary != null) {
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                n.action?.let { a ->
                    Text(
                        a,
                        fontSize = TypeScale.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = Primary,
                        modifier = Modifier
                            .clip(ContShapes.of(Radius.sm))
                            .background(PrimaryBg)
                            .clickable { onAction() }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
                if (n.action != null && n.secondary != null) Spacer(Modifier.width(8.dp))
                n.secondary?.let { s ->
                    Text(
                        s,
                        fontSize = TypeScale.caption,
                        color = Sub,
                        modifier = Modifier
                            .clip(ContShapes.of(Radius.sm))
                            .clickable { onSecondary() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
