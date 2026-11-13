package com.qingjizhang.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * 液态玻璃的开关与形状（v2.17.0）。
 *
 * 材质的绘制全部在 `LiquidGlass.kt`（三档 + `Modifier.liquidGlass`）。
 * 这里只保留两样还在用的东西：
 * - [LocalReduceEffects]：「减弱视觉效果」开关（true 时所有玻璃变实心卡片）
 * - [GlassShapes]：统一的圆角形状
 *
 * v2.17.0：形状从 `RoundedCornerShape`（一段固定半径圆弧）换成 `ContShapes`
 * （Capsule 库的 G2 连续曲线）。半径数值一个都没改，所以尺寸完全不变，
 * 差别只在「圆角接直边」那一段的曲率过渡。
 */
val LocalReduceEffects = staticCompositionLocalOf { false }

/** 玻璃面用的组件形状（与 Material3 组件的默认圆角保持一致） */
object GlassShapes {
    /** 底部面板（日期滚轮、备注面板）：上两角 26dp */
    val Sheet = ContShapes.topRounded(26.dp)

    /** 弹窗：四角 20dp（`Radius.pill`） */
    val Dialog = ContShapes.card(Radius.pill)

    /** 顶栏玻璃：上两角 18dp */
    val Bar = ContShapes.topRounded(18.dp)

    /** 悬浮胶囊（底栏 / 选中高亮用） */
    val Pill = ContShapes.pill()

    /** 兜底：完全圆形的胶囊（原本 `RoundedCornerShape(percent = 50)`） */
    val Round = RoundedCornerShape(percent = 50)
}
