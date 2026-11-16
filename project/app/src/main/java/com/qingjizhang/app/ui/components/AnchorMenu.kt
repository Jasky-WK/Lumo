package com.qingjizhang.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.kyant.backdrop.Backdrop
import com.qingjizhang.app.ui.theme.GlassArea
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.liquidGlass
import kotlinx.coroutines.launch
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
 * v2.44.0 · 锚点面板（morph）。v2.46.0 起改为**浮层渲染**。
 *
 * ## 它做的事
 * 点顶栏某个图标，**图标本身**长大成一张面板：起点的矩形就是图标的位置和尺寸，
 * 终点是 [targetWidth] × [targetHeight] 的玻璃面板；这一路上位置、尺寸连续插值，
 * 所以看到的不是一个新东西盖上来，而是「同一块材料被拉成了面板」。
 *
 * ## 为什么必须画在浮层上（v2.46.0 的关键改动）
 * 之前这个面板画在页面根 Box 里，于是 `LocalGlassBackdrop` 恒为 null（v2.22.1 的教训：
 * 页面内的控件采样包含自己的图层 → 采样递归 → RenderThread native 崩），
 * 只能走 [liquidGlass] 的**仿制**路径。仿制出来是一层「白膜 + 边光」，
 * 和「删除账单」那种弹窗玻璃放在一起对比，明显偏薄、偏透明 —— 用户一眼就看出来了。
 *
 * 现在面板由 [GlassOverlayController.showPanel] 画在 `GlassOverlayHost` 上
 * （主 Window 内、NavHost 那块 layer **外面**），拿得到 [backdrop]，
 * 于是可以用和 `GlassOverlay` **完全同一组参数**：`Thin` 档 + 真折射 + 遮罩。
 * 删除账单那个弹窗长什么样，这个面板就长什么样。
 *
 * ## 圆角为什么定死 20dp
 * 起点是 40dp 的圆钮 —— 40dp 方块 + 20dp 圆角就是正圆，所以**不需要**插值圆角：
 * 动画第一帧它天然是圆的，到最后是 20dp 圆角的卡片，中间每一帧都是合理形状。
 * 反过来给圆角做插值会让 [liquidGlass] 的 shape 每帧变一次，等于每帧重建裁剪层。
 *
 * ## 和厘米记账的差别（诚实说明）
 * 厘米是真·morph：它把面板和按钮写进**同一个 AGSL shader**，用一组 uniform
 * （圆心 / 半径 / 圆角矩形 sd / 进度）在片元级把两种形状混起来，
 * 所以边缘在中间态会有一点点「橡皮筋」的弯曲，是矩形插值做不出来的。
 *
 * 这里没有写 shader，用的是**矩形 + 圆角**。观感差在中间那 30%：它是直边收缩，不会弯。
 * 但落点、时长、缓动都对齐了，在 260ms 的速度下，肉眼基本只感知到「从图标那里长出来」。
 *
 * ## 进出场
 * 进场时自己把进度 0 → 1；**收起也自己跑**（先动画回到图标大小，再回调 [onDismiss]），
 * 所以点遮罩不是「啪一下消失」，而是缩回那颗按钮里。
 *
 * ## 坐标
 * [anchor] 是**浮层根坐标系**（= 主 Window 坐标 = `boundsInRoot`）里的矩形。
 */
@Composable
fun AnchorPanel(
    anchor: Rect,
    targetWidth: Dp,
    targetHeight: Dp,
    onDismiss: () -> Unit,
    backdrop: Backdrop? = null,
    side: AnchorSide = AnchorSide.End,
    content: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val conf = LocalConfiguration.current
    val screenW = conf.screenWidthDp.dp
    val screenH = conf.screenHeightDp.dp

    // 两体：背板（p）与内容（cp）各跑一套弹簧，参数见 [MenuMotion]。
    // 两个 Animatable 在被取消时都会保留当前值 + 速度，所以连点开关是从半路继续。
    val motion = LocalAppMotion.current
    val animate = motion.enabled
    val p = remember { Animatable(if (animate) 0f else 1f) }
    val cp = remember { Animatable(if (animate) 0f else 1f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        launch { p.animateTo(1f, MenuMotion.back()) }
        launch { cp.animateTo(1f, MenuMotion.content()) }
    }

    // 收起：先把面板缩回图标，再让宿主把它从浮层上摘掉。
    // 直接在 onDismiss 里摘会让「缩回去」这一半完全没有 —— 看起来就是闪一下消失。
    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            if (animate) {
                launch { cp.animateTo(0f, MenuMotion.content()) }
                p.animateTo(0f, MenuMotion.back())
            } else {
                cp.snapTo(0f)
                p.snapTo(0f)
            }
            onDismiss()
        }
    }

    // 面板开着时，返回键是「收起面板」，不能落到首页那个「再按一次退出」。
    // ⚠️ 必须写在下面那个早退**之前**，否则第一帧（p=0）返回键会漏出去。
    BackHandler(enabled = true) { close() }

    if (p.value <= 0.002f) return

    val prog = p.value
    val marginPx = with(density) { 8.dp.toPx() }
    val screenWPx = with(density) { screenW.toPx() }
    val screenHPx = with(density) { screenH.toPx() }
    val tW = with(density) { targetWidth.toPx() }
    val tH = with(density) { targetHeight.toPx() }

    // 起点：图标矩形（还没量出尺寸时退到屏幕角落，至少别从 (0,0) 长出来）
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

    // 遮罩：和 GlassOverlay 同浓度（0.22 深墨）。太黑会把背后被折射的东西吃掉，
    // 玻璃感就没了；点外面关掉。
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.22f * prog))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { close() }
            )
    )

    Box(
        Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(with(density) { w.toDp() }, with(density) { h.toDp() })
            .liquidGlass(
                // 与「删除账单」那个 GlassOverlay 完全同一组参数：Thin + 真折射。
                // 之前走仿制路径时这里给的是 Regular + 无 backdrop，看着就是一层白膜。
                level = GlassLevel.Thin,
                shape = panelShape,
                backdrop = backdrop,
                // 不开 Modifier.shadow：面板尺寸是逐帧插值的，shadow 每帧都要重建
                // 一层 compositing layer（重新分配 GPU 缓冲），在低端机上是明显的掉帧源。
                // 浮起感由遮罩 + 玻璃自身的边光与折射带表达。
                showShadow = false,
                area = GlassArea.Card
            )
            // 面板本身要吃掉点击，否则点面板等于点遮罩
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        if (contentAlpha > 0.01f) {
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = contentAlpha }
            ) {
                content()
            }
        }
    }
}

/**
 * 三项目录那样的短菜单内容（v2.46.0）。
 *
 * 面板的「壳」（尺寸、morph、玻璃）已经搬到浮层里了，这里只剩列表本身，
 * 调用方把它当 [AnchorPanel] 的 content 传进去即可。
 */
@Composable
fun AnchorMenuItems(
    items: List<AnchorMenuItem>,
    itemHeight: Dp = 46.dp,
    padVertical: Dp = 8.dp
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(vertical = padVertical),
        verticalArrangement = Arrangement.Center
    ) {
        items.forEach { item ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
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

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t
