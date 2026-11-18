package com.qingjizhang.app.ui.components

import android.os.Build
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.qingjizhang.app.ui.theme.GlassArea
import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.GlassPerf
import com.qingjizhang.app.ui.theme.InteractiveGlassState
import com.qingjizhang.app.ui.theme.LocalAppColors
import com.qingjizhang.app.ui.theme.LocalGlassBar
import com.qingjizhang.app.ui.theme.LocalGlassEnabled
import com.qingjizhang.app.ui.theme.LocalGlassPerf
import com.qingjizhang.app.ui.theme.barGlassToken
import com.qingjizhang.app.ui.theme.liquidGlass

/**
 * v2.55.0 · **页面内的真折射源**。
 *
 * 底栏之所以有真玻璃，是因为它画在 NavHost 那块 `layerBackdrop` **外面**，能采到整页内容。
 * 页面里的顶栏 / 页签条画在那块图层**内部**，一旦拿它采样就是「图层里的东西采样包含自己的图层」，
 * RenderThread 在 native 层递归崩（v2.22.0 的教训）。
 *
 * 所以页面自己再录一层：**只录滚动内容**（不含顶栏、页签条），画在它上面的控件就能安全采样。
 * 结构必须是并列的两个兄弟：
 * ```
 * Box {
 *     Column(Modifier.layerBackdrop(pageBackdrop).verticalScroll(...)) { 内容 }   // ① 录
 *     CompositionLocalProvider(LocalBarGlassBackdrop provides pageBackdrop) {     // ② 采
 *         Column { TopBar(...); SegTabs(...) }
 *     }
 * }
 * ```
 * ⚠️ 千万**不要**把这个 local provide 到内容层所在的子树里 —— 那就是自己采自己。
 *
 * 默认 null = 没有折射源，[barGlass] 自动落回仿制路径（其它页面不用改）。
 */
val LocalBarGlassBackdrop = compositionLocalOf<LayerBackdrop?> { null }

/**
 * v2.54.0 · **顶栏那一族的玻璃**：页签条、区间胶囊、右上角图标胶囊共用。
 *
 * 和底栏是同一套材质（[GlassLevel.Regular] + [GlassArea.Bar]）。
 *
 * **两条路径**（v2.55.0）：
 * 1. 页面上游提供了 [LocalBarGlassBackdrop]（首页 / 账户 / 总览已经改成「内容层 + chrome 层」
 *    的叠加布局）→ 走**真折射**，和底栏一模一样的 blur + lens；
 * 2. 没有折射源（其它页面 / 弹窗）→ 走仿制路径。仿制路径的兜底色是 90% 白，那是给
 *    「背后有清晰内容」准备的，顶栏背后常常只有页面渐变，90% 白会把胶囊读成一块**实心白片**，
 *    所以这里显式压到 ~55%，让它和底栏那块真玻璃在观感上接得住。
 *
 * v2.60.0：**只收一个 `height`**。膜浓度、折射带、跟手光斑全部由 [barGlassToken] 从这个高度
 * 算出来（越矮越实 / 折射带 = 短边 30%）。以前三个调用点各写一套数，改一个控件要先把另外两个
 * 翻出来对，现在只需要报高度 —— 高度是控件自己的事实，不是材质的旋钮。
 *
 * @param height 控件高度（stadium 的短边）。折射带的硬约束看的是圆角半径，非 stadium 也传短边。
 */
@Composable
fun Modifier.barGlass(
    height: Dp,
    shape: Shape = CircleShape,
    pointer: InteractiveGlassState? = null,
    /**
     * v2.71.0：压淡仿制路径的白膜（null = 用 [barGlassToken] 算出来的值）。
     *
     * 给「底下自己铺了一层浅色槽」的分段条用（[com.qingjizhang.app.ui.components.GlassSegBar]
     * 的 `slot`）：0.58 白的膜会把槽的灰盖掉，玻璃和卡片背景差不到 4 个色阶，
     * 整条读成「什么都没有」。压到 0.30 让槽透出来，同时保留描边与跟手光斑。
     */
    fallbackAlpha: Float? = null,
): Modifier {
    val c = LocalAppColors.current
    val sourced = LocalBarGlassBackdrop.current
    val token = barGlassToken(height)
    val alpha = fallbackAlpha ?: token.alpha
    return liquidGlass(
        level = GlassLevel.Regular,
        shape = shape,
        // 胶囊 outline 离散化会砸出一圈灰边（底栏同款教训），阴影一律不画
        showShadow = false,
        pointer = pointer,
        pointerLight = token.pointerLight,
        area = GlassArea.Bar,
        refractionHeightOverride = token.refraction,
        // null 时 liquidGlass 自己会退回仿制路径
        backdrop = sourced,
        // 深色比浅色多 6 个点：深底上的半透明膜更容易糊成「灰片」，要更实一点才立得住
        fallbackTint = if (c.isDark) {
            Color(0xFF161C24).copy(alpha = alpha + 0.06f)
        } else {
            Color.White.copy(alpha = alpha)
        }
    )
}

/**
 * v2.58.0 · **顶栏的真模糊**（不是胶囊，是整条背景带）。
 *
 * 为什么需要它：顶栏以前只有一层同色渐变雾（`drawBehind` 白雾），内容是**被刷白**而不是被模糊 ——
 * 字形轮廓还在，滚到标题旁边就和标题糊在一起。用户看到的「首页 / 账户 / 总览 和底下内容混在一起」
 * 就是这个。
 *
 * 和底栏的玻璃共用同一个采样源（[LocalBarGlassBackdrop]），但**不画折射、不铺色膜、不描边**：
 * 顶栏要的只是「把背后的东西弄糊」，多余的材质会把它读成一块大玻璃板。
 *
 * 三条退化路径（都返回原 Modifier，调用点的雾照样生效）：
 * 1. 没有采样源（其它页面）—— 那些页面首屏内容不会从顶栏下穿过，没有模糊的必要；
 * 2. API < 31 —— 没有 RenderEffect，Backdrop 会把「清晰复制」的背景画上去，比不糊更丑；
 * 3. 关掉液态玻璃 / 底栏玻璃被关 / 性能降档到 Fake。
 *
 * @param radius 模糊半径。13dp 是「看得出被糊掉、但还认得出色块」的档位：
 *   再小等于没糊，再大（底栏的 22dp）会糊成一片纯色，反而看不出后面有东西经过。
 * @param fade 下沿渐隐带高度（v2.59.0）。见 [TopChromeFade]。
 */
@Composable
fun Modifier.topBarBlur(radius: Dp = 13.dp, fade: Dp = TopChromeFade): Modifier {
    val src = LocalBarGlassBackdrop.current ?: return this
    if (Build.VERSION.SDK_INT < 31) return this
    val perf = LocalGlassPerf.current
    if (!LocalGlassEnabled.current || !LocalGlassBar.current || perf == GlassPerf.Fake) return this
    val fadePx = with(LocalDensity.current) { fade.toPx() }
    val rampPx = with(LocalDensity.current) { TopChromeRamp.toPx() }
    return this
        // v2.59.0：模糊层要能**半透明**地盖在清晰内容上，下沿才不会切出一条横线。
        // Offscreen 把这一层先离屏画好，再用 DstIn 的竖向 alpha 渐变把它「擦淡」，
        // 上沿实心、下沿归零 —— 内容从「糊」到「清」是一条渐变，不是一个台阶。
        // 少了这个离屏层，DstIn 会作用到同一块画布上已经画好的页面内容，把它一起擦掉。
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            // v2.66.0：上沿渐入。DstIn 是按「画到哪算哪」生效的，
            // 所以这里连着画两块遮罩：顶部 0→1、底部 1→0，中间不动
            if (rampPx > 0f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color.Black,
                        startY = 0f,
                        endY = rampPx
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
            if (fadePx > 0f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Black,
                        1f to Color.Transparent,
                        startY = size.height - fadePx,
                        endY = size.height
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
        }
        .drawBackdrop(
            backdrop = src,
            shape = { RectangleShape },
            effects = {
                // 饱和度只抬 1.12：这是「背景」不是玻璃。抬到 1.45（玻璃档位）会把页面上的
                // 彩色分类图标糊成一片荧光色，比不糊还乱。
                //
                // ⚠️ brightness 必须留在 0（v2.58 是 ±0.02/-0.04）。
                // 顶栏模糊带的上沿就压在状态栏下边缘：只要带内整体抬/压 2% 亮度，
                // 状态栏那一条底色就和标题栏差 5 个色阶，交界处立刻是一条横线。
                // 用户看到的「状态栏和标题之间有横线」就是这 5 个色阶。
                colorControls(brightness = 0f, saturation = 1.12f)
                blur(radius.toPx())
            }
        )
}

/**
 * v2.67.0 · **模糊带上沿的渐入高度 = 0（取消）**。
 *
 * v2.66 给它 16dp，是因为那时页面从**状态栏下沿**起笔（Scaffold 的 systemBars 内边距），
 * 模糊层顶边正好压在那条线上，而模糊有 13dp 的溢出，会把下面的色块抬上来 ——
 * 上沿第一行比上面亮 2~3 个色阶，就是一整条横贯全屏的直线。
 *
 * 但 v2.67 起页面从**屏幕第一行**起笔（见 AppRoot 的 `contentWindowInsets`），
 * 模糊层顶边被屏幕裁掉了：上方没有任何可比的东西，渐入反而在材质内部造出
 * 「越往下越糊」的浓度分界，看起来又是一条线。
 *
 * 所以常量留着、值置 0。以后真需要渐入，改这个数即可，绘制代码不用动。
 */
val TopChromeRamp: Dp = 0.dp

/**
 * v2.59.0 · **顶栏下沿的渐隐带高度**。
 *
 * 模糊带必须有厚度才能模糊，而有厚度就一定有「下沿」。下沿如果是硬边，
 * 就会看到「上面一团糊、下面突然清晰」的接缝（用户反馈的第二条横线）。
 *
 * 做法照厘米记账（`LedgerTopBarFadeHeight = 28`）：chrome 层最底部空出这一段**透明**的带子，
 * 模糊 + 雾在这段里线性淡到 0；内容层再靠 `chromeHeight` 把首屏让开同样高度。
 * 于是首屏永远不糊，滚动时内容先进渐隐带（越往上越糊）、再进标题栏，
 * 中间没有一条能看见的边界。
 *
 * ⚠️ v2.66.0：渐隐**必须提前到底**（见 [BarGlassTail] 的 0.78 落点）。
 * 以前灰度正好在带子的最后一行归零，而内容层从同一行开始画 —— 两件事在同一像素行相接，
 * 归零那一行还留着 1~2% 的雾，就又是一条 1px 的暗线。
 */
val TopChromeFade: Dp = 20.dp

/** 雾在渐隐带里的落点：0.78 处就已经是 0，最后 22% 保持纯透明，和内容层不产生台阶 */
internal const val BarGlassTailEnd = 0.78f
