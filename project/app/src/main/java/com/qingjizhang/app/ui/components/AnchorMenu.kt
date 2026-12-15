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
import androidx.compose.runtime.snapshotFlow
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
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
 * 点顶栏胶囊，**胶囊本身**长大成一张面板：起点的矩形就是胶囊的位置和尺寸，
 * 终点是 [targetWidth] × [targetHeight] 的玻璃面板；这一路上位置、尺寸连续插值，
 * 所以看到的不是一个新东西盖上来，而是「同一块材料被拉成了面板」。
 *
 * v2.51.0：锚点从「单颗图标」改成「整颗胶囊」。之前 q=0 只与某一颗图标重合，
 * 胶囊本体还得自己缩下去淡掉 —— 两套动作各走各的，读起来就是
 * 「胶囊消失 + 面板出现」两件事。现在 q=0 与胶囊完全重合（位置、尺寸、
 * 20dp stadium 圆角都对得上），面板是从胶囊里长出来的，胶囊只在底下 90ms 快淡让位。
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
 * ## 展开曲线：照反编译的厘米记账做的
 * 厘米不是「一条进度同时缩放宽高」，而是三条相位错开的曲线
 * （`TwoBodyGlassMenuKt.menuSizeAxes` + `br0.java` 的 SDF）：
 * - 宽 `2x² − x³`：前段慢、中后段快 → 先把「脖子」横向拉出来；
 * - 高 `x²`：比宽更晚起来 → 再「鼓肚子」；
 * - 圆角：终态 20dp + 中段 `bulge · sin(πx)`（两端自动归零）→ 中途真的鼓成一个圆/椭圆，
 *   收尾迅速定形。
 * 外加**锚边钉死**：右对齐就钉右边缘、左对齐就钉左边缘，宽度只朝另一侧长。
 * 早先的实现连 x/y 一起插值，结果面板「一边变大一边漂走」，像另开一张卡片滑进来 ——
 * 那才是之前和厘米观感差最多的地方。
 *
 * ## 还差什么（诚实说明）
 * 厘米的边缘是真 SDF：`mix(rounded, ellipse, belly·0.72)` 之外还有 `waist`（腰部横向收窄 19%，
 * 高斯分布）和 `shoulder`（贴源边抬升），所以中间态边缘会有一点「橡皮筋」的弯曲与收腰。
 * 这里受限于玻璃库只吃 `CornerBasedShape`（换自定义 Path 会丢掉 lens 折射），
 * 只能做到「圆角鼓包 + 三条曲线」，做不出那条腰。细看中间态是「鼓起来的胶囊」而非
 * 「有腰的液滴」。要补这一段得自写 AGSL，届时只换绘制那一层，调用点与几何参数都不用动。
 *
 * ## 进出场
 * 进场时自己把进度 0 → 1；**收起也自己跑**（先动画回到锚点大小，再回调 [onDismiss]），
 * 所以点遮罩不是「啪一下消失」，而是缩回那颗胶囊里。
 * 收起**尾段**（背板贴回锚点前）会先回调 [onClosing] —— 宿主借它把胶囊提前亮回来，
 * 让「面板缩回胶囊」的最后一程是两者叠着交接的，而不是面板摘掉之后胶囊才从 0 淡进来
 * （那正是「收回去卡一帧」的来源，v2.51.1 修）。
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
    onClosing: () -> Unit = {},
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
    val backSpec = motion.menuBody(MenuMotion.back(), liteMillis = 160)
    val contentSpec = motion.menuBody(MenuMotion.content(), liteMillis = 120)
    val p = remember { Animatable(if (animate) 0f else 1f) }
    val cp = remember { Animatable(if (animate) 0f else 1f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        launch { p.animateTo(1f, backSpec) }
        launch { cp.animateTo(1f, contentSpec) }
    }

    // 收起：先把面板缩回锚点矩形，再让宿主把它从浮层上摘掉。
    // 直接在 onDismiss 里摘会让「缩回去」这一半完全没有 —— 看起来就是闪一下消失。
    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            if (animate) {
                var returned = false
                launch { cp.animateTo(0f, contentSpec) }
                // v2.51.1 · 收起尾段就通知宿主把胶囊亮回来（90ms 淡入压在最后这段收缩上）：
                // 胶囊在玻璃底下渐渐显形，面板摘掉的那一刻它已经是亮的 ——
                // 交接是「面板缩回胶囊」，不是「面板没了、胶囊再从 0 淡进来」（卡一帧）。
                launch {
                    // v2.51.2：阈值从 0.3 提到 0.32，和下面玻璃壳淡出区（0.30）对齐 ——
                    // 胶囊先开始淡入，玻璃壳随后淡出，两者交叉过渡。
                    snapshotFlow { p.value }.first { it < 0.32f }
                    returned = true
                    onClosing()
                }
                p.animateTo(0f, backSpec)
                // 兜底：弹簧跑得太快、尾段还没来得及通知时，让胶囊在面板底下
                // 把 90ms 淡入走完再摘 —— 任何情况下交接都不空帧。
                if (!returned) {
                    onClosing()
                    delay(90)
                }
            } else {
                cp.snapTo(0f)
                p.snapTo(0f)
            }
            onDismiss()
        }
    }

    // 面板开着时，返回键是「收起面板」，不能落到首页那个「再按一次退出」。
    BackHandler(enabled = true) { close() }

    // v2.51.0：这里**不能**按 p≈0 早退。
    // 早退会让进场的第一帧（p=0）什么都不画 —— 胶囊已经淡出了、面板还没出来，
    // 中间空一帧，「变形」就断成了「消失 → 出现」。p=0 时面板正好画在胶囊矩形上
    // （q=0 与胶囊完全重合），第一帧就是「材料换了一层」，看不见接缝。
    // 收起同理：面板一路缩回 p=0（胶囊矩形）才被摘掉，宿主随即把胶囊放回来，
    // 两者在同一个矩形上交接，中间没有空窗。

    val prog = p.value
    val marginPx = with(density) { 8.dp.toPx() }
    val screenWPx = with(density) { screenW.toPx() }
    val screenHPx = with(density) { screenH.toPx() }
    val tW = with(density) { targetWidth.toPx() }
    val tH = with(density) { targetHeight.toPx() }

    // 起点：锚点矩形（还没量出尺寸时退到屏幕角落，至少别从 (0,0) 长出来）
    val hasAnchor = anchor.width > 0f && anchor.height > 0f
    val startW = if (hasAnchor) anchor.width else with(density) { 40.dp.toPx() }
    val startH = if (hasAnchor) anchor.height else with(density) { 40.dp.toPx() }
    val startX = if (hasAnchor) anchor.left
    else if (side == AnchorSide.Start) marginPx else screenWPx - marginPx - startW
    val startY = if (hasAnchor) anchor.top else marginPx

    // ---------------- 尺寸 / 形状：照厘米记账的 morph 拆成三条曲线 ----------------
    //
    // 反编译（`com/Mashiro/c1/br0.java` + `TwoBodyGlassMenuKt.menuSizeAxes`）里，
    // 它**不是**一条进度同时缩放宽高，而是：
    //   · 宽走 `2x² − x³`（前段慢、中后段快）—— 先把「脖子」横向拉出来；
    //   · 高走另一条更晚起来的曲线 —— 再「鼓肚子」；
    //   · 圆角在中段额外加一个 `bulge`（自带 sin 钟形），定型时收回到 `radius`。
    // 三条曲线相位错开，才有「液体被抽出来」的错觉。同一条曲线缩放宽高永远是硬卡片。
    val q = prog.coerceIn(0f, 1f)
    val wq = 2f * q * q - q * q * q
    val hq = q * q

    val w = lerpF(startW, tW, wq)
    val h = lerpF(startH, tH, hq)

    val gapPx = with(density) { 6.dp.toPx() }
    val belowY = startY + startH + gapPx
    val openDown = belowY + tH <= screenHPx - marginPx

    // ---------------- 位置：从**锚点材料本身**长出来 ----------------
    //
    // v2.48.0 修的就是这里。之前面板的顶端一开始就钉在 `belowY`（锚点下沿 + 6dp），
    // 而尺寸很小 —— 于是前几帧是「一个按钮大小的小方块，浮在按钮下面 6dp 处」，
    // 再慢慢长成面板。用户看到的是「从下面很奇怪的位置开始展开」，
    // 而不是「按钮自己变成了面板」。
    //
    // 现在起点是锚点矩形本身：q=0 时面板与锚点**完全重合**，所以第一帧看不出有东西出现，
    // 接着它一边长大一边滑到锚点下方 6dp 的最终位置（总共只走 `锚点高 + 6dp`）。
    // 位移曲线取 `q²`，把这段下滑压到后半程 —— 前段只有「长大」，后段才「让开」，
    // 这正是厘米记账那种「材料被从按钮里抽出去」的错觉。
    //
    // 横向仍然是**锚边钉死**：右对齐钉右边缘、左对齐钉左边缘，宽度只朝另一侧长。
    val yq = q * q
    val rawX = if (side == AnchorSide.Start) startX else startX + startW - w
    val x = rawX.coerceIn(marginPx, (screenWPx - w - marginPx).coerceAtLeast(marginPx))
    val y = if (openDown) {
        // 向下展开：顶边从锚点顶滑到锚点下沿 + 6dp
        startY + (startH + gapPx) * yq
    } else {
        // 向上展开：底边从锚点底滑到锚点上沿 − 6dp
        (startY + startH - (startH + gapPx) * yq) - h
    }

    // 圆角：终态 20dp + 中段鼓包（钟形，两端自动归零）。
    // 峰值按当前短边取 42%，再夹到短边一半 —— 中途会真的变成一个圆/椭圆，
    // 这就是厘米那个 `belly = sin(π·rounding)`（最多 72% 混入椭圆）在我们这里的等价物。
    //
    // ⚠️ 圆角逐帧变会让 `shape` 每帧是新实例，但尺寸本来也每帧在变、outline 本来就要重建，
    // 所以**没有额外开销**（v2.44 的注释写「圆角插值会掉帧」，那个判断是错的）。
    val rPx = (with(density) { 20.dp.toPx() } + minOf(w, h) * 0.42f * sin(PI.toFloat() * q))
        .coerceAtMost(minOf(w, h) * 0.5f)
    val panelShape = RoundedCornerShape(with(density) { rPx.toDp() })
    val contentAlpha = cp.value.coerceIn(0f, 1f)

    // v2.51.2 · 收起尾段把玻璃壳也淡掉（用户反馈：「收回去的路上还是会顿一下」）。
    //
    // v2.51.1 只解决了「面板摘掉后胶囊才从 0 淡入」的空帧，但尾段还有第二个接缝：
    // 面板缩回胶囊矩形后，玻璃壳仍是满格的 —— 提前亮回来的胶囊隔着这层**真折射**
    // 玻璃，看到的是被位移过的「重影」；面板一摘，重影 snap 成锐利的胶囊，
    // 就是那「顿一下」。
    //
    // 现在尾段（prog < 0.30）让玻璃壳透明度跟着 prog 走，和胶囊的 90ms 淡入
    // 交叉过渡：面板摘掉那一刻它已经淡到看不见，视觉上无变化。
    // ⚠️ 只作用于收起（closing）：进场第一帧面板必须是满格的，才能盖住淡出让位的
    // 胶囊（v2.51.0 的接缝逻辑）。prog 取原始值（弹簧末段会过冲到 0 以下），
    // coerceIn 一并处理好。
    val shellAlpha = if (closing) (prog / 0.30f).coerceIn(0f, 1f) else 1f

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
            // 尾段淡出玻璃壳（见上）：alpha 层套在玻璃外面，淡的是整块材料
            .graphicsLayer { alpha = shellAlpha }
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
