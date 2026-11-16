package com.qingjizhang.app.ui.components

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/**
 * v2.44.0 · 菜单物理参数（两体模型的 Compose 版）。
 *
 * ## 为什么叫「两体」
 * 厘米记账的菜单是一套真的双质量弹簧积分：**背板**（质量大、刚度低）和
 * **内容**（质量小、刚度高）各跑一套方程，所以展开时内容会「被甩进」背板里，
 * 关闭时会被「吸回去」——两个东西不是同一条曲线。
 *
 * 本项目不手写积分器：**每帧自己积分弹簧的数值稳定性要靠实测调**，
 * 而且一旦某台设备掉帧，自己积出来的运动会直接发散（弹飞或卡住）。
 * Compose 的 [spring] 内部就是同一套解析解 + 速度延续，`Animatable` 在被取消时
 * 会保留当前值与速度 —— 也就是说「可打断」这件事它已经免费给了。
 *
 * 所以这里做的是：**用两套不同刚度/阻尼的 spec 表达同一件事**。
 * 背板刚度 420 先到位，内容刚度 240 追上来，视觉上就是内容滞后半拍、被带着走。
 *
 * ## 参数为什么是这几个值
 * - 背板阻尼 0.78：轻微过冲（约 3%），有一点点「弹」但不晃；
 *   调到 0.95 会变得很「行政」，像默认的 Material 淡入；
 * - 内容阻尼 0.92：几乎不过冲。内容是文字和图标，抖动会被读成「字在跳」；
 * - 内容刚度只有背板的 57%：这个比例是「能看出滞后，但不至于像卡了」的边界。
 *   再低（<40%）会在慢速设备上和背板错开一整帧，读起来是掉帧而不是物理。
 */
internal object MenuMotion {

    /** 背板：尺寸与位置这条主线 */
    const val BACK_STIFFNESS = 420f
    const val BACK_DAMPING = 0.78f

    /** 内容：刚度低一档 → 必然滞后于背板 */
    const val CONTENT_STIFFNESS = 240f
    const val CONTENT_DAMPING = 0.92f

    fun back(): SpringSpec<Float> =
        spring(dampingRatio = BACK_DAMPING, stiffness = BACK_STIFFNESS)

    fun content(): SpringSpec<Float> =
        spring(dampingRatio = CONTENT_DAMPING, stiffness = CONTENT_STIFFNESS)
}
