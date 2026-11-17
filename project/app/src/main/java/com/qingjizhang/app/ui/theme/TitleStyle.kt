package com.qingjizhang.app.ui.theme

import androidx.compose.runtime.compositionLocalOf

/**
 * 顶栏标题的字体样式（v2.58.0）。
 *
 * 为什么做成可选项而不是定死一套：三套的「性格」差异很大 —— 墨阶克制、流光抢眼、书刊书卷气，
 * 它们对**同一批用户**的吸引力不一样，而标题是每天第一眼看到的东西，主观性最强。
 * 与其替他决定，不如给个开关（设置 → 外观 → 顶栏标题）。
 *
 * ⚠️ 三套都只用**系统字体**：不打包字体文件。APK 现在 2.9MB，一个只含常用汉字的中文字体子集
 * 也要几百 KB 到 2MB，为六个字背这笔开销不划算。所以差别全部靠字重 / 字距 / 着色 / 装饰做出来。
 *
 * @param label 设置页显示名
 * @param desc 设置页副标题（一句话说清它长什么样）
 */
enum class TitleStyle(val label: String, val desc: String) {
    /** 系统默认粗体 —— 老样子，留作兜底 */
    CLASSIC("经典", "系统粗体，最朴素，什么字体环境都不出错"),

    /** 字重拉满 + 字距收紧 + 品牌色短横 */
    INK("墨阶", "字重加厚、字距收紧，下方一道品牌色短横"),

    /** 渐变灌进字里 */
    FLOW("流光", "蓝到青的渐变灌进字里，像玻璃上的一道光"),

    /** 衬线 + 展开字距 + 竖线 */
    SERIF("书刊", "衬线体，字距放开，左侧一条竖线");

    companion object {
        /**
         * 从偏好里读出的整数还原，越界一律落回 [INK]。
         *
         * 为什么不用 `values()[i]` 直接取：偏好是**持久化**的，用户从新版本退回旧版本时
         * 存下的 index 可能超界（旧版本枚举更短），直接取会 `ArrayIndexOutOfBounds` 闪退。
         */
        fun of(index: Int): TitleStyle =
            if (index in values().indices) values()[index] else INK
    }
}

/**
 * 当前生效的顶栏标题样式。
 *
 * 走 CompositionLocal 而不是给 TopBar 加参数：标题渲染点在 [com.qingjizhang.app.ui.components.TopBar]
 * 内部，而 TopBar 被首页 / 账户 / 总览 / 若干二级页调用，加参数要改十来处调用点，
 * 且这些调用点全都只是「透传」。设置项是一个**全局外观**，天然适合 CompositionLocal。
 *
 * 默认 [TitleStyle.INK]：三套里最稳的一套，不做任何设置时也能看到版本差异。
 */
val LocalTitleStyle = compositionLocalOf { TitleStyle.INK }
