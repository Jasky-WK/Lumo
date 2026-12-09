package com.qingjizhang.app.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import org.intellij.lang.annotations.Language
import kotlin.math.sin

/**
 * v2.99.0 · 水面焦散（存根 `water.frag` 的无纹理版）。
 *
 * ## 存根那份是什么
 * `文档/规划/寸根逆向/shader/water.glsl`（69 KB）：4 条方向波 + 8 个触摸涟漪槽位 +
 * **两层 3×3 采样的 Voronoi 焦散**（`causticLayer`），最后叠镜面高光与水线。
 * 它采样的是「已经模糊好的背景纹理」，所以位移能真的把背后的内容搅动。
 *
 * ## 我们为什么做「无纹理版」
 * 我们的日历卡是一块普通卡片，不是玻璃，拿不到背后那层纹理；所以这里只保留
 * **焦散本身**（那两层 Voronoi + 四条波对坐标的扭曲），输出一层预乘 alpha 的白 ——
 * 也就是存根 07·3.7 写的「水波焦散纹理，对比度极低（白 6~10%），只在卡片内侧流动」。
 *
 * ## 三条纪律
 * - **API ≥ 33 才上 shader**（RuntimeShader）；26~32 回落原来的三条正弦慢漂。
 * - **动效关掉就不动**：`LocalAppMotion` 关闭档画一帧静止的（不跑 `withFrameNanos`）。
 * - **性能降档（[GlassPerf.Fake]）直接不画**：它是装饰层，宁可没有也不能掉帧。
 */
@Language("AGSL")
private const val WATER_AGSL = """
uniform float2 uSize;
uniform float uTime;
uniform float uAmp;
uniform float uStrength;

vec3 wave(vec2 p, float t, vec2 dir, float len, float speed, float amp) {
    float k = 6.2831853 / len;
    float ph = k * (dot(dir, p) - (speed * t));
    return vec3(amp * sin(ph), dir * (amp * k * cos(ph)));
}

vec2 hash2(vec2 p) {
    p = vec2(dot(p, vec2(127.1, 311.7)), dot(p, vec2(269.5, 183.3)));
    return fract(sin(p) * 43758.546875);
}

// 存根的 causticLayer：3×3 邻域里找最近与次近的两个特征点，取它们的距离差当「亮线」
float causticLayer(vec2 p, float t) {
    vec2 ip = floor(p);
    vec2 fp = fract(p);
    float d1 = 8.0;
    float d2 = 8.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 o = hash2(ip + g);
            o = vec2(0.5) + (sin(((vec2(0.5) + (o.yx * 0.4)) * t) + (o * 6.2831853)) * 0.38);
            vec2 rr = (g + o) - fp;
            float d = dot(rr, rr);
            if (d < d1) {
                d2 = d1;
                d1 = d;
            } else {
                if (d < d2) {
                    d2 = d;
                }
            }
        }
    }
    float edge = sqrt(d2) - sqrt(d1);
    float line = 1.0 - smoothstep(0.0, 0.2, edge);
    return (line * line) * line;
}

half4 main(float2 coord) {
    float t = uTime;
    // 四条方向波（方向 / 波长 / 速度 / 振幅全部照存根的实参）
    vec3 h = wave(coord, t, vec2(0.951, 0.309), 128.0, 15.0, 1.0);
    h += wave(coord, t, vec2(-0.482, 0.876), 86.0, 12.0, 0.8);
    h += wave(coord, t, vec2(0.243, -0.970), 59.0, 10.0, 0.55);
    h += wave(coord, t, vec2(-0.958, -0.287), 39.0, 8.0, 0.35);
    h *= uAmp;
    vec2 g = h.yz;

    vec2 warp = vec2(
        sin((coord.y * 0.045) + (t * 0.6)) + sin((coord.x * 0.031) - (t * 0.45)),
        cos((coord.x * 0.041) - (t * 0.5)) + cos((coord.y * 0.027) + (t * 0.4))
    ) * 0.2;

    vec2 cp = ((coord / 52.0) + warp) + vec2(t * 0.021, t * 0.013) + (g * 1.6);
    float c1 = causticLayer(cp, t * 0.6);
    float c2 = causticLayer((cp * 1.71) + vec2(3.1, 7.7), (t * 0.8) + 4.0);
    float caustic = clamp(((c1 * 0.6) + (c2 * 0.25)) + ((c1 * c2) * 0.6), 0.0, 1.2);

    float a = clamp(caustic * uStrength, 0.0, 1.0);
    // 预乘 alpha 的近白（存根 causticColor = 0.90 / 0.98 / 1.0）
    return half4(vec3(0.90, 0.98, 1.0) * a, a);
}
"""

/**
 * 水面焦散层。画在卡片内侧（调用方负责 clip）。
 *
 * @param strengthLight 浅色下的强度（白卡上要抬一点才看得见）
 * @param strengthDark 深色下的强度（存根写的是 6~10%）
 */
@Composable
fun WaterCaustics(
    modifier: Modifier = Modifier,
    strengthLight: Float = 0.26f,
    strengthDark: Float = 0.09f
) {
    val dark = LocalAppColors.current.isDark
    val strength = if (dark) strengthDark else strengthLight
    val perf = LocalGlassPerf.current
    val motion = LocalAppMotion.current

    if (perf == GlassPerf.Fake) return

    // 时间在 draw 阶段读：只重绘、不重组（和卡面页那道扫光同一个规矩）。
    // ⚠️ 别在 composition 里读它 —— 每帧都会重组整张日历卡。
    val time = remember { mutableFloatStateOf(0f) }
    if (motion.enabled) {
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) {
                withFrameNanos { now -> time.floatValue = (now - start) / 1_000_000_000f }
            }
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { RuntimeShader(WATER_AGSL) }
        Canvas(modifier) {
            shader.setFloatUniform("uSize", size.width, size.height)
            shader.setFloatUniform("uTime", time.floatValue)
            shader.setFloatUniform("uAmp", 1f)
            shader.setFloatUniform("uStrength", strength)
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint().apply { this.shader = shader }
                canvas.nativeCanvas.drawRect(
                    android.graphics.Rect(0, 0, size.width.toInt(), size.height.toInt()),
                    paint
                )
            }
        }
        return
    }

    // ---- API 26~32 回落：三条正弦慢漂（v2.95 的近似，原样保留） ----
    val ink = Color.White.copy(alpha = if (dark) 0.045f else 0.28f)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = 1.2.dp.toPx()
        // 16 秒一周：把秒数折成相位
        val phase = time.floatValue / 16f * (2 * Math.PI).toFloat()
        repeat(3) { i ->
            val path = Path()
            val amp = h * (0.020f + 0.008f * i)
            val baseY = h * (0.22f + 0.26f * i)
            var x = 0f
            while (x <= w) {
                val y = baseY + sin(x / w * 5.4f + phase + i * 1.1f) * amp
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 10f
            }
            drawPath(path, ink, style = Stroke(sw))
        }
    }
}
