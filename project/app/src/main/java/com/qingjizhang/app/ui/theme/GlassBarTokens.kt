package com.qingjizhang.app.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * v2.60.0 · **顶栏族玻璃的「尺寸 → 材质」令牌**。
 *
 * 以前三个调用点各写一套数：
 *
 * | 控件 | 高度 | 仿制膜 | 折射带 | 跟手光斑 |
 * |---|---|---|---|---|
 * | 总览页签条 | 44dp | 0.52 | 13dp | 0.22 |
 * | 右上角图标胶囊 | 40dp | 0.55 | 12dp（`height * 0.30`） | 0.28 |
 * | 区间胶囊 | 32dp | 0.58 | 10dp | 没传 |
 *
 * 三组数其实是有关系的，但写在三个文件里谁也看不出来，下次加一条 48dp 的控件只能靠猜。
 * 这里把它们收成两条规律：
 *
 * 1. **折射带 = 短边的 30%**。硬约束是 `refractionHeight ≤ 圆角半径`（否则折射把整个圆角吃掉，
 *    整块面积都在变形，像放大镜）；stadium 的圆角半径就是短边的一半，30% 恰好留出 20% 余量。
 *    这一条直接算出来，不进表 —— 任何高度都不会违反约束。
 * 2. **越矮越实**。高度越小，玻璃在视野里占的比例越少，越需要不透明才能「立住」；
 *    大片玻璃反而要更透，才看得见背后有东西在动。所以膜浓度随高度**单调递减**。
 *
 * 跟手光斑反向：小控件上光斑半径 = 短边 × 0.95，本身就是一小团，可以亮一点；
 * 页签条那种 360dp 长的玻璃若给 0.28，会糊出一整条白雾。
 *
 * ⚠️ 这张表只影响**仿制路径**（API<31 / 没拿到采样源 / 弹窗里的玻璃）。
 * 真折射路径的膜色由 [RegularSpec] 统一给（0.46 白），所有高度一样 ——
 * 那才是「同一块材料」该有的样子：差别应该来自背后的东西，不是来自控件有多高。
 */
data class BarGlassToken(
    /** 控件高度（stadium 的短边） */
    val height: Dp,
    /** 仿制路径的浅色膜浓度 */
    val alpha: Float,
    /** 折射带宽度（= 短边 30%，已取整到 dp） */
    val refraction: Dp,
    /** 跟手光斑强度 */
    val pointerLight: Float,
)

/**
 * 锚点表。只有这三档是**实测调过**的（三个真实控件就在这三个高度上），
 * 中间线性插值，两端按最近一段的斜率外推后夹住。
 *
 * 改动前先想清楚：这张表是「材质」不是「皮肤」，加档位要拿真机对一遍，
 * 光看数值很容易把 40dp 那颗调得比 32dp 还实。
 */
private val BarAnchors: List<BarGlassToken> = listOf(
    BarGlassToken(height = 32.dp, alpha = 0.58f, refraction = 10.dp, pointerLight = 0.30f),
    BarGlassToken(height = 40.dp, alpha = 0.55f, refraction = 12.dp, pointerLight = 0.28f),
    BarGlassToken(height = 44.dp, alpha = 0.52f, refraction = 13.dp, pointerLight = 0.22f),
)

/** 外推的兜底区间：太薄会变成一块实心白片，太厚会像没铺膜的塑料 */
private const val ALPHA_MIN = 0.48f
private const val ALPHA_MAX = 0.62f
private const val LIGHT_MIN = 0.18f
private const val LIGHT_MAX = 0.34f

/**
 * 取某个高度的玻璃参数。
 *
 * @param height 控件高度（dp）。不是 stadium 的控件也要传**短边**，
 *   因为折射带的硬约束看的是圆角半径。
 */
fun barGlassToken(height: Dp): BarGlassToken {
    val h = height.value
    val alpha: Float
    val light: Float
    when {
        // 比最薄那档还薄：按 32→40 那一段的斜率往下延，夹在 ALPHA_MAX
        h <= BarAnchors.first().height.value -> {
            val seg = segmentAt(0)
            val t = (h - seg.a.height.value) / (seg.b.height.value - seg.a.height.value)
            alpha = lerp(seg.a.alpha, seg.b.alpha, t)
            light = lerp(seg.a.pointerLight, seg.b.pointerLight, t)
        }
        // 比最厚那档还厚：按 40→44 的斜率继续变透
        h >= BarAnchors.last().height.value -> {
            val seg = segmentAt(BarAnchors.size - 2)
            val t = (h - seg.a.height.value) / (seg.b.height.value - seg.a.height.value)
            alpha = lerp(seg.a.alpha, seg.b.alpha, t)
            light = lerp(seg.a.pointerLight, seg.b.pointerLight, t)
        }
        else -> {
            val base = BarAnchors.indexOfLast { it.height.value <= h }.coerceIn(0, BarAnchors.size - 2)
            val seg = segmentAt(base)
            val t = (h - seg.a.height.value) / (seg.b.height.value - seg.a.height.value)
            alpha = lerp(seg.a.alpha, seg.b.alpha, t)
            light = lerp(seg.a.pointerLight, seg.b.pointerLight, t)
        }
    }
    return BarGlassToken(
        height = height,
        alpha = alpha.coerceIn(ALPHA_MIN, ALPHA_MAX),
        // 30% 取整：32→10、40→12、44→13，和当初手调的那三个值一字不差
        refraction = (h * 0.30f).roundToInt().coerceAtLeast(1).dp,
        pointerLight = light.coerceIn(LIGHT_MIN, LIGHT_MAX)
    )
}

private class Segment(val a: BarGlassToken, val b: BarGlassToken)

private fun segmentAt(index: Int) = Segment(BarAnchors[index], BarAnchors[index + 1])

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
