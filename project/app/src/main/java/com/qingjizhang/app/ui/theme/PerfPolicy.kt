package com.qingjizhang.app.ui.theme

/**
 * 按场景给玻璃分档（v3.0.1-beta6 · 厘米 07 §8 `LowPerformanceModePolicyEngine`）。
 *
 * ## 为什么全局一个档不够
 * 降档的判据是「整机持续掉帧」，但**不同场景对玻璃的依赖程度差得远**：
 *
 * - 长列表：玻璃只是底栏和顶栏那一条，关掉折射几乎看不出，省下的却是每帧全屏采样；
 * - 浮层：面积小、出现时间短，折射恰恰是它"是块玻璃"的唯一证据，关了就成一张白纸；
 * - 首页 / 详情：玻璃占比中等，保持全局结论。
 *
 * 所以策略只有一句话：**该省的地方先省（长列表），该给的地方给足（浮层）**。
 * 注意它只会比全局档更省或更好，不会越过「纯色」这条底线 ——
 * 用户把玻璃关掉（`Fake`）时，浮层也必须跟着纯色，否则就是"设置不生效"。
 */
enum class PerfScene {
    /** 首页：日牌堆 + 卡片，玻璃占比中等 */
    Home,

    /** 长列表（账单 / 搜索 / 回收站）：只滚内容，玻璃几乎被内容盖住 */
    LongList,

    /** 详情页：卡片是主角，玻璃保持 */
    Detail,

    /** 浮层 / 弹窗：面积小、时间短，折射是它唯一的形状证据 */
    Overlay
}

object PerfPolicy {

    /**
     * 纯函数，方便单测。
     *
     * @param base 全局自动判定的结论
     * @param lockedByUser 用户手动锁定了三档之一（完整 / 仅模糊 / 纯色）；
     *        手动锁定时原样返回，不再按场景升档或降档
     */
    fun levelFor(
        scene: PerfScene,
        base: GlassPerf,
        lockedByUser: Boolean = false
    ): GlassPerf {
        if (lockedByUser) return base
        return when (scene) {
            PerfScene.Home, PerfScene.Detail -> base
            // 长列表先砍折射：省一次全屏采样，观感几乎无损
            PerfScene.LongList -> if (base == GlassPerf.Full) GlassPerf.LensOff else base
            // 浮层反过来：只要没被用户关掉（Fake），就给满折射
            PerfScene.Overlay -> if (base == GlassPerf.Fake) GlassPerf.Fake else GlassPerf.Full
        }
    }
}
