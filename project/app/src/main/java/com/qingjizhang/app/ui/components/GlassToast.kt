package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.GlassArea
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.GlassShapes
import com.qingjizhang.app.ui.theme.Income
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.WarnIcon
import com.qingjizhang.app.ui.theme.liquidGlass
import com.qingjizhang.app.vm.AppToast
import com.qingjizhang.app.vm.ToastTone
import kotlinx.coroutines.delay

/**
 * v2.98.0 · **顶部液态玻璃通知**（对标存根 `toast.dart`）。
 *
 * ## 它是什么
 * 全 App 所有通知在首页都走这一条：暖白半透的胶囊，背景被真折射揉进去，一圈细白边 + 轻投影。
 * 存根不是底部 snackbar —— 它压在**眼睛正前方**，因为「刚记完 / 刚删掉」这件事就该出现在那儿。
 *
 * ## 三条硬规矩
 * 1. **只在首页画**（由 AppRoot 决定，不是这里判断）：别的页面顶上是别的页面的标题，
 *    凭空压一条会挡住人家正在看的东西，那些页面退回底部提示条。
 * 2. **必须画在 NavHost 那块 layer 外面**（AppRoot 里和底栏 / 玻璃浮层同一层）。
 *    [backdrop] 采的正是 NavHost 的图层，画在里面就是「自己采自己」= native 崩。
 * 3. 玻璃总开关关掉时 `liquidGlass` 自己会降级成实心面，文字仍用 [Ink]，不会黑底黑字。
 *
 * ## 位置
 * **不是压在标题上**（v2.97 的做法，会和右上角那三颗玻璃按钮打架），
 * 而是落在「月结条」那一行 —— 由首页上报锚点，AppRoot 只负责把胶囊放到那个 y。
 *
 * ## 生命周期
 * 进场（下滑 + 淡入）→ 停 [holdMillis] → 退场（淡出）→ [onDismiss]。
 * 父层按 `toast.id` 给 key，所以连着来两条时整条重建、计时重来，不会叠两层。
 */
private const val EXIT_MILLIS = 240L

/**
 * 胶囊的固定高度（20dp 图标 + 上下各 9dp 内边距）。
 *
 * 宿主拿它做垂直居中：锚点给的是月结条那一行的**中线**，胶囊要压在同一条线上。
 */
internal val GlassToastHeight = 38.dp

/** 带动作（撤销）的多停一秒 —— 用户得有时间把手指移过去 */
private fun holdMillisOf(n: AppToast): Long = if (n.hasAction) 4000L else 3000L

@Composable
internal fun GlassToast(
    toast: AppToast,
    /** AppRoot 那块 NavHost 图层的采样源；null = 走仿制玻璃 */
    backdrop: Backdrop?,
    onAction: () -> Unit,
    onDismiss: () -> Unit
) {
    val motion = LocalAppMotion.current
    val conf = LocalConfiguration.current
    var shown by remember { mutableStateOf(false) }

    LaunchedEffect(toast.id) {
        shown = true
        delay(holdMillisOf(toast))
        shown = false
        if (motion.enabled) delay(EXIT_MILLIS)
        onDismiss()
    }

    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = motion.quick(200),
        label = "toastAlpha"
    )
    // 进场从上方 -14dp 落下来，退场往回缩一点 —— 与存根「从顶上长出来」的方向一致
    val offsetDp by animateFloatAsState(
        targetValue = if (shown || motion.level < com.qingjizhang.app.ui.theme.AppMotionLevel.Standard) 0f else -10f,
        animationSpec = motion.settle(),
        label = "toastOffset"
    )

    Row(
        modifier = Modifier
            .semantics { liveRegion = LiveRegionMode.Polite }
            .graphicsLayer {
                this.alpha = alpha
                translationY = offsetDp * density
            }
            .widthIn(max = (conf.screenWidthDp - 28).dp)
            .liquidGlass(
                level = GlassLevel.Regular,
                shape = GlassShapes.Pill,
                backdrop = backdrop,
                // 这条只在通知那几秒存在，按「卡片玻璃」那个开关走
                area = GlassArea.Card
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val (icon, tint) = toneVisual(toast.tone)
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            toast.text,
            fontSize = TypeScale.body,
            color = Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (toast.hasAction) {
            Spacer(Modifier.width(6.dp))
            Text(
                toast.actionLabel,
                fontSize = TypeScale.body,
                fontWeight = FontWeight.Bold,
                color = Primary,
                modifier = Modifier
                    .clip(ContShapes.of(Radius.sm))
                    .clickable { onAction() }
                    // 触摸目标 ≥36dp（铁律），视觉上靠文字本身边距撑起来
                    .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                maxLines = 1
            )
        }
    }
}

/** 语气 → 图标 + 颜色。成功绿勾 / 提示蓝 i / 提醒橙叹 / 错误红叉 */
@Composable
private fun toneVisual(tone: ToastTone): Pair<ImageVector, androidx.compose.ui.graphics.Color> =
    when (tone) {
        ToastTone.Success -> Icons.Rounded.CheckCircleOutline to Income
        ToastTone.Info -> Icons.Rounded.Info to Primary
        ToastTone.Warn -> Icons.Rounded.WarningAmber to WarnIcon
        ToastTone.Error -> Icons.Rounded.ErrorOutline to Expense
    }
