package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.ui.theme.GlassArea
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.GlassShapes
import com.qingjizhang.app.ui.theme.Income
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.liquidGlass
import com.qingjizhang.app.vm.SavedEntryEvent
import kotlinx.coroutines.delay

/**
 * v2.97.0 · 记完一笔的**顶部液态玻璃提示**（对标存根 `toast.dart`）。
 *
 * ## 为什么要自己写一个
 * 存根不是底部 snackbar，是一条压在首页大标题上的**胶囊**：暖白半透、背景被真折射揉进去、
 * 一圈细白边 + 轻投影，左边一颗绿色对勾，右边（只有随手记）一颗蓝色「撤销」。
 * 底部 snackbar 表达不了这件事 —— 它出现在拇指区，而「刚记完」这件事要出现在眼睛正前方。
 *
 * ## 三条硬规矩
 * 1. **只在首页画**（由 AppRoot 决定，不是这里判断）：别的页面顶上是别的页面的标题，
 *    凭空压一条会挡住人家正在看的东西，那些页面退回底部 snackbar。
 * 2. **必须画在 NavHost 那块 layer 外面**（AppRoot 里和底栏 / 玻璃浮层同一层）。
 *    [backdrop] 采的正是 NavHost 的图层，画在里面就是「自己采自己」= native 崩。
 * 3. 玻璃总开关关掉时 `liquidGlass` 自己会降级成实心面，文字仍用 [Ink]，不会黑底黑字。
 *
 * ## 生命周期
 * 进场（下滑 + 淡入）→ 停 [HOLD_MILLIS] → 退场（淡出）→ [onDismiss]。
 * 父层按 `event.txnId` 给 key，所以连着记两笔时整条重建、计时重来，不会叠两条。
 */
private const val HOLD_MILLIS = 3000L
private const val EXIT_MILLIS = 240L

@Composable
internal fun SavedEntryToast(
    event: SavedEntryEvent,
    /** AppRoot 那块 NavHost 图层的采样源；null = 走仿制玻璃 */
    backdrop: Backdrop?,
    onUndo: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val motion = LocalAppMotion.current
    val conf = LocalConfiguration.current
    var shown by remember { mutableStateOf(false) }

    LaunchedEffect(event.txnId) {
        shown = true
        delay(HOLD_MILLIS)
        shown = false
        delay(EXIT_MILLIS)
        onDismiss()
    }

    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = motion.quick(200),
        label = "savedToastAlpha"
    )
    // 进场从上方 -14dp 落下来，退场往回缩一点 —— 与存根「从顶上长出来」的方向一致
    val offsetDp by animateFloatAsState(
        targetValue = if (shown) 0f else -14f,
        animationSpec = motion.settle(),
        label = "savedToastOffset"
    )

    Row(
        modifier = Modifier
            .graphicsLayer {
                this.alpha = alpha
                translationY = offsetDp * density
            }
            .widthIn(max = (conf.screenWidthDp - 32).dp)
            .liquidGlass(
                level = GlassLevel.Regular,
                shape = GlassShapes.Pill,
                backdrop = backdrop,
                // 这条只在记完账那 3 秒存在，按「卡片玻璃」那个开关走
                area = GlassArea.Card
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.CheckCircleOutline,
            contentDescription = null,
            tint = Income,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            event.toastText,
            fontSize = TypeScale.body,
            color = Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (event.undoable) {
            Spacer(Modifier.width(6.dp))
            Text(
                "撤销",
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                color = Primary,
                modifier = Modifier
                    .clip(ContShapes.of(Radius.sm))
                    .clickable { onUndo(event.txnId) }
                    // 触摸目标 ≥36dp（铁律），视觉上靠文字本身边距撑起来
                    .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                maxLines = 1
            )
        }
    }
}
