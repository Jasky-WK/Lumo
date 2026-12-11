package com.qingjizhang.app.ui.theme

import android.graphics.RuntimeShader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import org.intellij.lang.annotations.Language

/**
 * v3.0.1-beta5 · 卡面箔光的**真光谱**（厘米 `AccountHoloFoil` 的位置）。
 *
 * ## 为什么换掉 Canvas 分层
 * 原来那条彩虹是 `drawCardSpectrum`：七段 `Brush` 叠出来的**固定色带**，
 * 位置跟着高光点平移、角度跟着倾斜轻转 —— 静止看很像，但一转就露馅：
 * 真实箔光的颜色是**连续**的（红橙黄绿青蓝紫之间没有断点），而且带子会随视角
 * 改变宽度和位置。七段渐变永远只有七个色，段与段之间是硬过渡。
 *
 * 这里用一条 AGSL：把色相当作「沿光谱方向的投影」，用 `hue2rgb` 连续取色，
 * 所以任意角度、任意高光点下都是平滑的彩虹，不需要七段拼接。
 *
 * ## 与厘米的差异（必须说清）
 * 厘米 `AccountHoloFoil` 的 AGSL 源码**没有导出**（在 `defpackage.c2` 的字符串常量里），
 * 档案只能确认 4 个 uniform 名（`resolution` / `light` / `angle` / `dark`）与调用方式。
 * 所以这一条**不是照抄，是按同样的输入参数自己写的光谱公式** ——
 * 观感目标是「转动时颜色连续、带子随高光滑动」，不保证与它逐像素一致。
 *
 * ## 红线
 * - 走 [GlassShaderGuard] 的 1×1 试画；编译不过就返回 null，调用方退回七段 Canvas。
 * - 只在卡面**正面**用；卡堆的色带态（12dp）用不上，白白多一次全屏采样。
 */
@Language("AGSL")
internal const val CARD_FOIL_AGSL = """
uniform float2 uSize;
uniform float2 uLight;
uniform float uAngle;
uniform float uDark;
uniform float uSheen;

// HSV 全饱和 → RGB。写成这个式子而不是查表，是为了让色相**连续**，
// 七段 Brush 做不到的就是这一点。
float3 hue2rgb(float h) {
    float3 k = float3(1.0, 0.6666667, 0.3333333);
    float3 p = abs(fract(float3(h, h, h) + k) * 6.0 - 3.0);
    return clamp(p - 1.0, 0.0, 1.0);
}

half4 main(float2 coord) {
    float2 sz = max(uSize, float2(1.0, 1.0));
    float2 uv = coord / sz;
    float a = uAngle * 0.0174532925;
    float2 dir = float2(cos(a), sin(a));
    float2 rel = uv - uLight;
    // 光谱沿「与高光方向垂直」的轴铺开：光从哪边来，彩虹就从哪边斜过去
    float t = dot(rel, float2(-dir.y, dir.x)) * 1.6 + 0.5;
    float3 spec = hue2rgb(fract(t));
    // 离高光点越远越淡；0.85 到 0.05 之间平滑收掉，边缘不硬切
    float glow = smoothstep(0.85, 0.05, length(rel));
    float base = mix(0.85, 0.55, step(0.5, uDark));
    float alpha = glow * uSheen * base;
    // 预乘 alpha：Compose 的 Canvas 按 SRC_OVER 叠在卡面渐变上
    return half4(spec * alpha, alpha);
}
"""

/** 这条 shader 声明的全部 uniform —— 单测据此核对源码，防止改了名字忘了改 setFloatUniform */
internal val CARD_FOIL_UNIFORMS = listOf("uSize", "uLight", "uAngle", "uDark", "uSheen")

private var foilShader: RuntimeShader? = null
private var foilProbed = false

/**
 * 取箔光 shader；不可用（API < 33 / 编译不过）返回 null。
 *
 * 结果**进程内缓存**：试画只做一次，之后纯查表。
 */
internal fun cardFoilShaderOrNull(): RuntimeShader? {
    if (foilProbed) return foilShader
    foilProbed = true
    foilShader = if (GlassShaderGuard.ok("cardFoil", CARD_FOIL_AGSL)) {
        runCatching { RuntimeShader(CARD_FOIL_AGSL) }.getOrNull()
    } else null
    return foilShader
}

/**
 * 每张卡一个 shader 实例（v3.0.1-beta8）。
 *
 * ⚠️ **不能全局共享一个**：`setFloatUniform` 是在 draw 阶段改对象状态，
 * 而 RenderNode 可能把 draw op 延后执行 —— 同一帧里画多张卡时，
 * 几笔会共用最后一次设置的 uniform，出现「所有卡一个颜色」。
 * 单卡场景（账户详情）看不出问题，卡面页多卡就会串。
 */
@Composable
internal fun rememberCardFoilShader(): RuntimeShader? = remember {
    if (GlassShaderGuard.ok("cardFoil", CARD_FOIL_AGSL)) {
        runCatching { RuntimeShader(CARD_FOIL_AGSL) }.getOrNull()
    } else null
}

/** 仅供测试：清掉缓存，让下一次重新探测 */
internal fun resetCardFoilForTest() {
    foilProbed = false
    foilShader = null
}

/**
 * 把箔光画满整张卡。
 *
 * @param lightX / @param lightY 归一化高光点（0~1，与 `cardLightPoint` 同一套坐标）
 * @param angleDeg 光谱旋转角（度），跟倾斜走
 * @param sheen 整体强度 0~1；调用方传 `0.30 × shimmer` 与七段 Canvas 那版保持同一档厚度
 */
internal fun DrawScope.drawCardFoil(
    shader: RuntimeShader,
    lightX: Float,
    lightY: Float,
    angleDeg: Float,
    dark: Boolean,
    sheen: Float
) {
    shader.setFloatUniform("uSize", size.width, size.height)
    shader.setFloatUniform("uLight", lightX, lightY)
    shader.setFloatUniform("uAngle", angleDeg)
    shader.setFloatUniform("uDark", if (dark) 1f else 0f)
    shader.setFloatUniform("uSheen", sheen.coerceIn(0f, 1f))
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint().apply { this.shader = shader }
        canvas.nativeCanvas.drawRect(
            android.graphics.Rect(0, 0, size.width.toInt(), size.height.toInt()),
            paint
        )
    }
}

/** 给调用方一个「没有 DrawScope 时」的尺寸无关入口（目前只有测试与未来复用会用到） */
internal fun cardFoilSizeGuard(size: Size): Boolean = size.width > 0f && size.height > 0f
