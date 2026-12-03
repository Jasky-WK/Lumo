package com.qingjizhang.app.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import org.intellij.lang.annotations.Language

/**
 * v2.85.0 · 玻璃的**亮度重映射**（tone mapping）。
 *
 * 抄的是 Cresto 的 Glasense（`glasense-ui/material/Shader.kt:AGSL_CODE`，Apache-2.0，
 * 见 `THIRD_PARTY_NOTICES.md`），改动只有两处：
 * 1. **保留原 alpha**（`vec4(rgb, image.eval(...).a)`）。原版硬写 `a = 1.0`，靠 Backdrop 库的
 *    shape 裁剪兜住；我们不赌这个 —— 万一有哪条路径没裁，整个图层会变成一个黑方块。
 * 2. saturation 固定 1.0。我们的 `colorControls` 已经给了 1.12~1.45，
 *    再叠一层会过饱和（品牌蓝会发紫）。
 *
 * ## 为什么需要它
 *
 * 我们原来只有 `colorControls(brightness, saturation)` —— 这是个**线性**调整，
 * 背景亮一点玻璃就发白、背景暗一点玻璃就发灰，同一块玻璃在首页和账单页是两种颜色。
 * iOS 的做法是把背景亮度**映射**到一条曲线上（不是加减）：
 *
 *     取 luma → 过三次贝塞尔 → 按 mapIntensity 混回 rgb
 *
 * 效果是暗部抬起来、亮部压一点，玻璃在**任何底色上都停在同一个中间调**，
 * 于是「同一块材料」这件事才立得住。
 *
 * 最后一步的 dither 是必须的：模糊 + 曲线映射在纯色背景上极易出色带
 * （我们踩过 `brightness = +0.02` 出一条横线的坑），
 * 交错梯度噪声把量化误差打散，人眼就看不见了。
 *
 * ## 参数为什么不照抄
 *
 * Cresto 的浅色配方是**大幅提亮**（luma 0.5 → 0.87，intensity 本身 0.6~0.88），
 * 因为他们的页面底色是纯白、需要玻璃明显"跳"出来。我们的底色是暖浅灰 + 白卡片，
 * 玻璃本来就比背景亮，再推一把就是一整片白雾。所以这里是温和版：
 * 提亮幅度约 0.15、intensity 0.4~0.6，靠"稳住中间调"而不是"拉亮"来提升质感。
 */
internal data class ToneRecipe(
    /** 三次贝塞尔的四个 y 控制点（x 均匀参数化，与 Cresto 一致） */
    val c0: Float,
    val c1: Float,
    val c2: Float,
    val c3: Float,
    /** 曲线结果与原始颜色的混合比例：0 = 完全不映射，1 = 完全用曲线亮度 */
    val intensity: Float,
    /** 额外亮度偏移。**保持 0** —— 加性亮度是色带的头号来源，靠曲线就够 */
    val brightness: Float = 0f
)

/** 浅色：暗部抬升为主，亮部轻微回收 */
private val ToneLightThin = ToneRecipe(0.50f, 0.68f, 0.84f, 0.94f, intensity = 0.60f)
private val ToneLightRegular = ToneRecipe(0.55f, 0.72f, 0.86f, 0.95f, intensity = 0.50f)

/** 小面积控件肉眼看不出差别，给最轻的一档，省一次感知不了的处理 */
private val ToneLightThick = ToneRecipe(0.62f, 0.76f, 0.88f, 0.96f, intensity = 0.38f)

/** 深色：反向 —— 压暗为主，让玻璃比背景更沉 */
private val ToneDarkThin = ToneRecipe(0.08f, 0.14f, 0.20f, 0.28f, intensity = 0.60f)
private val ToneDarkRegular = ToneRecipe(0.10f, 0.16f, 0.22f, 0.30f, intensity = 0.50f)
private val ToneDarkThick = ToneRecipe(0.12f, 0.18f, 0.24f, 0.32f, intensity = 0.38f)

internal fun toneRecipeOf(level: GlassLevel, dark: Boolean): ToneRecipe = when (level) {
    GlassLevel.Thin -> if (dark) ToneDarkThin else ToneLightThin
    GlassLevel.Regular -> if (dark) ToneDarkRegular else ToneLightRegular
    GlassLevel.Thick -> if (dark) ToneDarkThick else ToneLightThick
}

@Language("AGSL")
private const val TONE_AGSL = """
uniform shader image;
uniform float p0, p1, p2, p3;
uniform float mapIntensity;
uniform float brightness;
uniform float ditherStrength;

const vec3 LUMA_WEIGHTS = vec3(0.2126, 0.7152, 0.0722);

float bezierMap(float x) {
    float invX = 1.0 - x;
    float invX2 = invX * invX;
    float invX3 = invX2 * invX;
    float x2 = x * x;
    float x3 = x2 * x;
    return invX3 * p0
        + 3.0 * invX2 * x * p1
        + 3.0 * invX * x2 * p2
        + x3 * p3;
}

// 交错梯度噪声（Jimenez 2014）：比白噪声在低差异序列上更均匀，1 次采样就够
float interleavedGradientNoise(vec2 position) {
    return fract(
        52.9829189 * fract(
            dot(position, vec2(0.06711056, 0.00583715))
        )
    );
}

vec4 main(vec2 fragCoord) {
    vec4 src = image.eval(fragCoord);
    float luma = dot(src.rgb, LUMA_WEIGHTS);
    vec3 mapped = mix(src.rgb, vec3(bezierMap(luma)), mapIntensity);

    float dither = interleavedGradientNoise(fragCoord) - 0.5;
    dither *= ditherStrength / 255.0;

    vec3 finalColor = mapped + vec3(brightness + dither);
    // ⚠️ alpha 必须跟着原图走（Cresto 原版写死 1.0，靠 shape 裁剪兜底）
    return vec4(clamp(finalColor, 0.0, 1.0), src.a);
}
"""

/**
 * 一个可复用的 [ComposeRenderEffect]。调用方（`liquidGlass`）负责塞进 `effects { effect(it) }`。
 *
 * 每次 composable 重组都会重新构造 shader —— 所以调用点必须 `remember(recipe)`。
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun toneRenderEffect(recipe: ToneRecipe): ComposeRenderEffect {
    val shader = RuntimeShader(TONE_AGSL).apply {
        setFloatUniform("p0", recipe.c0)
        setFloatUniform("p1", recipe.c1)
        setFloatUniform("p2", recipe.c2)
        setFloatUniform("p3", recipe.c3)
        setFloatUniform("mapIntensity", recipe.intensity)
        setFloatUniform("brightness", recipe.brightness)
        setFloatUniform("ditherStrength", 1.0f)
    }
    return android.graphics.RenderEffect
        .createRuntimeShaderEffect(shader, "image")
        .asComposeRenderEffect()
}

/** API < 33 没有 RuntimeShader，直接不挂（返回 null，调用点判空） */
internal fun toneRenderEffectOrNull(recipe: ToneRecipe): ComposeRenderEffect? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) toneRenderEffect(recipe) else null
