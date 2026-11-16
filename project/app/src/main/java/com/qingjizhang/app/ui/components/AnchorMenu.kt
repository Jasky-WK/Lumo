package com.qingjizhang.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.qingjizhang.app.ui.theme.GlassArea
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.liquidGlass
import kotlin.math.roundToInt

/** 锚点菜单的一项 */
data class AnchorMenuItem(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit
)

/** 面板贴在锚点图标的哪一侧展开：左对齐（左上角按钮）或右对齐（右上角按钮） */
enum class AnchorSide { Start, End }

/**
 * v2.44.0 · 锚点面板（morph）。
 *
 * ## 它做的事
 * 点顶栏某个图标，**图标本身**长大成一张面板：起点的矩形就是图标的位置和尺寸，
 * 终点是 [targetWidth] × [targetHeight] 的玻璃面板；这一路上位置、尺寸连续插值，
 * 所以看到的不是一个新东西盖上来，而是「同一块材料被拉成了面板」。
 *
 * ## 圆角为什么定死 20dp
 * 起点是 40dp 的圆钮 —— 40dp 方块 + 20dp 圆角就是正圆，所以**不需要**插值圆角：
 * 动画第一帧它天然是圆的，到最后是 20dp 圆角的卡片，中间每一帧都是合理形状。
 * 反过来给圆角做插值会让 [liquidGlass] 的 shape 每帧变一次，等于每帧重建裁剪层，
 * 通知面板那种内容多的场景会明显掉帧。
 *
 * ## 和厘米记账的差别（诚实说明）
 * 厘米是真·morph：它把面板和按钮写进**同一个 AGSL shader**，用一组 uniform
 * （圆心 / 半径 / 圆角矩形 sd / 进度）在片元级把两种形状混起来，
 * 所以边缘在中间态会有一点点「橡皮筋」的弯曲，是矩形插值做不出来的。
 *
 * 这里没有写 shader，用的是**矩形 + 圆角**。观感差在中间那 30%：它是直边收缩，不会弯。
 * 但落点、时长、缓动都对齐了，在 260ms 的速度下，肉眼基本只感知到「从图标那里长出来」。
 * 以后要升级成真 shader，只要把绘制那一段换掉，调用点不用动。
 *
 * ## 玻璃
 * 面板走 [liquidGlass] 的**仿制**路径（页面内 `LocalGlassBackdrop` 恒为 null，
 * 真折射会让 RenderThread 崩）。所以近看是「半透明 + 上沿高光 + 底边反射」，
 * 背后的账单不会真的被吸进来 —— 但和顶栏那几颗玻璃钮是同一套材质，整体是一致的。
 *
 * ## 用法
 * 必须放在一个 `fillMaxSize()` 的 Box 里（一般就是页面根 Box），
 * [anchor] 是**相对这个 Box** 的图标矩形。
 */
@Composable
fun AnchorPanel(
    expanded: Boolean,
    anchor: Rect,
    targetWidth: Dp,
    targetHeight: Dp,
    onDismiss: () -> Unit,
    side: AnchorSide = AnchorSide.End,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val conf = LocalConfiguration.current
    val screenW = conf.screenWidthDp.dp
    val screenH = conf.screenHeightDp.dp

    // 两体：背板（p）与内容（cp）各跑一套弹簧，参数见 [MenuMotion]。
    // 两个 Animatable 在被取消时都会保留当前值 + 速度，所以连点开关是从半路继续，
    // 不会「先弹回原位再重新展开」。
    val motion = LocalAppMotion.current
    val animate = motion.enabled
    val p = remember { Animatable(0f) }
    val cp = remember { Animatable(0f) }
    LaunchedEffect(expanded) {
        if (!animate) p.snapTo(if (expanded) 1f else 0f)
        else if (expanded) p.animateTo(1f, MenuMotion.back())
        else p.animateTo(0f, MenuMotion.back())
    }
    LaunchedEffect(expanded) {
        if (!animate) cp.snapTo(if (expanded) 1f else 0f)
        else if (expanded) cp.animateTo(1f, MenuMotion.content())
        else cp.animateTo(0f, MenuMotion.content())
    }

    // 面板开着时，返回键应该是「收起面板」，不能落到首页那个「再按一次退出」
    // （页面在 NavHost 里组合，晚于 AppRoot 注册，所以先收到事件）
    BackHandler(enabled = expanded) { onDismiss() }

    if (p.value <= 0.002f) return

    val prog = p.value
    val marginPx = with(density) { 8.dp.toPx() }
    val screenWPx = with(density) { screenW.toPx() }
    val screenHPx = with(density) { screenH.toPx() }
    val tW = with(density) { targetWidth.toPx() }
    val tH = with(density) { targetHeight.toPx() }

    // 起点：图标矩形（窗口还没量出尺寸时退到屏幕角落，至少别从 (0,0) 长出来）
    val hasAnchor = anchor.width > 0f && anchor.height > 0f
    val startW = if (hasAnchor) anchor.width else with(density) { 40.dp.toPx() }
    val startH = if (hasAnchor) anchor.height else with(density) { 40.dp.toPx() }
    val startX = if (hasAnchor) anchor.left
    else if (side == AnchorSide.Start) marginPx else screenWPx - marginPx - startW
    val startY = if (hasAnchor) anchor.top else marginPx

    // 终点：水平贴着图标那一侧，竖直放图标下方；下方放不下就翻到上方
    val wantX = if (side == AnchorSide.Start) startX else startX + startW - tW
    val endX = wantX.coerceIn(marginPx, (screenWPx - tW - marginPx).coerceAtLeast(marginPx))
    val gapPx = with(density) { 6.dp.toPx() }
    val belowY = startY + startH + gapPx
    val aboveY = startY - gapPx - tH
    val endY = if (belowY + tH <= screenHPx - marginPx) belowY else aboveY.coerceAtLeast(marginPx)

    // 位移先走完（0~0.65），尺寸后跟上（0.15~1），
    // 否则面板会「一边变大一边跑」，看起来像被吹走
    val moveT = (prog / 0.65f).coerceIn(0f, 1f)
    val sizeT = ((prog - 0.15f) / 0.85f).coerceIn(0f, 1f)

    val x = lerpF(startX, endX, moveT)
    val y = lerpF(startY, endY, moveT)
    val w = lerpF(startW, tW, sizeT)
    // 高度用 smoothstep：横向先展开、纵向后落地，读起来像「面板从图标里抽出来」
    val h = lerpF(startH, tH, (sizeT * sizeT * (3f - 2f * sizeT)))
    val contentAlpha = cp.value.coerceIn(0f, 1f)
    // 圆角定死 20dp（起点 40dp 方块 → 正圆，见上方注释）
    val panelShape = RoundedCornerShape(20.dp)

    // 遮罩：点外面关掉。不拦截的话面板会一直挂着
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.14f * prog))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    )

    Box(
        Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(with(density) { w.toDp() }, with(density) { h.toDp() })
            .liquidGlass(
                level = GlassLevel.Regular,
                shape = panelShape,
                area = GlassArea.Card,
                // 不开 Modifier.shadow：面板尺寸是逐帧插值的，shadow 每帧都要重建
                // 一层 compositing layer（重新分配 GPU 缓冲），在低端机上是明显的掉帧源。
                // 面板的「浮起感」改由 0.14 的遮罩 + 玻璃自身的边光表达。
                showShadow = false
            )
            // 面板本身要吃掉点击，否则点面板等于点遮罩
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        if (contentAlpha > 0.01f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = contentAlpha }
            ) {
                content()
            }
        }
    }
}

/** 三项目录那样的短菜单：定宽、按行高自动出高 */
@Composable
fun AnchorMenu(
    expanded: Boolean,
    anchor: Rect,
    items: List<AnchorMenuItem>,
    onDismiss: () -> Unit,
    side: AnchorSide = AnchorSide.End,
    panelWidth: Dp = 200.dp
) {
    val itemH = 46.dp
    val padV = 8.dp
    AnchorPanel(
        expanded = expanded,
        anchor = anchor,
        targetWidth = panelWidth,
        targetHeight = itemH * items.size + padV * 2,
        onDismiss = onDismiss,
        side = side
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(vertical = padV),
            verticalArrangement = Arrangement.Center
        ) {
            items.forEach { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(itemH)
                        .clickable { item.onClick() }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(item.icon, null, tint = Sub2, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(11.dp))
                    Text(
                        item.label,
                        fontSize = TypeScale.body,
                        color = Ink,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t
