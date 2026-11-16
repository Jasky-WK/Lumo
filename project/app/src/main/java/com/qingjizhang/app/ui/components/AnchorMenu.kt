package com.qingjizhang.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.TypeScale
import kotlin.math.roundToInt

/** 锚点菜单的一项 */
data class AnchorMenuItem(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit
)

private val MenuEase = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val MenuCloseEase = CubicBezierEasing(0.4f, 0f, 1f, 1f)

/**
 * v2.44.0 · 锚点菜单（morph）。
 *
 * ## 它做的事
 * 点顶栏那个图标，**图标本身**长大成一张菜单面板：起点的矩形就是图标的位置和尺寸
 * （约 40dp 的圆），终点是右对齐的面板；这一路上宽度、高度、圆角都是连续插值，
 * 所以看到的不是一个新东西盖上来，而是「同一块材料被拉成了面板」。
 *
 * ## 和厘米记账的差别（诚实说明）
 * 厘米是真·morph：它把菜单和按钮写进**同一个 AGSL shader**，用一组 uniform
 * （圆心 / 半径 / 圆角矩形 sd / 进度）在片元级把两种形状混起来，
 * 所以边缘在中间态会有一点点「橡皮筋」的弯曲，是任何矩形插值做不出来的。
 *
 * 这里没有写 shader，用的是**矩形 + 圆角插值**。观感差在中间那 30%：
 * 它是直边收缩，不会弯。但落点、时长、缓动都对齐了，
 * 在 260ms 的速度下,肉眼基本只感知到「从图标那里长出来」这一件事。
 * 以后要升级成真 shader，只要把 draw 那一段换掉，调用点不用动。
 *
 * ## 用法
 * 必须放在一个 `fillMaxSize()` 的 Box 里（一般就是页面根 Box），
 * [anchor] 是**相对这个 Box** 的图标矩形。
 *
 * ```
 * var anchor by remember { mutableStateOf(Rect.Zero) }
 * Box(Modifier.fillMaxSize()) {
 *     IconAction(icon, { open = true }, modifier = Modifier.onGloballyPositioned {
 *         anchor = it.boundsInRoot()  // 根 Box 与窗口同位时可直用
 *     })
 *     AnchorMenu(open, anchor, items, onDismiss = { open = false })
 * }
 * ```
 */
@Composable
fun AnchorMenu(
    expanded: Boolean,
    anchor: Rect,
    items: List<AnchorMenuItem>,
    onDismiss: () -> Unit,
    panelWidthDp: Int = 200
) {
    val density = LocalDensity.current
    val screenW = LocalConfiguration.current.screenWidthDp.dp

    // v2.44.0 · 两体：背板（p）与内容（cp）各跑一套弹簧，参数见 [MenuMotion]。
    // 两个 Animatable 在被取消时都会保留当前值 + 速度，所以连点开关是从半路继续，
    // 不会「先弹回原位再重新展开」。
    //
    // 动效档位「关闭」时直接 snap：否则用户特意关掉动画，菜单却还在弹，是打自己的脸。
    val motion = LocalAppMotion.current
    val animate = motion.enabled
    val p = remember { Animatable(0f) }
    val cp = remember { Animatable(0f) }
    LaunchedEffect(expanded) {
        if (!animate) {
            p.snapTo(if (expanded) 1f else 0f)
        } else if (expanded) {
            p.animateTo(1f, MenuMotion.back())
        } else {
            p.animateTo(0f, MenuMotion.back())
        }
    }
    LaunchedEffect(expanded) {
        if (!animate) {
            cp.snapTo(if (expanded) 1f else 0f)
        } else if (expanded) {
            cp.animateTo(1f, MenuMotion.content())
        } else {
            cp.animateTo(0f, MenuMotion.content())
        }
    }

    // 菜单开着时，返回键应该是「收起菜单」，不能落到首页那个「再按一次退出」
    // （HomeScreen 在 NavHost 里组合，晚于 AppRoot 注册，所以先收到事件）
    BackHandler(enabled = expanded) { onDismiss() }

    if (p.value <= 0.002f) return

    val prog = p.value
    val itemH = 46.dp
    val padV = 8.dp
    val targetW = panelWidthDp.dp
    val targetH = itemH * items.size + padV * 2

    // 起止矩形（px）
    val startX = anchor.left
    val startY = anchor.top
    val startW = anchor.width.coerceAtLeast(1f)
    val startH = anchor.height.coerceAtLeast(1f)

    // 面板右对齐屏幕右侧，竖直落在图标下方。用 px 算，避免 dp/density 混算
    val marginPx = with(density) { 8.dp.toPx() }
    val screenWPx = with(density) { screenW.toPx() }
    val tW = with(density) { targetW.toPx() }
    val tH = with(density) { targetH.toPx() }
    val endX = (anchor.right - tW).coerceIn(marginPx, screenWPx - tW - marginPx)
    val endY = anchor.bottom + with(density) { 6.dp.toPx() }

    // 缓动前后段：位移先走完（0~0.65），尺寸后跟上（0.15~1），
    // 否则面板会「一边变大一边跑」，看起来像被吹走
    val moveT = (prog / 0.65f).coerceIn(0f, 1f)
    val sizeT = ((prog - 0.15f) / 0.85f).coerceIn(0f, 1f)

    val x = lerpF(startX, endX, moveT)
    val y = lerpF(startY, endY, moveT)
    // 宽度用 easeOut 型的 sizeT，高度用更慢的曲线 —— 横向先展开，
    // 纵向后落地，读起来像「菜单从图标里抽出来」
    val w = lerpF(startW, tW, sizeT)
    val h = lerpF(startH, tH, (sizeT * sizeT * (3f - 2f * sizeT)))
    // 圆角：起点是圆形（图标半径），终点是面板圆角
    val corner = lerpF(startW / 2f, with(density) { 18.dp.toPx() }, sizeT)
    // 内容出现进度：走内容体的弹簧，天然比背板慢半拍 → 观感是「被背板带进来」
    val contentAlpha = cp.value.coerceIn(0f, 1f)

    // 遮罩：点外面关掉。不拦截的话面板会一直挂着
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.10f * prog))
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
            .shadow(
                elevation = 14.dp * prog,
                shape = RoundedCornerShape(with(density) { corner.toDp() }),
                clip = false
            )
            .clip(RoundedCornerShape(with(density) { corner.toDp() }))
            .background(CardWhite)
            // 面板本身要吃掉点击，否则点菜单等于点遮罩
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        if (contentAlpha > 0.01f) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(vertical = padV)
                    .graphicsLayer { alpha = contentAlpha },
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
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t
