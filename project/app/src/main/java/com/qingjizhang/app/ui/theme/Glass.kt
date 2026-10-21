package com.qingjizhang.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * 液态玻璃的开关与形状（v2.11.5 精简）。
 *
 * 材质的绘制全部在 `LiquidGlass.kt`（三档 + `Modifier.liquidGlass`）。
 * 这里只保留两样还在用的东西：
 * - [LocalReduceEffects]：「减弱视觉效果」开关（true 时所有玻璃变实心卡片）
 * - [GlassShapes]：统一的圆角形状
 *
 * 旧的一套 `GlassStyle / Modifier.glassSurface / sheetShape / dialogShape` 已删除——
 * 它们只有「底色 + 一条描边」，没有厚度与高光，正是「像色块不像玻璃」的来源。
 */
val LocalReduceEffects = staticCompositionLocalOf { false }

/** 玻璃面用的组件形状（与 Material3 组件的默认圆角保持一致） */
object GlassShapes {
    val Sheet = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    val Dialog = androidx.compose.foundation.shape.RoundedCornerShape(Radius.pill)
    val Bar = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    /** 悬浮胶囊（底栏 / 选中高亮用） */
    val Pill = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50)
}
