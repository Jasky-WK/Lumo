package com.qingjizhang.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * 液态玻璃的开关与形状（v2.17.0）。
 *
 * 材质的绘制全部在 `LiquidGlass.kt`（三档 + `Modifier.liquidGlass`）。
 * 这里只保留还在用的几样东西：
 * - [LocalGlassEnabled]：**液态玻璃总开关**（v2.27.0）。false 时全 App 的玻璃都退成实心卡片，
 *   等于「普通界面」形态 —— 给不喜欢玻璃的人用。
 * - [LocalReduceEffects]：「减少动效」开关（true 时关掉全息倾斜这类传感器动效）。
 *   **它不再影响玻璃**：v2.27.0 之前它同时管玻璃和动效，导致外观页里
 *   「减弱视觉效果」和「玻璃效果」两项语义重叠，用户看不懂。
 * - [GlassShapes]：统一的圆角形状
 *
 * v2.17.0：形状从 `RoundedCornerShape`（一段固定半径圆弧）换成 `ContShapes`
 * （Capsule 库的 G2 连续曲线）。半径数值一个都没改，所以尺寸完全不变，
 * 差别只在「圆角接直边」那一段的曲率过渡。
 */
val LocalReduceEffects = staticCompositionLocalOf { false }

/**
 * 液态玻璃总开关（v2.27.0）。
 *
 * true  = 底栏 / FAB / 浮层 / 玻璃按钮 / 玻璃滑块 全部走玻璃材质；
 * false = 全部退成「实心卡片 + 描边」，也就是普通界面。
 *
 * 和 [LocalReduceEffects] 的分工（v2.27.0 拆开的）：
 * - 这个管**材质**（有没有玻璃）
 * - 那个管**动效**（有没有全息倾斜这类传感器动效）
 *
 * 以前两者是一个开关，玻璃关掉就顺手把动效也关了，语义搅在一起；
 * 现在分开，用户想「要玻璃但不要晃动」也能表达。
 */
val LocalGlassEnabled = staticCompositionLocalOf { true }

/**
 * 底栏玻璃（v2.28.0）——「底栏 / 悬浮加号 / 选中珠」这一组要不要玻璃。
 *
 * 为什么从总开关里拆出来：底栏是**常驻**的，每帧都要采样一次背景；
 * 卡片（弹窗、按钮）只在你操作的那几秒存在。嫌底栏费电、嫌弹窗没质感，
 * 这两件事以前只能一起接受，现在可以分开选。
 *
 * 只在 [LocalGlassEnabled] 为 true 时有意义（总开关是爹，见 `Modifier.liquidGlass`）。
 */
val LocalGlassBar = staticCompositionLocalOf { true }

/** 卡片玻璃（v2.28.0）——弹窗 / 玻璃按钮 / 滑块 / 分段轨道这一组要不要玻璃 */
val LocalGlassCard = staticCompositionLocalOf { true }

/** 玻璃面用的组件形状（与 Material3 组件的默认圆角保持一致） */
object GlassShapes {
    /**
     * 底部面板（日期滚轮、备注面板）：上两角 26dp。
     *
     * v2.87.0 起改用语义档 `Radius.hero`（同值）。**没有**顺手抬到 `Radius.panel`(36)：
     * 面板内部的卡片还是 16，外层突然 36 会让内圆角看起来「陷进去」。
     * 圆角分层是逐页验收的活（见 PRD §4.47），一次只动一类容器。
     */
    val Sheet = ContShapes.topRounded(Radius.hero)

    /** 弹窗：四角 20dp（`Radius.pill`） */
    val Dialog = ContShapes.card(Radius.pill)

    /** 顶栏玻璃：上两角 18dp */
    val Bar = ContShapes.topRounded(Radius.chip)

    /** 悬浮胶囊（底栏 / 选中高亮用） */
    val Pill = ContShapes.pill()

    /** 兜底：完全圆形的胶囊（原本 `RoundedCornerShape(percent = 50)`） */
    val Round = RoundedCornerShape(percent = 50)
}
