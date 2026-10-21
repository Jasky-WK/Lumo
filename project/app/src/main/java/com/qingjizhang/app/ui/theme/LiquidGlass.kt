package com.qingjizhang.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * 液态玻璃的**三档材质**（v2.11.0）。
 *
 * 为什么分三档：原来只有一组参数打天下，底栏、对话框、FAB 用的是同一套「白底 + 一条描边」，
 * 于是小控件显得太薄、大浮层又不够实。按 iOS 26 的分层思路拆开后：
 *
 * - [GlassLevel.Thin]：大浮层（面板、对话框、全屏预览）——透一点、阴影大而软；
 * - [GlassLevel.Regular]：导航层（底栏、顶栏、搜索框）——最标准的玻璃，可接真模糊；
 * - [GlassLevel.Thick]：小控件（FAB、一句话小圆、胶囊按钮）——几乎实心，靠强边缘光表达「厚」。
 *
 * 每种材质都由五层合成，缺一层就会「像色块不像玻璃」：
 * 1. 阴影（远 + 近两层，柔和落影）
 * 2. 底色 tint（可带主题色相）
 * 3. 顶部高光（模拟光从上方来）
 * 4. 底部反射（光在玻璃底边聚集）
 * 5. 边缘：外圈亮描边 + 上下薄边（上沿亮、下沿暗 = 厚度）
 *
 * Android 做不了真正的折射（需要 GPU shader），这里用「边缘光 + 内明暗」近似厚度；
 * 背景模糊交给 haze（API 31+ 真模糊，以下自动 fallback 半透明实色）。
 *
 * 「减弱视觉效果」开关打开时，所有玻璃退化成实心卡片，且不画任何高光/阴影。
 */
enum class GlassLevel { Thin, Regular, Thick }

private data class GlassSpec(
    /** 浅色模式底色（半透明白） */
    val tintLight: Color,
    /** 深色模式底色（半透明深灰） */
    val tintDark: Color,
    val borderLight: Color,
    val borderDark: Color,
    val innerLight: Color,
    val innerDark: Color,
    /** 顶部高光强度 */
    val highlight: Float,
    /** 近处阴影（贴地的接触感） */
    val shadowNear: Dp,
    /** 远处阴影（悬浮感） */
    val shadowFar: Dp,
    /** haze 模糊半径；0 表示这一档不采样背景 */
    val blur: Dp,
    val noise: Float
)

private val ThinSpec = GlassSpec(
    tintLight = Color.White.copy(alpha = 0.62f),
    tintDark = Color(0xFF161C24).copy(alpha = 0.66f),
    borderLight = Color.White.copy(alpha = 0.85f),
    borderDark = Color.White.copy(alpha = 0.16f),
    innerLight = Color.White.copy(alpha = 0.30f),
    innerDark = Color.White.copy(alpha = 0.10f),
    highlight = 0.12f,
    shadowNear = 8.dp,
    shadowFar = 32.dp,
    blur = 24.dp,
    noise = 0.05f
)

private val RegularSpec = GlassSpec(
    // v2.11.4：0.68 → 0.90。底栏不再做背景模糊，靠高不透明度保证任何页面下都干净
    tintLight = Color.White.copy(alpha = 0.90f),
    tintDark = Color(0xFF161C24).copy(alpha = 0.92f),
    // 浅色：底色已经 0.90 白，再用白边等于没边；改成极淡灰边，边界清晰但不显"阴影"
    borderLight = Color.Black.copy(alpha = 0.06f),
    borderDark = Color.White.copy(alpha = 0.14f),
    innerLight = Color.White.copy(alpha = 0.22f),
    innerDark = Color.White.copy(alpha = 0.08f),
    highlight = 0.16f,
    shadowNear = 10.dp,
    shadowFar = 28.dp,
    blur = 18.dp,
    noise = 0.04f
)

private val ThickSpec = GlassSpec(
    // Thick 一般由调用方传品牌色（accent），这里的白底是「白色控件」兜底
    tintLight = Color.White.copy(alpha = 0.88f),
    tintDark = Color.White.copy(alpha = 0.10f),
    // 圆形控件上一圈 95% 白会变成「若有若无的小白圈」（v2.11.1 修复），压到 0.42
    borderLight = Color.White.copy(alpha = 0.42f),
    borderDark = Color.White.copy(alpha = 0.18f),
    innerLight = Color.White.copy(alpha = 0.45f),
    innerDark = Color.White.copy(alpha = 0.12f),
    highlight = 0.28f,
    // v2.11.2：落影减半——原来 12/24dp 在加号下方看得见一片暗影
    shadowNear = 6.dp,
    shadowFar = 14.dp,
    blur = 0.dp,
    noise = 0f
)

private fun specOf(level: GlassLevel): GlassSpec = when (level) {
    GlassLevel.Thin -> ThinSpec
    GlassLevel.Regular -> RegularSpec
    GlassLevel.Thick -> ThickSpec
}

/**
 * 统一的液态玻璃修饰符。
 *
 * @param level 材质档位（见 [GlassLevel]）
 * @param shape 形状（胶囊 / 圆角矩形 / 圆形）
 * @param hazeState 传了才做真实背景模糊；**每屏最多一个**，列表项里不要用
 * @param accent 小控件（Thick）的品牌色着色
 * @param showShadow 是否落影（贴着别的玻璃时可关掉，避免阴影叠阴影）
 */
@Composable
fun Modifier.liquidGlass(
    level: GlassLevel = GlassLevel.Regular,
    shape: Shape = GlassShapes.Dialog,
    hazeState: HazeState? = null,
    accent: Color? = null,
    showShadow: Boolean = true,
    /** 圆形控件（FAB / 小圆）：改用径向高光 + 边缘环，不画直线厚度边与底部反射 */
    round: Boolean = false,
    /**
     * 镜面高光跟随手指（只有圆形小控件开）。
     * 只旁听指针事件（PointerEventPass.Initial、不消费），不会影响点击。
     */
    interactive: Boolean = false
): Modifier {
    val c = LocalAppColors.current
    val dark = c.isDark
    val spec = specOf(level)

    // 「减弱视觉效果」= 降低透明度：实心回退，不留任何高光与阴影
    if (LocalReduceEffects.current) {
        return this
            .clip(shape)
            .background(accent ?: c.card)
            .border(1.dp, c.line, shape)
    }

    var touch by remember { mutableStateOf<Offset?>(null) }
    val tint = accent ?: if (dark) spec.tintDark else spec.tintLight
    val borderColor = if (dark) spec.borderDark else spec.borderLight
    val innerColor = if (dark) spec.innerDark else spec.innerLight
    // 颜色在组合期算好，别放进每帧执行的 draw lambda
    val highTop = Color.White.copy(alpha = spec.highlight)
    val sheenBottom = Color.White.copy(alpha = if (dark) 0.03f else 0.05f)
    val edgeTop = Color.White.copy(alpha = if (dark) 0.10f else 0.35f)
    // v2.11.2：去掉下沿暗线（浅色玻璃上会形成一道灰边，看着像阴影残留）
    val edgeBottom = Color.Transparent
    val innerEdge = innerColor

    var m: Modifier = this
    // v2.11.3：圆形**不做** Modifier.shadow。它的圆形 outline 在部分机型上会被离散成
    // 多边形：既把加号裁成「八边形」，又在底栏右上角砸出一团灰黑投影（用户截图两处都是它）。
    if (showShadow && !round) {
        m = m
            .shadow(spec.shadowFar, shape, clip = false)
            .shadow(spec.shadowNear, shape, clip = false)
    }
    // 圆形不裁剪：形状完全由 drawCircle 决定，避免 outline 被离散成多边形（八边形）
    if (!round) m = m.clip(shape)

    m = if (round) {
        // v2.11.3：圆形的底色也交给 drawCircle 画（而不是 background 填矩形 + 依赖 clip）。
        // 这样形状由绘制路径本身保证是正圆，不再受 outline 离散化影响。
        m
    } else if (hazeState != null && spec.blur > 0.dp) {
        m.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = tint,
                tints = listOf(HazeTint(Color.White.copy(alpha = if (dark) 0.05f else 0.22f))),
                blurRadius = spec.blur,
                noiseFactor = spec.noise,
                fallbackTint = HazeTint(
                    if (dark) Color(0xFF1A2028).copy(alpha = 0.97f)
                    else Color.White.copy(alpha = 0.97f)
                )
            )
        )
    } else {
        m.background(tint)
    }

    m = m.drawWithContent {
        val w = 1.dp.toPx()
        if (round) {
            drawCircle(color = tint)
            // v2.11.3：圆形只用一条「从上到下」的渐变收尾，不再叠第二层径向柔光。
            // 之前两层渐变 + 大半径叠加，在圆底留下了月牙状的亮弧。
            // endY 用整高而不是 0.55×高：渐变在底部自然收到全透明，不存在「中途截断」的位置。
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(highTop, Color.Transparent),
                    startY = 0f,
                    endY = size.height
                )
            )
            drawContent()
            return@drawWithContent
        }
        // 顶部高光（光从上方来，覆盖上部 45%）
        val highlightHeight = size.height * 0.45f
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(highTop, Color.Transparent),
                startY = 0f,
                endY = highlightHeight
            ),
            size = Size(size.width, highlightHeight)
        )
        // 底部反射（光在玻璃底边聚集）
        val sheenTop = size.height * 0.82f
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, sheenBottom),
                startY = sheenTop,
                endY = size.height
            ),
            topLeft = Offset(0f, sheenTop),
            size = Size(size.width, size.height - sheenTop)
        )
        // 厚度：上沿一条亮边、下沿一条暗边，中间再收一圈内光亮线
        drawLine(edgeTop, Offset(w, w), Offset(size.width - w, w), strokeWidth = w)
        drawLine(edgeBottom, Offset(w, size.height - w), Offset(size.width - w, size.height - w), strokeWidth = w)
        drawLine(
            innerEdge,
            Offset(w * 2f, w * 2f),
            Offset(size.width - w * 2f, w * 2f),
            strokeWidth = w * 0.6f
        )
        drawContent()
    }

    if (interactive) {
        m = m.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull()
                    touch = if (change != null && change.pressed) change.position else null
                }
            }
        }
    }

    // 圆形不加整圈描边（同上）：矩形/胶囊需要边缘光来表达边界，圆形靠自身颜色对比即可
    if (round) return m
    return m.border(1.dp, borderColor, shape)
}
