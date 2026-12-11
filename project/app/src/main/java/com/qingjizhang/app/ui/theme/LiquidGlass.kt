package com.qingjizhang.app.ui.theme

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.effect
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle

/**
 * 液态玻璃的**三档材质**（v2.11.0，v2.17.1 接真折射）。
 *
 * 为什么分三档：底栏、对话框、FAB 如果共用一组参数，小控件会显得太薄、大浮层又不够实。
 * 按 iOS 26 的分层思路拆开后：
 *
 * - [GlassLevel.Thin]：大浮层（面板、对话框、全屏预览）——透一点、阴影大而软；
 * - [GlassLevel.Regular]：导航层（底栏、顶栏、搜索框）——最标准的玻璃；
 * - [GlassLevel.Thick]：小控件（FAB、小圆）——几乎实心，靠强边缘光表达「厚」。
 *
 * **两条绘制路径**（v2.17.1）：
 *
 * 1. **真折射（Backdrop）**：调用方传 [backdrop] 且系统 >= 31 时走这条。用 GPU 着色器
 *    采样背后的真实内容，做「着色 → 高斯模糊 → 边缘向内挤压（lens）」，
 *    玻璃边缘会把背景**吸进去**，这才是真正的液态玻璃。API < 33 没有 RuntimeShader，
 *    lens 自动跳过（只剩模糊）。
 * 2. **仿制玻璃（老路径）**：弹窗在自己的 Window 里拿不到宿主画面，低版本也没有
 *    RenderEffect，仍用「半透明底 + 顶部高光 + 底部反射 + 边缘光」近似厚度。
 *
 * 「减弱视觉效果」开关打开时两条路径都退化成实心卡片，不画任何高光/阴影。
 */
enum class GlassLevel { Thin, Regular, Thick }

private data class GlassSpec(
    /** 浅色模式底色（真折射路径：压在模糊后的背景上，越透越像玻璃） */
    val tintLight: Color,
    /** 深色模式底色（真折射路径） */
    val tintDark: Color,
    /**
     * 仿制路径（低版本 / 弹窗）的底色。
     * 没有模糊兜底时底色必须几乎不透光，否则背后的内容会「清晰地」透出来，比不透明还难看。
     */
    val tintFallbackLight: Color,
    val tintFallbackDark: Color,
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
    /** 模糊半径（真折射路径） */
    val blur: Dp,
    /** 折射高度：玻璃「厚度」，必须 <= 最小圆角，否则角上会断 */
    val refractionHeight: Dp,
    /** 折射位移：背景被挤压的量 */
    val refractionAmount: Dp,
    /**
     * 真放大的分母（v2.99.0，`< 1` 才放大）—— 存根的 `mag = p / uMagnify - p`。
     * 见 [magnifyOf] / [GlassMagnify.kt]；以前没有它，只能靠加大 [refractionAmount] 逼近。
     */
    val magnify: Float,
    /** 色散（边缘彩虹）：只有小控件开，大面积开会有明显彩边且更耗 */
    val dispersion: Boolean
)

/*
 * v2.22.0 参数重定：从「毛玻璃」改回「透镜」。
 *
 * 起因是把厘米记账的 AGSL 抠出来对比，发现**两边折射用的是同一个公式**
 * （`circleMap(x) = 1 - √(1-x²)`，见反编译 `com/Mashiro/c1/br0.java`，Backdrop 的
 * `effects/LensKt` 里也是它）。所以差的不是算法，是三个参数的比例：
 *
 * | | 我们（v2.21.1） | 厘米记账 | 观感差在哪 |
 * |---|---|---|---|
 * | blur | 22~24 dp | **3 dp** | 糊太多，背后内容全抹平 → 像毛玻璃 |
 * | 折射带 H | 8 dp | **20 dp** | 带太窄，边缘只有一条细线在折 |
 * | 折射位移 | 14~16 dp | **24 dp** | 折得浅，凸透镜感不足 |
 *
 * 新值统一按「糊得轻、折得重」的方向靠近他们（不完全照抄，因为我们的底色是纯色不是图片，
 * blur 太小会让玻璃后面的文字太清楚反而不干净，所以留了 3~6dp 而非 3dp）。
 *
 * **一条硬约束**：`refractionHeight` 必须 ≤ 控件最小圆角半径，否则折射带会吃掉整个圆角，
 * 整块面积都在变形。圆角小的控件（SegSmall 12dp）要显式传 `refractionHeightOverride`。
 */
private val ThinSpec = GlassSpec(
    tintLight = Color.White.copy(alpha = 0.52f),
    tintDark = Color(0xFF161C24).copy(alpha = 0.58f),
    tintFallbackLight = Color.White.copy(alpha = 0.62f),
    tintFallbackDark = Color(0xFF161C24).copy(alpha = 0.66f),
    borderLight = Color.White.copy(alpha = 0.85f),
    borderDark = Color.White.copy(alpha = 0.16f),
    innerLight = Color.White.copy(alpha = 0.30f),
    innerDark = Color.White.copy(alpha = 0.10f),
    highlight = 0.12f,
    shadowNear = 8.dp,
    shadowFar = 32.dp,
    blur = 6.dp,
    refractionHeight = 18.dp,
    // v2.99.0：26 → 22。v2.95 把位移拉到 26 是为了「没有放大」时让边缘更鼓；
    // 现在有了真放大（magnify 0.94），位移回到 22，否则两者叠加会把边缘扯出重影。
    refractionAmount = 22.dp,
    magnify = 0.94f,
    dispersion = false,
)

private val RegularSpec = GlassSpec(
    // 真折射下背景已经被模糊+挤压，膜层不需要那么白，否则看不出「透」
    tintLight = Color.White.copy(alpha = 0.46f),
    tintDark = Color(0xFF161C24).copy(alpha = 0.50f),
    // 2.16.x 的取值：没有模糊时靠高不透明度保证任何页面下都干净
    tintFallbackLight = Color.White.copy(alpha = 0.90f),
    tintFallbackDark = Color(0xFF161C24).copy(alpha = 0.92f),
    // 浅色：玻璃自身半透明，边界靠顶部高光 + 极淡白边，不再用不透明白边（会糊成一片）
    borderLight = Color.White.copy(alpha = 0.55f),
    borderDark = Color.White.copy(alpha = 0.14f),
    innerLight = Color.White.copy(alpha = 0.22f),
    innerDark = Color.White.copy(alpha = 0.08f),
    highlight = 0.20f,
    shadowNear = 10.dp,
    shadowFar = 28.dp,
    blur = 4.dp,
    refractionHeight = 18.dp,
    // v2.99.0：25 → 22，同上（真放大接手了「边缘更鼓」这件事）
    refractionAmount = 22.dp,
    magnify = 0.93f,
    dispersion = false,
)

private val ThickSpec = GlassSpec(
    // Thick 一般由调用方传品牌色（accent），这里的白底是「白色控件」兜底
    tintLight = Color.White.copy(alpha = 0.88f),
    tintDark = Color.White.copy(alpha = 0.10f),
    tintFallbackLight = Color.White.copy(alpha = 0.88f),
    tintFallbackDark = Color.White.copy(alpha = 0.10f),
    // 圆形控件上一圈 95% 白会变成「若有若无的小白圈」（v2.11.1 修复），压到 0.42
    borderLight = Color.White.copy(alpha = 0.42f),
    borderDark = Color.White.copy(alpha = 0.18f),
    innerLight = Color.White.copy(alpha = 0.45f),
    innerDark = Color.White.copy(alpha = 0.12f),
    highlight = 0.28f,
    // v2.11.2：落影减半——原来 12/24dp 在加号下方看得见一片暗影
    shadowNear = 6.dp,
    shadowFar = 14.dp,
    blur = 3.dp,
    refractionHeight = 16.dp,
    // v2.99.0：27 → 24。小圆控件面积小，位移 + 放大都抬得动，放大感最明显。
    refractionAmount = 24.dp,
    magnify = 0.90f,
    // 小面积才开色散（厘米记账也只给滑块开）：FAB / 珠子这种尺寸，彩虹边是加分
    dispersion = true,
)

private fun specOf(level: GlassLevel): GlassSpec = when (level) {
    GlassLevel.Thin -> ThinSpec
    GlassLevel.Regular -> RegularSpec
    GlassLevel.Thick -> ThickSpec
}

/**
 * v2.95.0 · 玻璃的「内发光」与「背光次高光」。
 *
 * 这两条在存根（以及 Cresto / 厘米那一族）里都是**同一个片元着色器**里算的：
 * - 内发光：`pow(t, 3)`，`t` 是像素到内边缘的归一化距离 —— 光紧贴边缘、向内三次方衰减；
 * - 背光次高光：`0.42 · pow(max(-n·L, 0), 2)`，主光源在左上 45°，这一项点亮的是**背光面**（右下）。
 *
 * 我们的玻璃走的是 `kyant/backdrop` —— lens 只暴露三个参数，这两条公式在库的 AGSL 里面，
 * 拿不到。所以这里改成**在 `onDrawSurface` 里再叠一层**：先把圆角路径裁出来（保证不漏到形状外），
 * 再用 `BlurMaskFilter` 画一条内描边当「三次方衰减」，最后在右下角补一片径向弱光当背光面。
 * 观感接近，但不是同一个公式 —— 别把它当成 1:1。
 *
 * 成本：一块玻璃每帧一次 `createOutline` + 一次 `drawPath`(带 maskFilter) + 一次径向渐变圆。
 * 所以只在 Full 档（`perf.allowLens`）且非圆形、非纯透明时开，其它情况一次都不画。
 */
private fun DrawScope.drawGlassEdgeLight(
    shape: Shape,
    glowPaint: Paint,
    innerAlpha: Float,
    backAlpha: Float
) {
    if (innerAlpha <= 0.002f && backAlpha <= 0.002f) return
    val path = Path().apply {
        addOutline(shape.createOutline(size, layoutDirection, this@drawGlassEdgeLight))
    }
    clipPath(path) {
        if (innerAlpha > 0.002f) {
            // 描边中心压在路径上、模糊半径大于线宽的一半 ⇒ 光只往内铺一层（外侧被 clip 掉）
            glowPaint.color = Color.White.copy(alpha = innerAlpha.coerceIn(0f, 0.62f))
            drawIntoCanvas { canvas -> canvas.drawPath(path, glowPaint) }
        }
        if (backAlpha > 0.002f) {
            // 背光面：圆心放在右下 72% / 86%，一个偏心的径向弱光
            val r = maxOf(size.width, size.height) * 0.88f
            val center = Offset(size.width * 0.72f, size.height * 0.86f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = backAlpha.coerceIn(0f, 0.28f)),
                        Color.Transparent
                    ),
                    center = center,
                    radius = r
                ),
                radius = r,
                center = center,
                blendMode = BlendMode.Plus
            )
        }
    }
}

/**
 * 这块玻璃属于哪个「面」（v2.28.0）。
 *
 * 两个独立开关 [LocalGlassBar] / [LocalGlassCard] 分别管一组控件，靠这个参数分流：
 * - [Bar]：底栏胶囊、悬浮加号、底栏选中珠（常驻、每帧采样）
 * - [Card]：弹窗 / 浮层、玻璃按钮、玻璃滑块、分段轨道（用时才出现）
 */
enum class GlassArea { Bar, Card }

/**
 * 统一的液态玻璃修饰符。
 *
 * @param level 材质档位（见 [GlassLevel]）
 * @param shape 形状（胶囊 / 圆角矩形 / 圆形）。必须是 `CornerBasedShape` 或 Capsule 的
 *   连续形状——真折射要靠它取圆角半径，其它形状会退化成仿制玻璃（lens 会抛异常）。
 * @param backdrop 真折射的采样源。传了才走 GPU 路径，调用方必须在内容层挂
 *   `Modifier.layerBackdrop(同一个 backdrop)`。**弹窗是独立 Window，拿不到宿主画面，不要传。**
 * @param accent 小控件（Thick）的品牌色着色
 * @param showShadow 是否落影（贴着别的玻璃时可关掉，避免阴影叠阴影）
 * @param round 圆形控件（FAB / 小圆）：仿制路径改用径向高光，不画直线厚度边与底部反射
 */
@Composable
fun Modifier.liquidGlass(
    level: GlassLevel = GlassLevel.Regular,
    shape: Shape = GlassShapes.Dialog,
    accent: Color? = null,
    showShadow: Boolean = true,
    round: Boolean = false,
    backdrop: Backdrop? = null,
    /** 跟手高光：传了之后手指按在玻璃上，亮斑会落在手指下面（见 [InteractiveGlassState]） */
    pointer: InteractiveGlassState? = null,
    /** 跟手高光的强度（0~1），默认按「轻轻一层」给 */
    pointerLight: Float = 0.18f,
    /** 覆盖档位的色散开关：小面积控件开彩虹边好看，大面积会脏（null = 用档位默认） */
    dispersion: Boolean? = null,
    /**
     * 纯透明玻璃：**不铺任何颜色膜、不描边**，只留「折射 + 边缘光」。
     *
     * 给液体玻璃珠用（v2.19.3）。普通玻璃靠一层白/黑膜表达「有块东西在那里」，
     * 但珠子是浮在底栏玻璃**上面**的第二层，再铺膜就会出现「中间一圈品牌色、
     * 外面一圈白边」的双层结构，看着像贴了张色纸。纯透明时珠子完全靠背景被
     * 挤压放大 + 一圈高光来体现形状，才是真的「从玻璃里鼓出来」。
     */
    clear: Boolean = false,
    /**
     * 覆盖档位的模糊半径。做形变动画的控件（选中珠）用小一点：
     * 模糊半径直接决定每帧采样次数，22dp 在缩放动画里会明显掉帧。
     */
    blurOverride: Dp? = null,
    /**
     * 覆盖档位的折射带宽度。**必须 <= 控件最小圆角半径**，否则折射带会吃掉整个圆角，
     * 整块面积都在变形。圆角小的控件（次级分段 12dp）必须显式传小值。
     */
    refractionHeightOverride: Dp? = null,
    /**
     * 这块玻璃归「底栏」还是「卡片」（v2.28.0）。
     *
     * 对应设置里的两个独立开关，默认 [GlassArea.Card]——绝大多数调用点都是弹窗 / 按钮。
     * 底栏那三个调用点（胶囊底、悬浮加号、选中珠）显式传 [GlassArea.Bar]。
     */
    area: GlassArea = GlassArea.Card,
    /**
     * **只覆盖仿制路径**的底色（v2.54.0）。
     *
     * 为什么需要：没有真折射源的控件（页面内的顶栏 / 页签条 —— 采样自己所在的图层会崩）
     * 走的是仿制路径，而仿制路径的兜底色是 90% 白 —— 因为它默认背后是「清晰的内容」。
     * 但顶栏这类控件背后只有页面渐变底色，没有任何会透出细节的东西，90% 白只会让它
     * 看起来像一块**实心白片**，跟底栏那块真玻璃完全不搭。
     *
     * 传一个更透的色（≈55% 白）就能让「底栏 / 顶栏」读成同一种材料。
     * 真折射路径不受影响（那里的透明度由 [GlassSpec.tintLight] 决定）。
     */
    fallbackTint: Color? = null,
    /**
     * v3.0.1-beta6：按场景覆盖性能档（见 [PerfPolicy]）。
     * null = 用全局结论；浮层会传 `Overlay` 场景，长列表传 `LongList`。
     */
    perfOverride: GlassPerf? = null
): Modifier {
    val c = LocalAppColors.current
    val dark = c.isDark
    val spec = specOf(level)
    val perf = perfOverride ?: LocalGlassPerf.current

    // 按压强度（v2.22.0）：0 = 静置，1 = 按到底。
    //
    // 这一行抄的是厘米记账「按下时玻璃变清澈」那条（02 §?）：按下 blur 递减、折射增强，
    // 手抬起来回落。他们是用手写 shader 的 progress uniform 做的，我们不需要——
    // 直接改 blur/lens 两个参数就是同一个效果（Backdrop 每帧重设 RenderEffect）。
    //
    // 必须放在「减弱视觉效果」提前 return **之前**：Compose 要求 composable 的调用顺序
    // 在重组之间保持稳定，不能只在某条分支里调 animateFloatAsState。
    // v2.56.0：改用全局唯一的按压进度曲线（[AppMotion.pressProgress] = spring(ζ=1, K=1000)）。
    // 以前这里自己写了一个 1200 —— 和 PressLens 光斑、按钮缩放用的不是同一条曲线，
    // 于是「按下去」这件事在同一屏上有多套节奏。厘米全局只有一条 `pressProgress`。
    val press by animateFloatAsState(
        targetValue = if (pointer?.pressed == true) 1f else 0f,
        animationSpec = LocalAppMotion.current.pressProgress(),
        label = "glassPress"
    )

    // 实心回退，三种情况走同一条路（都「不画任何高光/阴影/折射」）：
    // 1. 用户关掉了「液态玻璃」总开关（v2.27.0）——他要普通界面
    // 2. 这块玻璃所属的面被单独关掉了（v2.28.0：底栏玻璃 / 卡片玻璃）
    // 3. 性能自动降级到 Fake（v2.22.0）——最后一道兜底，宁可难看也不能卡
    //
    // 注意这里**不读** LocalReduceEffects：v2.27.0 起那个开关只管动效（全息倾斜），
    // 不再管玻璃。老用户之前开过「减弱视觉效果」的，由 VM 侧的迁移逻辑翻成「液态玻璃 = 关」。
    val areaOn = if (area == GlassArea.Bar) LocalGlassBar.current else LocalGlassCard.current
    if (!LocalGlassEnabled.current || !areaOn || perf == GlassPerf.Fake) {
        return this
            .clip(shape)
            .background(accent ?: c.card)
            .border(1.dp, c.line, shape)
    }

    val tint = when {
        clear -> Color.Transparent
        else -> accent ?: if (dark) spec.tintDark else spec.tintLight
    }
    val borderColor = if (dark) spec.borderDark else spec.borderLight

    // v2.95.0：内发光 / 背光次高光的画笔。BlurMaskFilter 是重对象，
    // 放 remember 里建一次；只换 color（每帧在 draw 阶段改），不复用路径。
    val glowWidthPx = with(LocalDensity.current) { 2.dp.toPx() }
    val glowPaint = remember(dark) {
        Paint().apply {
            style = PaintingStyle.Stroke
            isAntiAlias = true
            asFrameworkPaint().maskFilter = android.graphics.BlurMaskFilter(
                glowWidthPx * 1.8f,
                android.graphics.BlurMaskFilter.Blur.NORMAL
            )
        }
    }

    // ---------------- 路径 1：真折射（Backdrop） ----------------
    // API 31 才有 RenderEffect（模糊），33 才有 RuntimeShader（lens），更低时 Backdrop 会
    // 自己跳过对应效果；但**不能**低于 31——那时滤镜整体失效，玻璃里会出现一块「清晰复制」
    // 的背景，比不透明还难看，所以直接走仿制路径。
    // 真折射的采样源：只认调用方**显式传**的那个。
    //
    // v2.22.1：`LocalGlassBackdrop` 现在恒为 null，不是忘了 provide，是故意留空。
    // v2.22.0 曾经把 NavHost 那块 layerBackdrop 从这里下发给全局，结果是页面内的控件
    // 去采样「包含自己的那块图层」—— 采样递归，RenderThread 在 native 层直接崩，
    // Java 层抓不到堆栈（表现就是切页闪退 + 没日志）。详见 AppRoot 里的说明。
    //
    // 留这个 local 只是为了将来给某一页套「内部 layer」时能用，谁 provide 谁负责
    // 保证那块 layer 不包含采样者自己。
    val backdropSource = backdrop ?: LocalGlassBackdrop.current
    if (backdropSource != null && Build.VERSION.SDK_INT >= 31) {
        var m: Modifier = this
        if (showShadow && !round) {
            m = m
                .shadow(spec.shadowFar, shape, clip = false)
                .shadow(spec.shadowNear, shape, clip = false)
        }

        // ---------------- v2.85.0：双层（锐层 + 糊层） ----------------
        //
        // 抄的是 Cresto 的 `multiLayerGlass`：它建两条独立 RenderEffect 链
        // （`blur2dp/α1` 和 `blur16dp/α0.8`），再 `createBlendModeEffect(..., SRC_OVER)` 合成。
        // 我们不去拼 RenderEffect（那要自己写 lens 的 AGSL，还得跟库的采样域对齐），
        // 改成**串两层 drawBackdrop** —— 结果是等价的：
        // 上层 `α` 盖在下层上，与 SRC_OVER 的 `upper·α + lower·(1-α)` 是同一个式子。
        //
        // 观感差别（这是这一版的主要目的）：单层玻璃只有「糊的程度」一个旋钮，
        // 糊少了像一块透明塑料，糊多了背后全抹平。叠一层 blur≈1.5dp 的锐像之后，
        // 底下的色块边界、滚动过去的卡片边会**隐隐留在玻璃里**，玻璃才有厚度。
        //
        // 什么时候不叠：
        // - `Thick`（FAB / 珠子 / 小圆）：面积小，看不出锐像，白付一次采样
        // - `clear`（透明玻璃珠）：本来就靠折射表达形状，再糊一层会变浑浊
        // - 降档到 LensOff / Fake：这一层纯属锦上添花，先砍它保帧率
        val doubleLayer = level != GlassLevel.Thick && !clear && !round && perf.allowLens
        val sharpAlpha = if (dark) 0.16f else 0.22f

        // 亮度重映射（见 GlassTone.kt）。只在 Full 档挂：它是全屏一次采样，
        // 和 lens 同价位，降档时一起关。
        val toneEffect = if (perf.allowLens) {
            remember(level, dark) { toneRenderEffectOrNull(toneRecipeOf(level, dark)) }
        } else null

        m = m.drawBackdrop(
            backdrop = backdropSource,
            shape = { shape },
            effects = {
                // 顺序锁死：colorFilter → blur → lens（官方要求，乱序出来是脏的）
                colorControls(
                    brightness = if (dark) -0.04f else 0.02f,
                    saturation = if (dark) 1.15f else 1.45f
                )
                // 按下变清澈：模糊退到 15%（v2.56.0 从 40% 再压）。
                // 厘米的公式是 `blur = (1 - p) × 基准`，也就是**按到底就完全不糊** ——
                // 手指压着的那块玻璃贴脸清晰，抬起来才恢复磨砂。以前只退 60%，
                // 手感和静置差别不大，等于白做。
                blur(((blurOverride ?: spec.blur) * (1f - 0.85f * press)).toPx())
                if (Build.VERSION.SDK_INT >= 33 && perf.allowLens) {
                    lens(
                        // 折射带加宽 25%、位移加深 20%：按下时「玻璃长厚了」
                        refractionHeight = (refractionHeightOverride ?: spec.refractionHeight)
                            .toPx() * (1f + 0.25f * press),
                        refractionAmount = spec.refractionAmount.toPx() * (1f + 0.2f * press),
                        chromaticAberration = dispersion ?: spec.dispersion
                    )
                    // v2.99.0：真放大（存根 `mag = p/uMagnify - p`）。必须排在 lens 之后，
                    // 顺序反了会变成「放大镜里的放大镜」。按下时再放大一点（玻璃贴脸）。
                    // v3.0.1：挂之前先过 [GlassShaderGuard] 的 1×1 试画 —— 这条 AGSL 在效果链里，
                    // 编译失败会崩在绘制阶段，外面没有 try/catch 兜得住，只能事前问一句。
                    if (GlassShaderGuard.ok("magnify", MAGNIFY_AGSL, "content")) {
                        magnify(magnify = spec.magnify - 0.03f * press)
                    }
                }
                // 亮度重映射放链尾（Cresto 也是把 materialEffect 放在多层合成之后）：
                // 它作用的是「已经糊过、折过」的最终成像，把整体拉到中间调。
                toneEffect?.let { effect(it) }
            },
            // 镜面高光：光源固定在左上 45°，比手画的渐变自然。
            // width 是亮边宽度，blur 决定「糊」的程度，alpha 统一由材质档位给。
            highlight = {
                Highlight(
                    width = 0.6.dp,
                    blurRadius = 3.dp,
                    alpha = spec.highlight.coerceIn(0f, 1f) * 2f,
                    style = HighlightStyle.Default(
                        color = Color.White,
                        blendMode = BlendMode.Plus,
                        angle = 45f,
                        falloff = 1f
                    )
                )
            },
            // 玻璃膜的着色：压在模糊后的背景之上、内容之下
            onDrawSurface = {
                drawRect(tint)
                // v2.95.0：内发光 + 背光次高光（存根真实差距①②里的两条，见 drawGlassEdgeLight）
                if (perf.allowLens && !clear && !round) {
                    drawGlassEdgeLight(
                        shape = shape,
                        glowPaint = glowPaint,
                        // 亮玻璃的 innerLight 本来是「膜的内圈色」，直接当强度会太淡，×1.5 才看得出来
                        innerAlpha = (if (dark) spec.innerDark else spec.innerLight).alpha * 1.5f,
                        // 主高光 0.42 倍给背光面（存根公式里的 0.42 系数）
                        backAlpha = spec.highlight * 0.42f * 1.6f
                    )
                }
                // 跟手高光（v2.18.0）：读 state 发生在 draw 阶段，只重绘不重组
                val p = pointer?.pointer
                if (p != null) {
                    val r = size.maxDimension * 0.95f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = pointerLight.coerceIn(0f, 1f)),
                                Color.Transparent
                            ),
                            center = p,
                            radius = r
                        ),
                        radius = r,
                        center = p
                    )
                }
            }
        )

        // 锐层：同一块形状上再叠一层「几乎不糊」的采样，只铺一层很淡的膜。
        // 上限 22% 白 —— 再多就不再是「玻璃里隐约有东西」，而是把背后内容直接透出来。
        // 不铺 highlight（下层那条镜面边已经给足了），不铺光斑（下层跟手就够）。
        if (doubleLayer) {
            m = m.drawBackdrop(
                backdrop = backdropSource,
                shape = { shape },
                effects = {
                    blur(maxOf((blurOverride ?: spec.blur) * 0.34f, 1.5.dp).toPx())
                    if (Build.VERSION.SDK_INT >= 33) {
                        lens(
                            // 锐层的折射只给一半：位移按全量走会变成「放大镜里的放大镜」
                            refractionHeight = (refractionHeightOverride ?: spec.refractionHeight)
                                .toPx() * 0.5f,
                            refractionAmount = spec.refractionAmount.toPx() * 0.5f,
                            chromaticAberration = false
                        )
                    }
                },
                highlight = { null },
                onDrawSurface = {
                    drawRect(tint, alpha = sharpAlpha)
                }
            )
        }

        // 圆形不加整圈描边：边界由 shape 的裁剪表达，再描一圈浅色边反而显脏。
        // 纯透明玻璃同理——描边会把「透明的珠子」框成一块有边界的色块。
        //
        // v2.56.0 · 双层 rim（厘米同款）。他们那条玻璃边是两个 `smoothstep`：
        // 外圈 1.4px 硬边 + 内圈 0.8px 指数衰减。单层描边读起来是「一条白线」（像贴纸），
        // 两层才有玻璃的厚度。内圈用**路径等比缩放**实现，不依赖圆角半径数值 ——
        // 任何 shape（stadium / 圆 / 圆角矩形）都能贴着边画一圈。
        return if (round || clear) m
        else m
            .border(1.4.dp, borderColor, shape)
            // v2.60.0：内圈路径挪进 drawWithCache。
            //
            // 原来这段每帧都在 `new Path` + `createOutline` + `Matrix.transform`：
            // 按压时（press 动画、跟手光斑）每帧重算，一屏四块玻璃就是每帧四次路径分配
            // 加四次 4×4 变换 —— 全是跟尺寸/形状有关、跟颜色无关的工作。
            // 现在只在尺寸或形状变化时算一次；颜色仍写在 onDrawWithContent 里，
            // 深浅色切换照样即时生效。
            .drawWithCache {
                val inset = 2.2.dp.toPx()
                val sx = 1f - 2f * inset / size.width
                val sy = 1f - 2f * inset / size.height
                val rimPath: Path? = if (sx <= 0.2f || sy <= 0.2f) {
                    null
                } else {
                    Path().apply {
                        addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
                    }.also { p ->
                        p.transform(
                            Matrix().apply {
                                this[0, 0] = sx
                                this[1, 1] = sy
                                this[0, 2] = size.width / 2f * (1f - sx)
                                this[1, 2] = size.height / 2f * (1f - sy)
                            }
                        )
                    }
                }
                val rimStroke = Stroke(width = 2.4.dp.toPx())
                onDrawWithContent {
                    drawContent()
                    if (rimPath != null) {
                        drawPath(
                            path = rimPath,
                            // 内圈故意很淡：它的作用是「有一点点光在玻璃里侧积住」，
                            // 浓度一上去就变成第二道描边，比单层更脏
                            color = Color.White.copy(alpha = if (dark) 0.06f else 0.22f),
                            style = rimStroke
                        )
                    }
                }
            }
    }

    // ---------------- 路径 2：仿制玻璃（弹窗 / 低版本） ----------------
    // 纯透明在仿制路径上没有模糊兜底，背后的内容会「清晰地」透出来（比不透明还难看），
    // 所以这里退成一层很淡的白（深色下很淡的黑），只保证「有个东西在」。
    val tintFill = when {
        clear -> if (dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.30f)
        // v2.54.0：accent（品牌色小控件）优先，其次是调用方给的「顶栏玻璃」透底色，
        // 都没有才回落到档位默认的 90% 白
        else -> accent ?: fallbackTint
            ?: if (dark) spec.tintFallbackDark else spec.tintFallbackLight
    }
    val highTop = Color.White.copy(alpha = spec.highlight)
    val sheenBottom = Color.White.copy(alpha = if (dark) 0.03f else 0.05f)
    val edgeTop = Color.White.copy(alpha = if (dark) 0.10f else 0.35f)
    val innerEdge = if (dark) spec.innerDark else spec.innerLight

    var m: Modifier = this
    // v2.11.3：圆形**不做** Modifier.shadow。它的圆形 outline 在部分机型上会被离散成
    // 多边形：既把加号裁成「八边形」，又在底栏右上角砸出一团灰黑投影。
    if (showShadow && !round) {
        m = m
            .shadow(spec.shadowFar, shape, clip = false)
            .shadow(spec.shadowNear, shape, clip = false)
    }
    // 圆形底色交给 drawCircle（下面），矩形/胶囊用 background
    if (!round) m = m.clip(shape).background(tintFill)

    m = m.drawWithContent {
        val w = 1.dp.toPx()
        if (round) {
            drawCircle(color = tintFill)
            // v2.11.3：圆形只用一条「从上到下」的渐变收尾，不再叠第二层径向柔光。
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
        // 厚度：上沿一条亮边 + 一圈内光亮线
        drawLine(edgeTop, Offset(w, w), Offset(size.width - w, w), strokeWidth = w)
        drawLine(
            innerEdge,
            Offset(w * 2f, w * 2f),
            Offset(size.width - w * 2f, w * 2f),
            strokeWidth = w * 0.6f
        )
        drawContent()
    }
    if (round) return m
    return m.border(1.dp, borderColor, shape)
}
