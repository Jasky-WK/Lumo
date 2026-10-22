package com.qingjizhang.app.ui.theme

import com.qingjizhang.app.ui.theme.TypeScale
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

// ---------------- 主题色 / 深浅模式（N11） ----------------

/**
 * 主题色的两组风格（设置页按此分栏）。
 */
enum class ThemeGroup(val label: String) {
    BUSINESS("沉稳"),
    BRIGHT("多巴胺")
}

/**
 * 主题色：只换主色，收入 / 支出等语义色、图表调色板都不变。
 *
 * v2.12.0：从 3 色扩到 10 色，色值直接写在枚举里，派生逻辑（[colorsFor]）按亮度自适应。
 * - 沉稳固（商务）：墨蓝 / 石墨 / 棕 / 橄榄 —— 饱和度低，适合长期看不累；
 * - 多巴胺（活泼）：蓝 / 绿 / 青 / 紫 / 粉 / 橙 —— 饱和度高，靠近图表色系。
 *
 * ⚠️ [WHITE] 是历史遗留的枚举名（旧版本设置里存的就是这个字符串），
 * 现在显示为「石墨」，不要改名，否则老用户的主题选择会丢。
 */
enum class ThemeColor(val label: String, val accentArgb: Long, val group: ThemeGroup) {
    BLUE("蓝", 0xFF4C7DF0, ThemeGroup.BRIGHT),
    GREEN("绿", 0xFF2E9E6B, ThemeGroup.BRIGHT),
    TEAL("青", 0xFF1F9E96, ThemeGroup.BRIGHT),
    PURPLE("紫", 0xFF7B6BE0, ThemeGroup.BRIGHT),
    PINK("粉", 0xFFE0578A, ThemeGroup.BRIGHT),
    ORANGE("橙", 0xFFDE8A34, ThemeGroup.BRIGHT),
    NAVY("墨蓝", 0xFF33507A, ThemeGroup.BUSINESS),
    WHITE("石墨", 0xFF5A6472, ThemeGroup.BUSINESS),
    BROWN("棕", 0xFF8C6A52, ThemeGroup.BUSINESS),
    OLIVE("橄榄", 0xFF6B7A45, ThemeGroup.BUSINESS)
}

/** 深浅模式 */
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色")
}

// ---------------- 不随主题变化的强调色（图表 / 分类 / 账户徽标共用） ----------------

val Expense = Color(0xFFE87461)
val Income = Color(0xFF2E9E6B)

val Amber = Color(0xFFFFB547)
val Teal = Color(0xFF3EC5A8)
val Purple = Color(0xFF9B8CFF)
val Sky = Color(0xFF6EC1E4)
val Pink = Color(0xFFF0709B)
val Orange = Color(0xFFF2A24B)

/** 固定品牌蓝（分类 / 账户徽标在非 Composable 场景下使用） */
val BrandBlue = Color(0xFF4C7DF0)

/** 固定中性灰（同上） */
val NeutralGray = Color(0xFF8A93A5)

/** 分类/图表的调色板 */
val Palette = listOf(
    Expense, Sky, Amber, Teal, Purple, Pink, Orange, Color(0xFF9AA5B8)
)

/** 支付宝 / 微信品牌色（不随主题变化） */
val AlipayBlue = Color(0xFF1677FF)
val WeChatGreen = Color(0xFF07C160)

// ---------------- 语义色表 ----------------

@Immutable
data class AppColors(
    val isDark: Boolean,
    val primary: Color,
    /** 主色底上的前景色：浅色下白字，深色下深墨字（深色主色偏亮，白字对比度不够） */
    val onPrimary: Color,
    val primaryLight: Color,
    val primaryLighter: Color,
    val primaryBg: Color,
    /** 主色的深色版，用在浅底提示条的文字/图标上 */
    val primaryDeep: Color,
    val bg: Color,
    val card: Color,
    val ink: Color,
    val sub: Color,
    val sub2: Color,
    val line: Color,
    /** 输入框 / 次级分段底色 */
    val field: Color,
    /** 更浅一档的填充块底色 */
    val fieldAlt: Color,
    /** 右侧箭头、空态图标 */
    val chevron: Color,
    /** 占位灰字 */
    val muted: Color,
    /** 分组标题灰 */
    val muted2: Color,
    /** 开关未打开时的轨道 */
    val track: Color,
    val warnBg: Color,
    val warnFg: Color,
    val warnIcon: Color,
    val hero: List<Color>,
    val splash: List<Color>
)

private fun accentOf(c: ThemeColor): Color = Color(c.accentArgb)

/**
 * 主色上的前景色（按钮文字 / 图标）。
 *
 * v2.12.0：以前硬编码白色，浅色主题（橙、粉）上白字根本看不清。
 * 现在按主色的相对亮度自动选深色或白色——扩多少主题色都不会翻车。
 */
private fun onAccentOf(accent: Color): Color =
    // 0.30 是实测出来的分界：亮度高于它的主色（深色模式的提亮版、橙）配深字更清楚，
    // 低于它的（品牌蓝、绿、紫）配白字。原来写 0.42 会让「深色模式下的蓝」白字只有 2.7:1。
    if (accent.luminance() > 0.30f) Color(0xFF10161E) else Color.White

/**
 * 净资产卡（hero）的渐变。
 *
 * 卡上压着白色大数字，所以渐变必须够深。按主色亮度决定压暗幅度：
 * 深色主色几乎不用压，浅色主色（橙）要压 34% 才够。
 */
private fun heroOf(accent: Color): List<Color> {
    val l = accent.luminance()
    val top = when {
        l > 0.45f -> 0.34f
        l > 0.25f -> 0.16f
        else -> 0.02f
    }
    val bottom = (top + 0.16f).coerceAtMost(0.62f)
    return listOf(lerp(accent, Color.Black, top), lerp(accent, Color.Black, bottom))
}

internal fun colorsFor(mode: ThemeMode, theme: ThemeColor, systemDark: Boolean): AppColors {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val accent = accentOf(theme)
    return if (dark) {
        val primary = lerp(accent, Color.White, 0.22f)
        AppColors(
            isDark = true,
            primary = primary,
            onPrimary = onAccentOf(primary),
            primaryLight = lerp(accent, Color.White, 0.32f),
            primaryLighter = lerp(accent, Color.White, 0.45f),
            primaryBg = lerp(accent, Color(0xFF0F1319), 0.78f),
            primaryDeep = lerp(accent, Color.White, 0.42f),
            bg = Color(0xFF0F1319),
            card = Color(0xFF1A2028),
            ink = Color(0xFFE9EEF6),
            sub = Color(0xFF8B94A6),
            sub2 = Color(0xFFAEB7C6),
            line = Color(0xFF262E39),
            field = Color(0xFF212933),
            fieldAlt = Color(0xFF1F272F),
            chevron = Color(0xFF525C6D),
            muted = Color(0xFF5C6675),
            muted2 = Color(0xFF6E7889),
            track = Color(0xFF333C4A),
            warnBg = Color(0xFF33291A),
            warnFg = Color(0xFFE5B25F),
            warnIcon = Color(0xFFEFAE4E),
            hero = listOf(lerp(accent, Color.Black, 0.48f), lerp(accent, Color.Black, 0.26f)),
            splash = listOf(lerp(accent, Color.Black, 0.16f), lerp(accent, Color.Black, 0.26f), lerp(accent, Color.Black, 0.38f))
        )
    } else {
        AppColors(
            isDark = false,
            primary = accent,
            onPrimary = onAccentOf(accent),
            primaryLight = lerp(accent, Color.White, 0.12f),
            primaryLighter = lerp(accent, Color.White, 0.3f),
            primaryBg = lerp(accent, Color.White, 0.88f),
            primaryDeep = lerp(accent, Color.Black, 0.18f),
            bg = Color(0xFFF4F6FB),
            card = Color(0xFFFFFFFF),
            ink = Color(0xFF1B2430),
            sub = NeutralGray,
            sub2 = Color(0xFF5C6577),
            line = Color(0xFFEDF1F8),
            field = Color(0xFFF2F5FB),
            fieldAlt = Color(0xFFF6F8FD),
            chevron = Color(0xFFC6CEDC),
            muted = Color(0xFFB4BDCC),
            muted2 = Color(0xFFA6B0C3),
            track = Color(0xFFE2E8F3),
            warnBg = Color(0xFFFFF7E8),
            warnFg = Color(0xFFA9722A),
            warnIcon = Color(0xFFF09B2E),
            hero = heroOf(accent),
            splash = listOf(lerp(accent, Color.Black, 0.16f), lerp(accent, Color.Black, 0.26f), lerp(accent, Color.Black, 0.38f))
        )
    }
}

val LocalAppColors = staticCompositionLocalOf {
    colorsFor(ThemeMode.LIGHT, ThemeColor.BLUE, false)
}

/** 需要整体取用时用它（例如自定义绘制） */
val colors: AppColors
    @Composable @ReadOnlyComposable get() = LocalAppColors.current

// ---------------- 语义色（旧的变量名保持不变，改为可组合读取） ----------------

val Primary: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.primary
val OnPrimary: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.onPrimary
val PrimaryLight: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.primaryLight
val PrimaryLighter: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.primaryLighter
val PrimaryBg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.primaryBg
val PrimaryDeep: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.primaryDeep

val Bg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.bg
val CardWhite: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.card
val Ink: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.ink
val Sub: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.sub
val Sub2: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.sub2
val Line: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.line

val FieldBg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.field
val FieldBgAlt: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.fieldAlt
val Chevron: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.chevron
val Muted: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.muted
val Muted2: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.muted2
val Track: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.track
val WarnBg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.warnBg
val WarnFg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.warnFg
val WarnIcon: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.warnIcon

val IsDarkTheme: Boolean @Composable @ReadOnlyComposable get() = LocalAppColors.current.isDark

/** 结余卡渐变 */
val HeroGradient: Brush
    @Composable @ReadOnlyComposable get() = Brush.linearGradient(LocalAppColors.current.hero)

/** 启动屏渐变（与 app 图标底同色系，白字对比度 ≥ 4.5:1） */
val SplashGradient: Brush
    @Composable @ReadOnlyComposable get() = Brush.linearGradient(LocalAppColors.current.splash)

private val appTypography = Typography().let { t ->
    t.copy(
        titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = TypeScale.large),
        titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = TypeScale.title),
        bodyLarge = TextStyle(fontSize = TypeScale.title),
        bodyMedium = TextStyle(fontSize = TypeScale.body),
        bodySmall = TextStyle(fontSize = TypeScale.sub)
    )
}

@Composable
fun BookkeepingTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themeColor: ThemeColor = ThemeColor.BLUE,
    content: @Composable () -> Unit
) {
    val c = colorsFor(themeMode, themeColor, isSystemInDarkTheme())
    // 状态栏 / 导航栏图标颜色跟随 App 内的深浅模式（不只是系统深浅）：
    // MainActivity 用了 enableEdgeToEdge()，只在 xml 里写 windowLightStatusBar 的话，
    // 「系统浅色 + App 选深色」时会出现深底配深图标看不见。这里统一由 Compose 侧覆盖。
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !c.isDark
            controller.isAppearanceLightNavigationBars = !c.isDark
        }
    }
    val scheme = if (c.isDark) {
        darkColorScheme(
            primary = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = c.primaryBg,
            onPrimaryContainer = c.primary,
            secondary = Teal,
            background = c.bg,
            onBackground = c.ink,
            surface = c.card,
            onSurface = c.ink,
            surfaceVariant = c.line,
            onSurfaceVariant = c.sub2,
            error = Expense
        )
    } else {
        lightColorScheme(
            primary = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = c.primaryBg,
            onPrimaryContainer = c.primary,
            secondary = Teal,
            background = c.bg,
            onBackground = c.ink,
            surface = c.card,
            onSurface = c.ink,
            surfaceVariant = c.line,
            onSurfaceVariant = c.sub2,
            error = Expense
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalAppColors provides c) {
        MaterialTheme(
            colorScheme = scheme,
            typography = appTypography,
            content = content
        )
    }
}

/** 从 Compose 的 view.context 一路往外找 Activity（实际拿到的常是 ContextWrapper 包装过的） */
private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
