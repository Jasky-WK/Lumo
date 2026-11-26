package com.qingjizhang.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * v2.75.0 · 新拟态（Neumorphism）光影。
 *
 * ## 为什么不用 `Modifier.shadow`
 * Compose 的 elevation 阴影只有「一个方向、一种颜色」（光从正上方来），而新拟态要的是
 * **对角双光源**：右下暗、左上亮。用 elevation 怎么调都只会得到「普通投影 + 白卡」，
 * 和本项目的主题列表里另外四套没有区别。
 *
 * ## 为什么不用 `Paint.setShadowLayer`
 * 硬件加速下它对 `drawRoundRect` 的支持视 API 等级而定（28 以下直接忽略）。
 * 一旦被忽略，卡片就没有任何阴影 —— 颜色又和底色一样，整页会糊成一块白。
 * 这是「静默失败」，实机上才发现，不能接受。
 *
 * ## 实际做法：多层同形叠加
 * 画 [LAYERS] 层尺寸递增、位置按比例外扩的圆角矩形，**每层 alpha 很小**。
 * 重叠区按 `1-(1-a)^n` 累积：中心被所有层覆盖 → 浓；边缘只有一层 → 淡。
 * 偏移量逐层累加，于是右下比左上浓，自然形成「凸起」。纯几何绘制，
 * 任何 API / 任何 ROM 都不会打折。
 *
 * 代价：每张卡 2×[LAYERS] 次 `drawRoundRect`（默认 20 次）。圆角矩形是硬件加速的
 * 基础图元，一屏十几张卡也就几百次，实测滑动无掉帧。
 */
@Immutable
data class NeuShadow(
    /** 左上高光 */
    val light: Color,
    /** 右下暗影 */
    val dark: Color,
    /** 光影偏移（越大方向感越强） */
    val offset: Dp,
    /** 外扩半径（越大越柔） */
    val spread: Dp,
    /** 层数（越多越平滑，20 以上肉眼已无差别） */
    val layers: Int = 10
)

private val NeuLayers = 10

/** 浅色新拟态：底色 #EEF1F5，亮边近白、暗影带一点蓝灰（纯黑会显脏） */
private val NeuLight = NeuShadow(
    light = Color(0xFFFDFEFF),
    dark = Color(0xFF9AACC4),
    // v2.80.0：offset / spread 都收一档 —— v2.75 的 4/13dp 在真机上「每块都在凸」，
    // 满屏阴影反而变成噪点；收成 3.5/10 后边缘利落，层级靠留白和字号而不是光影。
    offset = 3.5.dp,
    spread = 10.dp,
    layers = NeuLayers
)

/** 深色新拟态：炭灰底，暗影近黑、亮边只留一点点（深色下高光过强会像塑料） */
private val NeuDark = NeuShadow(
    light = Color(0xFF4A5466),
    dark = Color(0xFF090D14),
    offset = 2.5.dp,
    spread = 9.dp,
    layers = NeuLayers
)

/** 当前主题的光影令牌；非新拟态主题下不要读它 */
@androidx.compose.runtime.Composable
@androidx.compose.runtime.ReadOnlyComposable
fun neuShadow(): NeuShadow = if (IsDarkTheme) NeuDark else NeuLight

/**
 * 凸起卡片：外扩的双侧光影。必须放在 `.background()` **之前**（阴影画在内容下面）。
 *
 * @param radius 圆角，与卡片形状保持一致
 * @param strength 整体浓度倍数，1f 为默认
 */
fun Modifier.neuRaised(radius: Dp = 16.dp, strength: Float = 1f): Modifier = composed {
    val s = neuShadow()
    val r = radius
    drawBehind {
        val rPx = r.toPx()
        val off = s.offset.toPx()
        val spread = s.spread.toPx()
        // 每层 alpha：目标总量 / 层数。总量 = 单层 alpha × 层数（近似），
        // 用 1-(1-a)^n 反解太脆，直接线性分配后靠重叠累积即可。
        val per = 1f / s.layers
        drawLayers(
            rPx = rPx,
            off = off,
            spread = spread,
            layers = s.layers,
            perLayerAlpha = 0.21f * strength * per,
            color = s.dark
        )
        drawLayers(
            rPx = rPx,
            off = -off * 0.85f,
            spread = spread * 0.92f,
            layers = s.layers,
            perLayerAlpha = 0.44f * strength * per,
            color = s.light
        )
    }
}

/**
 * 内凹槽：分段条、输入框、键盘底。
 *
 * 用两条对角渐变：左上暗、右下亮 —— 与 [neuRaised] 正好相反，看起来像「压进底面里」。
 * 会先 `clip` 到圆角，所以调用方自己的 `.background()` 要写在它之后。
 */
fun Modifier.neuSunken(
    radius: Dp = 12.dp,
    strength: Float = 1f,
    /** 槽的填充色，通常传 `FIELD` / `FieldBg` */
    fill: Color
): Modifier = composed {
    val s = neuShadow()
    // ⚠️ IsDarkTheme 是 @Composable getter，只能在组合期读；drawBehind 的 lambda 是
    // DrawScope，不是 composable 作用域，写进去编译报错。
    val dark = IsDarkTheme
    val r = radius
    val hi = s.light
    val lo = s.dark
    clip(RoundedCornerShape(r))
        .drawBehind {
            val darkA = if (dark) 0.24f else 0.17f
            val lightA = if (dark) 0.09f else 0.42f
            drawRect(fill)
            drawRect(
                Brush.linearGradient(
                    0f to lo.copy(alpha = darkA * strength),
                    0.62f to Color.Transparent,
                    start = Offset.Zero,
                    end = Offset(size.width * 0.82f, size.height * 0.9f)
                )
            )
            drawRect(
                Brush.linearGradient(
                    0f to hi.copy(alpha = lightA * strength),
                    0.6f to Color.Transparent,
                    start = Offset(size.width, size.height),
                    end = Offset(size.width * 0.2f, size.height * 0.14f)
                )
            )
        }
}

/** 画一层「由内向外」递减的叠加阴影 */
private fun DrawScope.drawLayers(
    rPx: Float,
    off: Float,
    spread: Float,
    layers: Int,
    perLayerAlpha: Float,
    color: Color
) {
    val w = size.width
    val h = size.height
    for (i in layers downTo 1) {
        val t = i / layers.toFloat()
        val e = spread * t
        val d = off * t
        drawRoundRect(
            color = color.copy(alpha = perLayerAlpha),
            topLeft = Offset(d - e, d - e),
            size = Size(w + e * 2f, h + e * 2f),
            cornerRadius = CornerRadius(rPx + e)
        )
    }
}
