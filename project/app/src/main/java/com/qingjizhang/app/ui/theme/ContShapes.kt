package com.qingjizhang.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.capsule.ContinuousCapsule
import com.kyant.capsule.ContinuousRoundedRectangle

/**
 * v2.17.0：全站圆角统一走「G2 连续曲线」。
 *
 * 普通 `RoundedCornerShape` 的圆角是一段固定半径的圆弧，直边接进来时曲率**突然**从 0 跳到 1/r，
 * 眼睛能看出那个「拐点」；G2 连续（苹果 squircle）让曲率沿边走一遍 → 0 的过渡，
 * 同样是 16dp，看着更软、更贵。Capsule 库只算 Path，不掺任何组件进去。
 *
 * 为什么单独放一层而不是把 277 处 `RoundedCornerShape` 全替换掉：
 * 换了形状，`Modifier.shadow / clip / border` 的 outline 也跟着变，一次全站替换出错时
 * 没法定位是哪一处。所以先只接管**三类面积最大的形状**（卡片 / 弹窗 / 底栏胶囊），
 * 其余保持原样，等这三类在真机上验过再说。
 *
 * 注意：这里的形状**参数相同即相等**（`ContinuousRoundedRectangle` 是 data class），
 * 可以直接写在 composable 里，不会每帧重建 outline。
 */
object ContShapes {

    /** 卡片 / 弹窗：给定圆角半径的连续圆角矩形（默认 16dp，与 `Radius.lg` 一致） */
    fun card(radius: Dp = Radius.lg): Shape = ContinuousRoundedRectangle(radius)

    /** 完全胶囊（底栏、选中高亮、chips）：等价于 `RoundedCornerShape(percent = 50)` */
    fun pill(): Shape = ContinuousCapsule()

    /** 只有上面两个角是圆的（底部面板、日期滚轮面板） */
    fun topRounded(radius: Dp = 26.dp): Shape =
        ContinuousRoundedRectangle(topStart = radius, topEnd = radius)

    /**
     * 连续圆角版本的 `RoundedCornerShape(radius)`，给需要「按原值改形状」的地方用；
     * 传 0 时退化成直角（连续曲线在 0 半径下就是矩形）。
     */
    fun of(radius: Dp): Shape = if (radius <= 0.dp) RoundedCornerShape(0.dp) else ContinuousRoundedRectangle(radius)
}
