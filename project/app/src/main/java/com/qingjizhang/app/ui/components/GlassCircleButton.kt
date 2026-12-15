package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.GlassArea
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.OnPrimary
import com.qingjizhang.app.ui.theme.liquidGlass
import com.qingjizhang.app.ui.theme.rememberInteractiveGlass
import com.qingjizhang.app.ui.theme.TypeScale

/**
 * v2.45.0 · 顶栏玻璃圆钮。
 *
 * ## 为什么是圆的、为什么不做真折射
 * 厘米记账的顶栏按钮是一颗「玻璃珠」：半透明、上沿一道高光、按下去会亮一团跟手的光。
 * 形状好抄，**折射抄不了** —— 页面主体里 `LocalGlassBackdrop` 恒为 null
 * （v2.22.1 递归采样会在 RenderThread 里崩，Java 层抓不到堆栈），
 * 所以这里走 [liquidGlass] 的「仿制」路径：底色用极淡的白/黑 + 顶部高光渐变 +
 * 上沿亮边 + 底部反射，看起来有厚度，但没有把背后的内容吸进去。
 *
 * 想要真折射只有一条路：把按钮画到 `GlassOverlay` 浮层上（那是主 Window 的独立层，
 * 能采样到页面内容）。顶栏按钮常驻、每帧都要采样，代价太高，也不该为了几个图标
 * 一直挂着一层浮层 —— 所以这里接受「仿制」。
 *
 * ## 交互
 * - 按下缩到 0.94（松手回弹），同时由 [liquidGlass] 的 `pointer` 亮一团跟手的光；
 * - `pointerInput` **不消费事件**，点击仍交给 `clickable`（这两件事过去在底栏踩过坑：
 *   消费掉事件后，外层拖动就收不到了）；
 * - `LocalGlassEnabled` 关掉时，[liquidGlass] 自己退成实心卡片圆，行为不变。
 */
@Composable
fun GlassCircleButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = iconLabelOf(icon),
    tint: Color = Ink,
    diameter: Dp = 40.dp,
    iconSize: Dp = 19.dp,
    /** 右上角角标（未读数之类）。传了才画，位置与 [IconAction] 一致 */
    badge: (@Composable BoxScope.() -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motion = LocalAppMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) motion.pressScaleFor(0.94f) else 1f,
        // v2.56.0：统一按压曲线（见 GlassButton 同处说明）
        animationSpec = motion.press(),
        label = "glassCircleScale"
    )
    val touch = rememberInteractiveGlass()

    Box(
        modifier
            .size(diameter)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .matchParentSize()
                // 跟手高光：只观察位置、不消费事件
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        touch.down(down.position)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            touch.move(ch.position)
                        }
                        touch.release()
                    }
                }
                .liquidGlass(
                    level = GlassLevel.Regular,
                    shape = CircleShape,
                    // round = true：圆形只用「底色 + 顶部渐变」表达，不叠矩形高光条
                    // （矩形高光在圆上会露出四个直角，看着像贴了张方纸）
                    round = true,
                    pointer = touch,
                    pointerLight = 0.30f,
                    // 圆形不做 Modifier.shadow：部分机型把圆形 outline 离散成多边形，
                    // 会在按钮外面砸出一圈灰黑投影（v2.11.3 的教训）
                    showShadow = false,
                    area = GlassArea.Card
                )
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClickLabel = contentDescription,
                    onClick = onClick
                )
        )
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
        badge?.invoke(this)
    }
}

/**
 * v2.46.0 · 顶栏玻璃胶囊：**一个椭圆里并排几颗图标**。
 *
 * 对齐厘米记账右上角的做法 —— 它把「搜索」和「更多」装进同一颗胶囊，而不是两颗独立的圆钮。
 * 一颗胶囊比两颗圆钮更稳：顶部只有一块浮起来的材料，视线不会被切碎；
 * 两颗圆钮并排时中间那道缝在浅色页面上会显得脏。
 *
 * 尺寸：高 40dp，每颗图标占 42dp 宽 —— 两颗粒子就是 84×40 的椭圆，
 * 圆角用 `CircleShape`（按短边算半径 = stadium 胶囊）。
 *
 * 交互：按下时**只有被按的那颗图标**缩一下（胶囊本身不动），
 * 跟手高光落在胶囊上（同一块玻璃，光该是连续的）。`pointerInput` 不消费事件，
 * 点击仍归每颗图标自己的 `clickable`。
 */
@Composable
fun GlassPillGroup(
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    content: @Composable RowScope.() -> Unit
) {
    val touch = rememberInteractiveGlass()
    Row(
        modifier
            .height(height)
            // 跟手高光：只观察位置、不消费事件
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touch.down(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        touch.move(ch.position)
                    }
                    touch.release()
                }
            }
            // v2.54.0：改走「顶栏玻璃」——和底栏同一族材质（Regular + Bar 面），
            // 只是把仿制路径的 90% 白压到 55%，否则读起来是一块实心白片，
            // 跟页面底下那颗玻璃胶囊像两种东西。
            // v2.60.0：膜浓度与折射带都由 height 算（[barGlassToken]），
            // 40dp → 0.55 白 / 12dp 折射带，和原来手调的值一样。
            // ⚠️ round 必须留 false：round = true 是给**正圆**用的径向高光，
            // 套到长胶囊上会变成中间一坨亮斑；胶囊要的是上沿高光 + 底边反射。
            .barGlass(height = height, shape = CircleShape, pointer = touch),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * 胶囊里的一颗图标（[GlassPillGroup] 的子项）。
 *
 * 占满胶囊高度，宽度默认 42dp（手指够得到的下限，也和厘米的比例接近）。
 * [badge] 相对**图标那个 30dp 的小盒**定位，角标因此贴着图标右上角，
 * 不会跑到整颗胶囊的角上。
 */
@Composable
fun RowScope.GlassPillItem(
    icon: ImageVector,
    onClick: () -> Unit,
    contentDescription: String? = iconLabelOf(icon),
    modifier: Modifier = Modifier,
    tint: Color = Ink,
    width: Dp = 42.dp,
    iconSize: Dp = 19.dp,
    badge: (@Composable BoxScope.() -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motion = LocalAppMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) motion.pressScaleFor(0.88f) else 1f,
        // v2.56.0：统一按压曲线（见 GlassButton 同处说明）
        animationSpec = motion.press(),
        label = "glassPillItemScale"
    )
    Box(
        modifier
            .width(width)
            .fillMaxHeight()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(30.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
            badge?.invoke(this)
        }
    }
}

/**
 * 角标（红底白字）。抽出来是为了顶栏几处用法一致：
 * 位置固定右上、最小 15dp、超过 9 显示 9+。
 */@Composable
fun BoxScope.CountBadge(count: Int) {
    if (count <= 0) return
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .offset(x = (-1).dp, y = 1.dp)
            .defaultMinSize(minWidth = 15.dp, minHeight = 15.dp)
            .clip(CircleShape)
            .background(Expense),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (count > 9) "9+" else "$count",
            fontSize = TypeScale.caption,
            fontWeight = FontWeight.Bold,
            color = OnPrimary,
            modifier = Modifier.padding(horizontal = 3.dp)
        )
    }
}
