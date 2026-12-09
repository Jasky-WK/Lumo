package com.qingjizhang.app.ui.theme

import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.effects.runtimeShaderEffect
import org.intellij.lang.annotations.Language

/**
 * v2.99.0 · 玻璃的**真放大**（存根 `uMagnify`）。
 *
 * ## 为什么以前只能「逼近」
 * 我们的玻璃走 `io.github.kyant0:backdrop`，它的 `lens()` 只暴露
 * `refractionHeight / refractionAmount / chromaticAberration` 三个旋钮，
 * 存根那条 `mag = p / uMagnify - p` 在库的 AGSL 内部，够不着。
 * v2.95 的办法是把 `refractionAmount` 调大（26/25/27）让「边缘比中间更鼓」接近它 ——
 * 那是近似，中心区域根本不动。
 *
 * ## 现在怎么做到 1:1
 * 库的效果链留了 `runtimeShaderEffect(key, shaderString, uniformShaderName) { shader -> … }` 这个口子
 * （`BackdropEffectScope` 上，`obtainRuntimeShader` 自带缓存，不会每帧新建 shader），
 * 于是我们**在 lens 之后串一条自己的 AGSL**：坐标与库的 lens 完全同一套
 * （`centeredCoord = (coord + offset) - halfSize`，`offset = padding`），
 * 公式照抄存根：`mag = (p / max(uMagnify, 0.01)) - p`，`p` 是**相对元件中心**的坐标。
 *
 * - `uMagnify < 1` 才放大（存根建议 0.9~1.4）；= 1 等于不动。
 * - 它是**线性**的（不是等比），所以越靠边位移越大 —— 这正是「边缘像放大镜」而中心几乎不动的来源。
 *
 * ## 红线
 * - 只在 `perf.allowLens`（Full 档）且 API ≥ 33 时挂；低版本 `runtimeShaderEffect` 自己会 return。
 * - **不要**把它挂到内容层：backdrop 只给 chrome 层采样（v2.22.1 踩过采样递归的 native 崩）。
 */
@Language("AGSL")
internal const val MAGNIFY_AGSL = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float magnify;
uniform float amount;

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    // 与库的 lens 同一套坐标：offset = padding
    float2 p = (coord + offset) - halfSize;
    // 存根公式：越靠边放大越猛
    float2 mag = (p / max(magnify, 0.01)) - p;
    return content.eval(coord + (mag * amount));
}
"""

/**
 * 各档位的放大分母（`< 1` 才放大）。
 *
 * 小控件（Thick）面积小，位移抬得动，放大感最明显，所以给得最狠；
 * 大浮层（Thin）给轻一档，否则整块面板的内容都会被拉大，看着像贴脸。
 */
internal fun magnifyOf(level: GlassLevel): Float = when (level) {
    GlassLevel.Thin -> 0.94f
    GlassLevel.Regular -> 0.93f
    GlassLevel.Thick -> 0.90f
}

/**
 * 在效果链里串一条放大。**必须放在 `lens()` 之后**：
 * 顺序是 colorControls → blur → lens → magnify → tone，
 * 反过来会变成「放大镜里的放大镜」，边缘会被扯出重影。
 *
 * @param magnify 放大分母，`< 1` 放大
 * @param amount 强度 0~1（1 = 满量；给按压联动留口子）
 */
internal fun BackdropEffectScope.magnify(magnify: Float, amount: Float = 1f) {
    // ⚠️ block 是 `RuntimeShader.() -> Unit`（接收者 lambda），不是带参数的 lambda
    runtimeShaderEffect("Magnify", MAGNIFY_AGSL, "content") {
        setFloatUniform("size", size.width.toFloat(), size.height.toFloat())
        setFloatUniform("offset", padding, padding)
        setFloatUniform("magnify", magnify)
        setFloatUniform("amount", amount)
    }
}
