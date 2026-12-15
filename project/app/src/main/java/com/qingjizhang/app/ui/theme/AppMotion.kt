package com.qingjizhang.app.ui.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.IntSize

/**
 * 全局动效档位（v2.30.0）。
 *
 * 之前只有「减少动效」一个布尔开关，而且它只管全息卡的传感器倾斜 —— 关掉之后
 * 页面转场、按压回弹、展开收起该有的动画一个不少，对晕动症或者低端机用户等于没管。
 *
 * 现在统一成四档，所有自绘动画都从这里取时长：
 *
 * | 档位 | 含义 |
 * |---|---|
 * | [Off] | 全部瞬时完成（等于无障碍里的「移除动画」） |
 * | [Lite] | 只保留短促的 tween，去掉 spring 回弹与按压缩放 —— 低端机首选 |
 * | [Standard] | 默认档：弹簧但不夸张 |
 * | [Full] | 更弹一点，适合愿意看动效的人 |
 *
 * **落盘只存 ordinal**（`motion_level`），跟主题色一样：新档位只能加在末尾，
 * 否则老用户的设置会被解析成别的档。
 *
 * 玻璃不在这里管 —— 它有自己的 `glass_quality`（见 GlassPerf）。两者独立：
 * 有人要大动效但关玻璃，也有人要玻璃但不想要晃动的动画。
 */
enum class AppMotionLevel {
    Off,
    Lite,
    Standard,
    Full;

    val label: String
        get() = when (this) {
            Off -> "关闭"
            Lite -> "精简"
            Standard -> "标准"
            Full -> "完整"
        }

    val desc: String
        get() = when (this) {
            Off -> "所有动画瞬时完成，界面直接跳变"
            Lite -> "保留淡入淡出，去掉弹跳与按压缩放，低端机更稳"
            Standard -> "默认。按压有回弹，展开有弹簧"
            Full -> "动画更有弹性，观感更活泼"
        }
}

/**
 * 动效参数的唯一来源。
 *
 * 用法：`val motion = LocalAppMotion.current`，然后 `animateFloatAsState(..., motion.press())`。
 * **不要在调用点直接写 `spring(...)` / `tween(...)` 的字面量** —— 那样按档位降级就失效了。
 */
@Immutable
class AppMotion(val level: AppMotionLevel) {

    val enabled: Boolean get() = level != AppMotionLevel.Off

    /** 全息卡的传感器倾斜要不要跟手：关闭档不动，其余都动 */
    val sensorTilt: Boolean get() = enabled

    /** 按压缩放的目标值（1f = 不缩放）。[AppMotionLevel.Lite] 缩得更浅，避免小屏幕上跳 */
    val pressScale: Float
        get() = when (level) {
            AppMotionLevel.Off -> 1f
            AppMotionLevel.Lite -> 0.985f
            else -> 0.97f
        }

    /**
     * 自定义按压深度（如玻璃圆钮 0.94、胶囊内图标 0.88）的档位降级。
     *
     * 关闭档不缩放（返回 1f，避免直接跳小一下）；精简档只保留一半深度；标准 / 完整档保留原值。
     */
    fun pressScaleFor(standardScale: Float): Float = when (level) {
        AppMotionLevel.Off -> 1f
        AppMotionLevel.Lite -> 1f - (1f - standardScale) * 0.5f
        else -> standardScale
    }

    /** 页面转场时长（毫秒） */
    val pageIn: Int
        get() = when (level) {
            AppMotionLevel.Off -> 0
            AppMotionLevel.Lite -> 140
            AppMotionLevel.Standard -> 180
            AppMotionLevel.Full -> 220
        }

    val pageOut: Int
        get() = when (level) {
            AppMotionLevel.Off -> 0
            AppMotionLevel.Lite -> 90
            AppMotionLevel.Standard -> 110
            AppMotionLevel.Full -> 130
        }

    /** 按压进 / 出：按下去要快（跟手），弹回来慢一点（不生硬） */
    fun <T> press(): AnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 90)
        // v3.0.1：参数收进 [Spring1D]，数值与原实现一致
        AppMotionLevel.Standard -> Spring1D.spec(Spring1D.PRESS_STIFFNESS, Spring1D.PRESS_DAMPING)
        AppMotionLevel.Full -> spring(dampingRatio = 0.48f, stiffness = 220f)
    }

    /** 展开 / 收起：作用于 `animateContentSize`，取整尺寸 */
    fun expand(): FiniteAnimationSpec<IntSize> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 140)
        AppMotionLevel.Standard -> spring(dampingRatio = 0.85f, stiffness = 500f)
        AppMotionLevel.Full -> spring(dampingRatio = 0.72f, stiffness = 380f)
    }

    /**
     * 抽屉（v2.48.0）：账户详情页抽卡、折叠卡这类**高度**动画。
     *
     * 参数照厘米记账的 `AccountCardDrawer`：`spring(dampingRatio = 1.0f, stiffness = 340f)` ——
     * 临界阻尼、刚度 340。它「不快但很稳」，抽出来像一块有重量的板，
     * 而不是我们以前 `animateContentSize` 那种一抖就到位的小弹簧。
     */
    fun <T> drawer(): FiniteAnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 200)
        AppMotionLevel.Standard -> spring(dampingRatio = 1f, stiffness = 340f)
        AppMotionLevel.Full -> spring(dampingRatio = 0.88f, stiffness = 300f)
    }

    /**
     * 卡面页展卡（v2.91.0 建，v2.99.0 按 12-09 录屏重定）。
     *
     * 存根抽卡逐帧实测：约 **0.25s**、前 2 帧走完 88%、后 3 帧收尾 —— 强减速、几乎无过冲，
     * 是**临界阻尼**而不是 v2.92 那种 `spring(0.82, 360)` 的小过冲（那是 07 篇的推测值）。
     * 所以这里走 [stiffnessFor] 反解刚度：「250ms 收完」这句话直接写进代码。
     */
    fun <T> deckExpand(): FiniteAnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 200)
        else -> spring(dampingRatio = 1f, stiffness = stiffnessFor(250))
    }
    /**
     * 主题色整页圆形扩散（v2.99.0 · 09 台账 #9）。
     *
     * 只管「洞长到盖住全屏」这一段。圆半径是**线性**长出去的（这样从色点涌出来的速度感才均匀），
     * 但时间上要缓出 —— 起步快、收尾慢，否则最后那一大段贴边区域会在一帧里突然露完。
     *
     * 关闭档在这里返回 `snap()`，但调用方（[ThemeRevealHost]）会在动效关闭时**直接跳过抓帧**，
     * 所以实际上不会走到这条 —— 留着是为了语义完整。
     */
    fun themeReveal(): FiniteAnimationSpec<Float> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 380, easing = FastOutSlowInEasing)
        else -> tween(durationMillis = 560, easing = FastOutSlowInEasing)
    }

    /**
     * 左滑行吸附（v2.52.0）：账单列表左滑展开 / 收起的落位弹簧。
     *
     * 取「快而稳」：刚度高、接近临界阻尼 —— 松手后约 200ms 定住，**不回弹**。
     * 回弹会让按钮就位之后还在抖，跟手反而差。以前这里是 `tween(140)`，
     * 线性减速刹停，和厘米那种「啪地吸住」差一口气。
     */
    fun <T> settle(): FiniteAnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 160)
        AppMotionLevel.Standard -> Spring1D.spec(Spring1D.SETTLE_STIFFNESS, Spring1D.SETTLE_DAMPING)
        AppMotionLevel.Full -> spring(dampingRatio = 0.85f, stiffness = 800f)
    }

    /**
     * 日牌堆吸附（v2.88.0）：松手后落到最近的一天。
     *
     * 设计稿给的是 ζ0.85 / K420 —— 比 [settle] 软，允许**轻微过冲**：
     * 牌是「被拨正」而不是「被钉住」，回弹一点点才像有重量的纸。
     * 刻度尺和牌堆共用这一条，两个控件的手感必须一致。
     */
    fun <T> deck(): FiniteAnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 150)
        // v3.0.1：参数收进 [Spring1D]（ζ0.85 / K420 原值不变）
        AppMotionLevel.Standard -> Spring1D.spec(Spring1D.DECK_STIFFNESS, Spring1D.DECK_DAMPING)
        AppMotionLevel.Full -> Spring1D.spec(Spring1D.DECK_SOFT_STIFFNESS, Spring1D.DECK_SOFT_DAMPING)
    }

    /**
     * 全息卡姿态补间（v2.52.1）：传感器是**按采样点跳变**的（32ms 节流 + 0.2 低通），
     * 把采样值直接喂给画布，屏幕每秒只看到 31 次跳跃 —— 倾斜就是一段段台阶。
     * 这里在每帧之间补一下，让姿态在屏幕刷新率上连续。线性、够短：只抹平台阶，不拖手。
     */
    fun <T> tilt(): FiniteAnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 90, easing = LinearEasing)
        else -> tween(durationMillis = 48, easing = LinearEasing)
    }

    /**
     * 按压进度（v2.56.0）：厘米 `DampedDragAnimation.pressProgressAnimationSpec`
     * = `spring(ζ=1.0, K=1000)`。
     *
     * 为什么单独给一条而不是复用 [press]：这条是**唯一标量** —— 缩放、模糊、透镜半径、
     * 高光、边缘光全部由它线性插值（厘米 `n21.J(a, b, p)`）。所以它必须临界阻尼：
     * 一旦回弹，六个视觉量会一起抖，整块控件像果冻。
     *
     * [press] 仍然管「按压态回弹」（scale 有回弹才跟手），两者不是一回事。
     */
    fun <T> pressProgress(): AnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        // 精简档不留弹簧：按压进度直接线性到位，低端机上不额外跑物理
        AppMotionLevel.Lite -> tween(durationMillis = 90)
        else -> spring(dampingRatio = 1f, stiffness = 1000f)
    }

    /**
     * 位置平滑跟随（v2.56.0）：厘米按压光斑 / 滑块的指针位置用 `spring(ζ=0.5, K=300)`。
     *
     * 直接把手指标位画出来是「硬跟」—— 手指抖一下光斑就抖一下，高光像贴纸。
     * 过一层欠阻尼弹簧之后，光斑会微微滞后、抬手时略微过冲，才像一块有黏性的玻璃。
     */
    fun <T> track(): AnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 80)
        else -> spring(dampingRatio = 0.5f, stiffness = 300f)
    }

    /**
     * 弹层 / 浮层（v2.56.0）：**按「收敛时长」反解刚度**。
     *
     * 厘米 `AppModalSheetKt` 的写法是 `K = (4.744 / t)²`、`ζ = 1` ——
     * 4.744 是临界阻尼下 99% 沉降时间常数（`t ≈ 4.744/ω`，`ω = √K`）。
     * 好处是「我要它 300ms 收完」这句话可以直接写进代码，不用反复试 spring 参数。
     *
     * 关闭档 0ms，精简档封顶 220ms（厘米自己的「精简」档也是 220）。
     */
    fun <T> sheet(millis: Int): FiniteAnimationSpec<T> {
        val target = when (level) {
            AppMotionLevel.Off -> 0
            AppMotionLevel.Lite -> millis.coerceAtMost(220)
            else -> millis
        }
        return if (target <= 0) snap() else spring(dampingRatio = 1f, stiffness = stiffnessFor(target))
    }

    /**
     * 浮层 / 菜单**入场**（v3.0.1-beta3）：走手工关键帧轨道，不是弹簧。
     *
     * 弹簧只有「阻尼比 + 刚度」两个旋钮，做不出「起步先回抽一下 → 中段冲过 3% → 尾部停住」
     * 这种有剧本的曲线。厘米的菜单就是照 27 个关键帧演的（02 §6.3），这里用导出的锚点重建。
     *
     * 注意它和 [sheet] 的分工：`sheet()` 是「按收敛时长反解刚度」的弹簧，管**高度/尺寸**动画；
     * `menuIn()` 管**浮层的出场**（缩放 + 透明度）。两者形状不一样，别互相替代。
     */
    fun <T> menuIn(
        /**
         * 时长覆盖。轨道本身是 450ms（厘米全屏菜单的时长），
         * 居中对话框用它读起来「慢半拍」，传 320 就是把同一条曲线压短。
         */
        durationMs: Int = MotionTracks.MenuOpen.durationMs.toInt()
    ): FiniteAnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        // 精简档不演剧本：短 tween，省一次逐帧采样
        AppMotionLevel.Lite -> tween(durationMillis = 180)
        else -> tween(
            durationMillis = durationMs,
            easing = MotionTracks.MenuOpen.asEasing()
        )
    }

    /**
     * 底栏 / 分段条拖动松手后的珠子吸附（ζ0.78 / K400）。
     *
     * 点击滑行由 [quick] 管；这条只管松手回弹，确保关闭档瞬时就位、精简档不跑弹簧。
     */
    fun <T> tabSettle(): FiniteAnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 160)
        else -> spring(dampingRatio = 0.78f, stiffness = 400f)
    }

    /**
     * 锚点菜单两体弹簧（背板 / 内容）的档位降级。
     *
     * 关闭档瞬时完成；精简档不跑弹簧，改为 [liteMillis] 的短 tween；标准 / 完整档保留调用方
     * 传入的两体参数（见 `MenuMotion`）。
     */
    fun <T> menuBody(
        springSpec: FiniteAnimationSpec<T>,
        liteMillis: Int
    ): FiniteAnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = liteMillis)
        else -> springSpec
    }

    /**
     * 选中珠 / 胶囊被拖动时的横向拉长。只在拖动中生效，松手目标回 1；
     * 关闭档瞬时归位、精简档用短 tween。
     */
    fun <T> dragStretch(): FiniteAnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 140)
        else -> spring(dampingRatio = 0.7f, stiffness = 900f)
    }

    /** 浮层 / 菜单**退场**（400ms）：250ms 落到 0，余下的时间是留给调用方撤遮罩的余量 */
    fun <T> menuOut(): FiniteAnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 140)
        else -> tween(
            durationMillis = MotionTracks.MenuClose.durationMs.toInt(),
            easing = MotionTracks.MenuClose.asEasing()
        )
    }

    fun <T> roll(): AnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 320)
        else -> tween(durationMillis = 1000, easing = RollEasing)
    }

    /** 图标旋转（折叠箭头、展开三角）：跟手快、收尾弹一下 */
    fun <T> rotate(): AnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = 120)
        AppMotionLevel.Standard -> spring(dampingRatio = 0.7f, stiffness = 520f)
        AppMotionLevel.Full -> spring(dampingRatio = 0.58f, stiffness = 460f)
    }

    /**
     * 通用的「短动画」。图标旋转、数值滚动这类不需要弹簧的地方用它。
     * 关闭档返回 `snap()`，精简档压到 160ms 以内；[easing] 缺省与 Compose `tween` 一致。
     */
    fun <T> quick(
        millis: Int = 220,
        easing: Easing = FastOutSlowInEasing
    ): AnimationSpec<T> = when (level) {
        AppMotionLevel.Off -> snap()
        AppMotionLevel.Lite -> tween(durationMillis = millis.coerceAtMost(160), easing = easing)
        else -> tween(durationMillis = millis, easing = easing)
    }

    override fun equals(other: Any?): Boolean = other is AppMotion && other.level == level

    override fun hashCode(): Int = level.hashCode()
}

/** 总览卡金额滚动的旧版缓冲曲线：末段略微超过终点后回落。 */
private val RollEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

/**
 * 由「收敛时长（ms）」反解临界阻尼弹簧刚度（v2.56.0）。
 *
 * 临界阻尼下 99% 沉降时间 `t ≈ 4.744 / ω`，而 Compose 的 `ω = √stiffness`，
 * 所以 `stiffness = (4.744 / t)²`。4.744 是厘米 `AppModalSheetKt` 里的常数。
 *
 * 夹在 `[20, 12000]`：60ms 以下刚度会飙到几万（弹簧退化成 snap），
 * 1.2s 以上刚度只剩个位数（像在糖浆里移动）。
 */
internal fun stiffnessFor(millis: Int): Float {
    val seconds = millis.coerceAtLeast(60) / 1000f
    val omega = 4.744f / seconds
    return (omega * omega).coerceIn(20f, 12000f)
}

/** 默认标准档。设置页改了之后由 AppRoot 用 `CompositionLocalProvider` 下发 */
val LocalAppMotion = staticCompositionLocalOf { AppMotion(AppMotionLevel.Standard) }

/** 从落盘的 ordinal 还原，越界一律回标准档 */
internal fun motionLevelOf(ordinal: Int): AppMotionLevel =
    AppMotionLevel.entries.getOrElse(ordinal) { AppMotionLevel.Standard }

/**
 * 老用户迁移：以前只有一个 `reduce_effects` 布尔。
 * 没写过 `motion_level` 时按它反推并落盘，否则升级之后所有人的动效都变回标准档。
 */
internal fun resolveMotionLevel(ordinal: Int?, legacyReduce: Boolean): AppMotionLevel = when {
    ordinal != null -> motionLevelOf(ordinal)
    legacyReduce -> AppMotionLevel.Off
    else -> AppMotionLevel.Standard
}
