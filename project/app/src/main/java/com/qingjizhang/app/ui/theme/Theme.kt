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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

// ---------------- 主题色 / 深浅模式（N11） ----------------

/**
 * 主题色：只换主色，收入 / 支出等语义色不变。
 *
 * **顺序不要动**（v2.17.0 起）：`theme_color` 存的是枚举序数，插在中间会让老用户的
 * 「白」变成别的颜色。新增一律往后加，设置页的展示顺序由 [ThemeColor.displayOrder] 决定。
 */
enum class ThemeColor(val label: String) {
    BLUE("蓝"), GREEN("绿"), WHITE("白"),
    /** 明黄（对齐鲨鱼记账的主色）：亮度高，所有压在它上面的前景都要换深墨 */
    YELLOW("黄"),

    /**
     * v2.75.0 · 新拟态（Neumorphism）。
     *
     * 它不是「换一个主色」，而是一整套材质：底色与卡片同色，靠**双侧柔和光影**区分层级
     * （凸起 / 内凹），所以 [AppColors.neumorph] 为 true 时：
     * - `bg == card`，`field` 比底色略深（承担内凹槽）；
     * - `line` 压到几乎看不见，分隔靠光影而不是线；
     * - `hero` 从深色渐变改为同底色浅渐变，`onHero` 必须换成墨色（否则白字不可读）。
     *
     * 必须追加在末尾：`theme_color` 存的是枚举序数。
     */
    NEUMORPH("拟态"),

    /**
     * v2.80.0 · 黑白灰极简。
     *
     * 近无彩：墨色由深到浅建立层级，**只有一个强调色系**（深墨 [Color] 0xFF2D3542）。
     * 卡片为纯白 + 细线 + 极淡投影，和「白」主题的区别是：底偏冷灰、主色是墨而不是蓝灰、
     * 结余卡是白底墨字（不再是品牌色渐变）。
     */
    MONO("黑白灰"),

    /**
     * v2.80.0 · 莫兰迪温润。
     *
     * 米白暖灰底 + 唯一灰绿强调（0xFF6B7F70）。所有颜色都掺灰、低饱和，
     * 温度来自色相而不是饱和度；图表 / 热力图一律用这个绿的明度阶梯，不再多色并置。
     */
    MORANDI("莫兰迪");

    companion object {
        /** 设置页色点的展示顺序（与存储顺序无关） */
        val displayOrder = listOf(BLUE, GREEN, YELLOW, WHITE, MONO, MORANDI, NEUMORPH)
    }
}

/** 深浅模式 */
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色")
}

// ---------------- 不随主题变化的强调色（图表 / 分类 / 账户徽标共用） ----------------

/**
 * 色弱友好开关（v2.49.0 · 总清单 §8.11）。
 *
 * 为什么做成全局开关而不是在每处判断：收支色贯穿全站 140 多处，
 * 逐个传参既改不完也守不住（新增一处忘了传就回来一个红绿小坑）。
 * 这里用一个读即生效的全局标记，[Expense] / [Income] 在**取值那一刻**决定颜色，
 * 因此切开关时所有正在显示的地方会跟着重组。
 *
 * 只在 App 主线程写（设置页开关 → `AppViewModel.setColorBlind`），读发生在组合阶段。
 */
object ColorAccessibility {
    var colorBlind by mutableStateOf(false)

    /** 从 prefs 恢复（AppViewModel 初始化时调一次） */
    fun restore(enabled: Boolean) { colorBlind = enabled }
}

/** 默认：珊瑚红 / 松绿。好看，但红绿色盲（约 8% 男性）会把两者看成同一个灰黄 */
private val ExpenseDefault = Color(0xFFE87461)
private val IncomeDefault = Color(0xFF2E9E6B)

/** 色弱备用对：Okabe-Ito 调的「朱橙 / 深蓝」，红绿型、蓝黄型色盲都能分开 */
private val ExpenseCvd = Color(0xFFD55E00)
private val IncomeCvd = Color(0xFF0072B2)

val Expense: Color
    get() = if (ColorAccessibility.colorBlind) ExpenseCvd else ExpenseDefault

val Income: Color
    get() = if (ColorAccessibility.colorBlind) IncomeCvd else IncomeDefault

val Amber = Color(0xFFFFB547)
val Teal = Color(0xFF3EC5A8)
val Purple = Color(0xFF9B8CFF)
val Sky = Color(0xFF6EC1E4)
val Pink = Color(0xFFF0709B)
val Orange = Color(0xFFF2A24B)

/** 固定品牌蓝（分类 / 账户徽标在非 Composable 场景下使用） */
val BrandBlue = Color(0xFF4C7DF0)

/**
 * 明黄主题色（对齐鲨鱼记账）。
 *
 * 它和另外三色有个本质差别：相对亮度 0.63，白字压在上面只有 1.7:1，完全不可读。
 * 所以凡是用它的地方（按钮、顶栏、选中态、色点勾）前景都要走 `onPrimary` 的深墨，
 * 结余卡也要走 `onHero`。判断统一交给 [accentIsBright]，不要在各处手写颜色。
 */
val BrandYellow = Color(0xFFFFC72C)

/** 明黄系主色上的深墨前景（不用纯黑，带一点暖调，压在黄上不发灰） */
val InkOnYellow = Color(0xFF241B04)

/** 主色亮度超过这个值就认为「白字不可读」，前景改深墨 */
private fun accentIsBright(c: Color): Boolean = c.luminance() > 0.5f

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
    /**
     * 白底上可直接读的主色文字（底栏选中项、小号文字链接）。
     * 蓝绿白 = 原色压黑 32%；明黄要压 62% 才够 4.5:1
     */
    val primaryText: Color,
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
    /** 结余卡（hero 渐变）上的文字色：深色主题下恒为白，明黄浅色下是深墨 */
    val onHero: Color,
    val splash: List<Color>,
    /**
     * v2.75.0：是否「新拟态」材质（[ThemeColor.NEUMORPH]）。
     *
     * 所有「怎么画」的分支都读这一个标记，不要在别处再拿 `themeColor == NEUMORPH` 判断 ——
     * 设置页之外的页面拿不到主题色枚举，只有颜色令牌可用。
     */
    val neumorph: Boolean = false
)

private fun accentOf(c: ThemeColor): Color = when (c) {
    ThemeColor.BLUE -> BrandBlue
    ThemeColor.GREEN -> Income
    ThemeColor.WHITE -> Color(0xFF5A6472)
    ThemeColor.YELLOW -> BrandYellow
    // 新拟态仍需要一个主色（按钮、选中态、图表）；用蓝灰，压在浅底上不抢戏
    ThemeColor.NEUMORPH -> Color(0xFF5A6B82)
    // 黑白灰：深墨即是强调色，全站只有这一种「彩色」（其实是无彩）
    ThemeColor.MONO -> Color(0xFF2D3542)
    // 莫兰迪：灰绿
    ThemeColor.MORANDI -> Color(0xFF6B7F70)
}

/**
 * v2.75.0 · 新拟态色板。
 *
 * 和另外四套的**本质区别**：卡片不再靠「白底 + 投影」从背景里浮出来，而是**与底色完全一致**
 * （`card == bg`），层级全靠 [com.qingjizhang.app.ui.theme.neuRaised] /
 * [com.qingjizhang.app.ui.theme.neuSunken] 画的双侧光影。所以这里：
 *
 * 1. `line` 压到 0.03~0.05 的可见度 —— 还有实线的话，光影就白做了；
 * 2. `field` 比底色**深**一档，承担内凹槽（分段条、输入框、键盘底）；
 * 3. `hero` 从品牌深渐变改成同底色极浅渐变，`onHero` 随之换成墨色。
 */
private fun neumorphColors(dark: Boolean, accent: Color): AppColors {
    if (dark) {
        val primary = lerp(accent, Color.White, 0.26f)
        return AppColors(
            isDark = true,
            primary = primary,
            onPrimary = Color(0xFF10161E),
            primaryLight = lerp(accent, Color.White, 0.34f),
            primaryLighter = lerp(accent, Color.White, 0.46f),
            primaryBg = lerp(accent, Color(0xFF0F1319), 0.74f),
            primaryDeep = lerp(accent, Color.White, 0.44f),
            primaryText = lerp(accent, Color.White, 0.40f),
            // 底色与卡片同色：深色下用带一点蓝的炭灰，纯黑会让光影发脏
            bg = Color(0xFF222936),
            card = Color(0xFF222936),
            ink = Color(0xFFE6EBF2),
            sub = Color(0xFFA0ADBE),
            sub2 = Color(0xFFB6C2D2),
            line = Color(0xFF2B3340),
            // 内凹槽：比底色更深（深色主题里「凹下去」= 更暗）
            field = Color(0xFF1B212C),
            fieldAlt = Color(0xFF1E2430),
            chevron = Color(0xFF6A7789),
            muted = Color(0xFF6F7D90),
            muted2 = Color(0xFF7C8A9C),
            track = Color(0xFF2D3644),
            warnBg = Color(0xFF33291A),
            warnFg = Color(0xFFE5B25F),
            warnIcon = Color(0xFFEFAE4E),
            hero = listOf(Color(0xFF2D3543), Color(0xFF262D3A)),
            onHero = Color(0xFFE6ECF7),
            splash = listOf(lerp(accent, Color.Black, 0.16f), lerp(accent, Color.Black, 0.26f), lerp(accent, Color.Black, 0.38f)),
            neumorph = true
        )
    }
    return AppColors(
        isDark = false,
        primary = accent,
        onPrimary = Color.White,
        primaryLight = lerp(accent, Color.White, 0.14f),
        primaryLighter = lerp(accent, Color.White, 0.32f),
        primaryBg = lerp(accent, Color.White, 0.86f),
        primaryDeep = lerp(accent, Color.Black, 0.2f),
        primaryText = lerp(accent, Color.Black, 0.34f),
        // ⚠️ 与 card 必须完全相等，否则卡片会重新「白」出来，光影立刻失效
        bg = Color(0xFFEEF1F5),
        card = Color(0xFFEEF1F5),
        ink = Color(0xFF212A36),
        sub = Color(0xFF5B6879),
        sub2 = Color(0xFF4E5B6E),
        line = Color(0xFFE7ECF2),
        field = Color(0xFFE4EAF1),
        fieldAlt = Color(0xFFE8EDF3),
        chevron = Color(0xFFA6B2C2),
        muted = Color(0xFF9AA6B6),
        muted2 = Color(0xFF8C99AA),
        track = Color(0xFFDDE4EE),
        warnBg = Color(0xFFFCF3E2),
        warnFg = Color(0xFFA9722A),
        warnIcon = Color(0xFFF09B2E),
        hero = listOf(lerp(accent, Color(0xFFEEF1F5), 0.88f), Color(0xFFEEF1F5)),
        onHero = Color(0xFF212A36),
        splash = listOf(lerp(accent, Color.Black, 0.16f), lerp(accent, Color.Black, 0.26f), lerp(accent, Color.Black, 0.38f)),
        neumorph = true
    )
}

/**
 * v2.80.0 · 黑白灰极简色板。
 *
 * 只靠灰阶建立层级：`ink` 近黑、`sub` 中灰、`muted` 浅灰；强调色是深墨本身（无彩）。
 * 结余卡是白底墨字 —— 和另外几套「品牌色渐变 + 白字」不同，这一套的焦点只在金额数字上。
 */
private fun monoColors(dark: Boolean): AppColors {
    if (dark) {
        return AppColors(
            isDark = true,
            primary = Color(0xFFB8C1CF),
            onPrimary = Color(0xFF15181D),
            primaryLight = Color(0xFFCDD5E1),
            primaryLighter = Color(0xFFDDE3EC),
            primaryBg = Color(0xFF2A313D),
            primaryDeep = Color(0xFFD7DEEA),
            primaryText = Color(0xFFC3CBD8),
            bg = Color(0xFF15181D),
            card = Color(0xFF1E2229),
            ink = Color(0xFFEEF0F4),
            sub = Color(0xFF9FA8B5),
            sub2 = Color(0xFFB7BFCA),
            line = Color(0xFF2A2F38),
            field = Color(0xFF1A1E24),
            fieldAlt = Color(0xFF1C2128),
            chevron = Color(0xFF5B6472),
            muted = Color(0xFF6D7683),
            muted2 = Color(0xFF7C8492),
            track = Color(0xFF2C323B),
            warnBg = Color(0xFF2A2519),
            warnFg = Color(0xFFD9B26A),
            warnIcon = Color(0xFFE0B968),
            hero = listOf(Color(0xFF1E2229), Color(0xFF171B21)),
            onHero = Color(0xFFEEF0F4),
            splash = listOf(Color(0xFFB8C1CF), Color(0xFF8A95A4), Color(0xFF5A6472))
        )
    }
    return AppColors(
        isDark = false,
        primary = Color(0xFF2D3542),
        onPrimary = Color.White,
        primaryLight = Color(0xFF48525F),
        primaryLighter = Color(0xFF6C7787),
        primaryBg = Color(0xFFEDF0F4),
        primaryDeep = Color(0xFF1B2029),
        primaryText = Color(0xFF2D3542),
        bg = Color(0xFFF6F7F9),
        card = Color(0xFFFFFFFF),
        ink = Color(0xFF1B2029),
        sub = Color(0xFF5F6875),
        sub2 = Color(0xFF4C5563),
        line = Color(0xFFE8EAEE),
        field = Color(0xFFF5F6F8),
        fieldAlt = Color(0xFFF1F3F6),
        chevron = Color(0xFFC2C8D1),
        muted = Color(0xFF98A0AB),
        muted2 = Color(0xFF8A929E),
        track = Color(0xFFE6E9EE),
        warnBg = Color(0xFFFAF5EA),
        warnFg = Color(0xFF8A6A2A),
        warnIcon = Color(0xFFC79A3E),
        hero = listOf(Color(0xFFFFFFFF), Color(0xFFF7F8FA)),
        onHero = Color(0xFF1B2029),
        splash = listOf(Color(0xFF2D3542), Color(0xFF1B2029), Color(0xFF11151B))
    )
}

/** v2.80.0 · 莫兰迪温润色板：米白暖灰底 + 唯一灰绿强调，所有色相都掺灰 */
private fun morandiColors(dark: Boolean): AppColors {
    if (dark) {
        return AppColors(
            isDark = true,
            primary = Color(0xFF9DB69F),
            onPrimary = Color(0xFF20241F),
            primaryLight = Color(0xFFB5C9B6),
            primaryLighter = Color(0xFFCBD9CB),
            primaryBg = Color(0xFF354034),
            primaryDeep = Color(0xFFC3D2C4),
            primaryText = Color(0xFFAEC1AF),
            bg = Color(0xFF20241F),
            card = Color(0xFF292E28),
            ink = Color(0xFFF2F4ED),
            sub = Color(0xFFA8B2A6),
            sub2 = Color(0xFFC0C8BE),
            line = Color(0xFF363D34),
            field = Color(0xFF242922),
            fieldAlt = Color(0xFF272C26),
            chevron = Color(0xFF6E7A6C),
            muted = Color(0xFF798476),
            muted2 = Color(0xFF88927F),
            track = Color(0xFF393F36),
            warnBg = Color(0xFF2E2A1D),
            warnFg = Color(0xFFD3B87E),
            warnIcon = Color(0xFFD8BE84),
            hero = listOf(Color(0xFF292E28), Color(0xFF222720)),
            onHero = Color(0xFFF2F4ED),
            splash = listOf(Color(0xFF9DB69F), Color(0xFF6F8672), Color(0xFF3C4A3E))
        )
    }
    return AppColors(
        isDark = false,
        primary = Color(0xFF6B7F70),
        onPrimary = Color.White,
        primaryLight = Color(0xFF829383),
        primaryLighter = Color(0xFFA3B0A1),
        primaryBg = Color(0xFFE7ECE6),
        primaryDeep = Color(0xFF4C6354),
        primaryText = Color(0xFF4F6656),
        bg = Color(0xFFF4F1EC),
        card = Color(0xFFFBFAF7),
        ink = Color(0xFF272D28),
        sub = Color(0xFF626D65),
        sub2 = Color(0xFF4B564E),
        line = Color(0xFFE4DED4),
        field = Color(0xFFF7F4EE),
        fieldAlt = Color(0xFFF1EDE5),
        chevron = Color(0xFFC6C0B4),
        muted = Color(0xFFA3ACA4),
        muted2 = Color(0xFF96A096),
        track = Color(0xFFE3DED4),
        warnBg = Color(0xFFF8F1E2),
        warnFg = Color(0xFF8A6C36),
        warnIcon = Color(0xFFC09A55),
        hero = listOf(Color(0xFFFBFAF7), Color(0xFFF2EFE7)),
        onHero = Color(0xFF272D28),
        splash = listOf(Color(0xFF6B7F70), Color(0xFF4C6354), Color(0xFF333A35))
    )
}

private fun colorsFor(mode: ThemeMode, theme: ThemeColor, systemDark: Boolean): AppColors {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val accent = accentOf(theme)
    if (theme == ThemeColor.NEUMORPH) return neumorphColors(dark, accent)
    // v2.80.0：黑白灰 / 莫兰迪有专属色板（白底墨字 / 米白灰绿），不走「品牌色渐变」那套
    if (theme == ThemeColor.MONO) return monoColors(dark)
    if (theme == ThemeColor.MORANDI) return morandiColors(dark)
    // 明黄这类高亮度主色：白字压上去只有 1.7:1，前景统一换深墨、深版再多压一档
    val bright = accentIsBright(accent)
    return if (dark) {
        val primary = lerp(accent, Color.White, 0.22f)
        AppColors(
            isDark = true,
            primary = primary,
            onPrimary = Color(0xFF10161E),
            primaryLight = lerp(accent, Color.White, 0.32f),
            primaryLighter = lerp(accent, Color.White, 0.45f),
            primaryBg = lerp(accent, Color(0xFF0F1319), 0.78f),
            primaryDeep = lerp(accent, Color.White, 0.42f),
            primaryText = lerp(accent, Color.White, 0.32f),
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
            onHero = Color.White,
            splash = listOf(lerp(accent, Color.Black, 0.16f), lerp(accent, Color.Black, 0.26f), lerp(accent, Color.Black, 0.38f))
        )
    } else {
        AppColors(
            isDark = false,
            primary = accent,
            onPrimary = if (bright) InkOnYellow else Color.White,
            primaryLight = lerp(accent, Color.White, 0.12f),
            primaryLighter = lerp(accent, Color.White, 0.3f),
            primaryBg = lerp(accent, Color.White, 0.88f),
            primaryDeep = lerp(accent, Color.Black, if (bright) 0.62f else 0.18f),
            primaryText = lerp(accent, Color.Black, if (bright) 0.62f else 0.32f),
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
            // 明黄主题的结余卡走「明黄 → 浅金」+ 深墨字（像鲨鱼记账的顶栏），
            // 其余主题维持「浅 → 更浅」+ 白字
            hero = if (bright) listOf(lerp(accent, Color.White, 0.02f), lerp(accent, Color.White, 0.2f))
            else listOf(lerp(accent, Color.White, 0.12f), lerp(accent, Color.White, 0.3f)),
            onHero = if (bright) InkOnYellow else Color.White,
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
/** 白底上可读的主色文字（底栏选中项等小字） */
val PrimaryText: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.primaryText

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

/** v2.75.0：当前是否新拟态材质（决定卡片用双侧光影还是投影） */
val IsNeumorph: Boolean @Composable @ReadOnlyComposable get() = LocalAppColors.current.neumorph

/** 结余卡渐变 */
val HeroGradient: Brush
    @Composable @ReadOnlyComposable get() = Brush.linearGradient(LocalAppColors.current.hero)

/** 结余卡上的文字色（深色 / 蓝绿白 = 白；明黄浅色 = 深墨） */
val OnHero: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.onHero

/** 启动屏渐变（与 app 图标底同色系，白字对比度 ≥ 4.5:1） */
val SplashGradient: Brush
    @Composable @ReadOnlyComposable get() = Brush.linearGradient(LocalAppColors.current.splash)

/**
 * v2.81.0：**所有** Material 样式都映射到五档字号。
 *
 * 只覆盖 titleLarge/bodyMedium 是不够的 —— Material3 的 Button 用 labelLarge(14sp)、
 * Chip/Badge 用 labelMedium(12sp)、AlertDialog 标题用 headlineSmall(24sp)，
 * 这些默认值会绕过「每页最多四档」的规则，冒出第 6、第 7 种字号。
 * 这里逐档收敛：大数字 → display，页面级标题 → page，小标题 → title，
 * 正文/按钮 → body，标签 → caption。
 */
private val appTypography = Typography().let { t ->
    fun style(size: androidx.compose.ui.unit.TextUnit, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontWeight = weight, fontSize = size)
    t.copy(
        displayLarge = style(TypeScale.display, FontWeight.Bold),
        displayMedium = style(TypeScale.display, FontWeight.Bold),
        displaySmall = style(TypeScale.display, FontWeight.Bold),
        headlineLarge = style(TypeScale.page, FontWeight.Bold),
        headlineMedium = style(TypeScale.page, FontWeight.Bold),
        headlineSmall = style(TypeScale.title, FontWeight.Bold),
        titleLarge = style(TypeScale.title, FontWeight.Bold),
        titleMedium = style(TypeScale.title, FontWeight.SemiBold),
        titleSmall = style(TypeScale.title, FontWeight.SemiBold),
        bodyLarge = style(TypeScale.body),
        bodyMedium = style(TypeScale.body),
        bodySmall = style(TypeScale.body),
        labelLarge = style(TypeScale.body, FontWeight.SemiBold),
        labelMedium = style(TypeScale.caption),
        labelSmall = style(TypeScale.caption)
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
    androidx.compose.runtime.CompositionLocalProvider(
        LocalAppColors provides c,
        // v2.74.0：全站字号上限。系统字体开到 2.0x 时，底栏 / 分段条 / 顶栏 / 键盘这些
        // 写死高度的容器会把字切一半（Compose 的 sp 会跟着 fontScale 一起放大）。
        // 全站封到 1.35，固定高度的地方再用 ClampedFontScale 单独压一档。
        androidx.compose.ui.platform.LocalDensity provides Density(
            androidx.compose.ui.platform.LocalDensity.current.density,
            androidx.compose.ui.platform.LocalDensity.current.fontScale
                .coerceAtMost(MaxAppFontScale)
        )
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = appTypography,
            content = content
        )
    }
}

/** 全站字号上限（跟随系统，但不跟随到把布局撑破） */
const val MaxAppFontScale = 1.35f

/** 固定高度容器（底栏 50~56dp、分段条 32~44dp）里的字号上限 */
const val MaxBarFontScale = 1.12f

/**
 * v2.74.0：只在 [content] 这一小块里再压一次 fontScale 上限。
 *
 * 只压 fontScale，不动 density —— 所以 dp 尺寸、间距、点击区都不变，只有 sp 文字不再继续放大。
 * 用在「高度写死、没法跟着长」的容器里（底栏、GlassSegBar、顶栏标题）。
 */
@Composable
fun ClampedFontScale(max: Float = MaxBarFontScale, content: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    if (d.fontScale <= max) {
        content()
    } else {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides Density(d.density, max)
        ) { content() }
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
