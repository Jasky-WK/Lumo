package com.qingjizhang.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import android.graphics.Paint
import android.graphics.Typeface
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.LocalAppColors
import com.qingjizhang.app.ui.theme.rememberCardFoilShader
import com.qingjizhang.app.ui.theme.drawCardFoil
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.util.Money
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 账户卡面（v2.15.1 起；**v2.52.0 按厘米记账重绘**）。
 *
 * 样式由 [Account.cardStyle] 决定：
 * 0 = 自动（按账户类型 + id 推一个稳定的样式），其余为下表里的固定样式。
 *
 * ## v2.52.0 · 为什么重绘
 * 旧卡面是自己凑的「渐变 + 纹理 + 柔光圆 + 扫光」，用户原话「太丑了，
 * 完全抄袭厘米记账的卡面就好」。这版把档案 04 §6 的**全部数学**落地：
 * - 设计坐标系 **380 × 239.6**（银行卡比例 1.586），所有文字坐标
 *   按 §6.9 的表写死在这个坐标系里，统一乘 `scale = 宽 / 380`；
 * - 透视投影焦距 **1100**、卡片厚度 **±0.8** 设计单位，侧边金属条按 §6.9 的
 *   逐段亮度公式着色（顶边亮、底边暗），倾斜自适应 `accountCardProjectionFit`；
 * - 箔光四件套照 §6.6：四段底色 + 七色光谱带（`alpha = 0.6 × shimmer`）+
 *   拉丝条纹（每 3 设计单位一条、`tanθ = 0.466`）+ 顶部高光；
 * - 卡号按 §6.7：末块永远明文，其余打码；背面翻开的逐字符解析动画
 *   （块间错峰 90ms、单块 520ms、乱码公式 `((t/32) + i×7 + c×3) % 10`）。
 *
 * 与厘米的**唯一差异**：四段底色的色相锚在本账户的卡面主色上派生
 * （[cardPaintOf]），「换卡面」功能因此保留；结构、箔光、条纹、排版、
 * 金属边全部照档案复刻。
 */
enum class CardStyle(
    val label: String,
    val start: Color,
    val end: Color,
    /** 装饰圆与芯片的高光色 */
    val sheen: Color
) {
    /** 0：自动。实际渲染时由 [resolve] 换成下面某一种 */
    AUTO("自动", Color(0xFF4C7DF0), Color(0xFF2F5BC4), Color.White),

    NAVY("深蓝", Color(0xFF31538C), Color(0xFF122036), Color(0xFF9BC0F0)),
    INDIGO("藏青", Color(0xFF3A5069), Color(0xFF141E29), Color(0xFFA8BFD6)),
    RED("朱红", Color(0xFFC94A40), Color(0xFF6E1D18), Color(0xFFF5B2AA)),
    WINE("酒红", Color(0xFF9B3450), Color(0xFF470F1F), Color(0xFFF0AEBC)),
    FOREST("墨绿", Color(0xFF2F6B4E), Color(0xFF0F2A1A), Color(0xFFA8DEC0)),
    PURPLE("紫罗兰", Color(0xFF6A55B8), Color(0xFF2A1F52), Color(0xFFCCC0F5)),
    BLACK_GOLD("黑金", Color(0xFF2E2921), Color(0xFF100D0A), Color(0xFFE0BC72)),
    PLATINUM("铂金", Color(0xFFA6B0BE), Color(0xFF5E6874), Color(0xFFF5F8FC)),
    WECHAT("微信绿", Color(0xFF1FBF75), Color(0xFF07552F), Color(0xFFB8F0D2)),
    ALIPAY("支付宝蓝", Color(0xFF2E90F5), Color(0xFF083F9A), Color(0xFFB9D8FF)),
    STORED("储值金", Color(0xFFE0C179), Color(0xFF6B4E1C), Color(0xFFFBEBBA));

    companion object {
        /** 可选样式（不含 AUTO），用于「换卡面」的选择器 */
        val pickable: List<CardStyle> get() = values().filter { it != AUTO }

        /**
         * 把 `cardStyle` 解析成实际样式。
         *
         * 自动分配不是随机的——同一个账户每次进详情页都必须是同一张卡，
         * 否则用户会觉得"卡面在乱跳"。所以用「账户 id + 类型」做稳定映射。
         *
         * v2.96.0：两类改动
         * 1. **品牌色固定**：微信、支付宝无论 id 是多少都是绿/蓝（识别度优先）；
         * 2. 其余按池**全部轮换**（原来只有 `id % 3 == 0` 才换，一屏 7 张储值卡
         *    会有 5 张同是土黄，叠在一起像同一张卡复制了 5 份）。
         */
        fun resolve(cardStyle: Int, account: Account): CardStyle {
            if (cardStyle > 0 && cardStyle < values().size) return values()[cardStyle]
            val name = account.type + account.name
            // 品牌色不轮换
            if (name.contains("微信")) return WECHAT
            if (name.contains("支付宝")) return ALIPAY

            val byType = when {
                name.contains("信用") || name.contains("贷记") -> RED
                name.contains("储值") || name.contains("预付") -> STORED
                name.contains("现金") || name.contains("钱包") -> FOREST
                name.contains("电子") || name.contains("网络") || name.contains("支付") -> ALIPAY
                name.contains("储蓄") || name.contains("借记") || name.contains("银行") -> NAVY
                else -> null
            }
            val pool: List<CardStyle>? = when (byType) {
                RED -> listOf(RED, WINE, BLACK_GOLD)
                STORED -> listOf(STORED, PLATINUM, INDIGO, PURPLE)
                NAVY -> listOf(NAVY, INDIGO, PLATINUM, FOREST)
                // 「网络账户」是个大筐（余额宝、京东、美团…），全给支付宝同款蓝就成一片
                ALIPAY -> listOf(ALIPAY, INDIGO, PURPLE)
                FOREST -> listOf(FOREST, STORED, PLATINUM)
                else -> null
            }
            if (pool != null) return pool[(account.id % pool.size).toInt()]

            val fallback = listOf(NAVY, INDIGO, FOREST, PURPLE, WINE, STORED, PLATINUM)
            return fallback[(account.id % fallback.size).toInt()]
        }
    }
}

/**
 * 卡面纹理（v2.15.15）。
 *
 * 纯渐变会让卡面显得"平"，加一层 8~10% 的白色纹理就有了材质感——
 * 真实银行卡的哑光/织物/金属纹，本质上就是这个。
 *
 * v2.52.0：卡面改按厘米复刻后，纹理从「默认就有」变成**可选叠加**
 * （拉丝条纹已经是卡面本体的一层），透明度降到 7%。
 */
enum class CardTexture { NONE, DIAG, GRID, WAVE }

/** 账户实际用的纹理：自己选过就用选的，否则按样式自动配 */
fun cardTextureOf(account: Account): CardTexture =
    if (account.cardTexture >= 0 && account.cardTexture < CardTexture.values().size) {
        CardTexture.values()[account.cardTexture]
    } else {
        defaultTextureOf(CardStyle.resolve(account.cardStyle, account))
    }

/** 每种卡面样式配一个默认纹理（将来可开放给用户自选） */
fun defaultTextureOf(style: CardStyle): CardTexture = when (style) {
    CardStyle.WECHAT, CardStyle.NAVY, CardStyle.RED, CardStyle.WINE,
    CardStyle.FOREST, CardStyle.PLATINUM, CardStyle.AUTO -> CardTexture.DIAG
    CardStyle.ALIPAY, CardStyle.INDIGO, CardStyle.BLACK_GOLD -> CardTexture.GRID
    CardStyle.STORED, CardStyle.PURPLE -> CardTexture.WAVE
}

data class CardPaint(val start: Color, val end: Color, val sheen: Color)

/**
 * 30 个常用色，给「更多颜色」用。
 *
 * 只放饱和度适中、深色底上白字能看清的颜色——太浅的（纯黄、浅绿）在卡面上
 * 白字会看不见，那种不放进来，避免用户选完发现字糊了。
 */
val CardPalette: List<Color> = listOf(
    0xFFC62828, 0xFFD32F2F, 0xFFE53935, 0xFFAD1457, 0xFFD81B60, 0xFF880E4F,
    0xFFF4511E, 0xFFEF6C00, 0xFFFB8C00, 0xFFF9A825, 0xFF9E7B10, 0xFF795548,
    0xFF2E7D32, 0xFF388E3C, 0xFF43A047, 0xFF00897B, 0xFF00695C, 0xFF1B5E20,
    0xFF0277BD, 0xFF0288D1, 0xFF1E88E5, 0xFF1565C0, 0xFF3949AB, 0xFF283593,
    0xFF5E35B1, 0xFF6A1B9A, 0xFF7B1FA2, 0xFF455A64, 0xFF37474F, 0xFF546E7A
).map { Color(it) }

/**
 * 解析账户的卡面配色：**自定义色优先**，没有才走预设样式 / 自动分配。
 *
 * 自定义色只给一个主色，渐变由程序派生：
 * 起点提亮 8%、终点压暗 32%，保证卡面有层次、白字仍然清楚。
 */
fun cardPaintOf(account: Account): CardPaint {
    val raw = account.cardColorArgb
    if (raw != 0L) {
        // 用户可能只填了 #RRGGBB（没写 alpha），补成不透明
        val argb = if (raw and 0xFF000000L == 0L) raw or 0xFF000000L else raw
        val base = Color(argb)
        return CardPaint(
            start = lerp(base, Color.White, 0.08f),
            end = lerp(base, Color.Black, 0.32f),
            sheen = Color.White
        )
    }
    val style = CardStyle.resolve(account.cardStyle, account)
    return CardPaint(style.start, style.end, style.sheen)
}

/** 列表 / 徽标用的代表色（取卡面主色，也就是渐变起点） */
fun cardAccentOf(account: Account): Color = cardPaintOf(account).start

/** 把十六进制字符串解析成 ARGB（支持 #RRGGBB / RRGGBB / #AARRGGBB）；失败返回 0 */
fun parseHexColor(text: String): Long {
    val t = text.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
    if (t.length != 6 && t.length != 8) return 0L
    val v = t.toLongOrNull(16) ?: return 0L
    return if (t.length == 6) v or 0xFF000000L else v
}

// ---- v2.52.0：厘米记账卡面规格（档案 04 §6） ----

/** 设计稿宽（所有文字坐标写死在这个坐标系里） */
private const val DESIGN_W = 380f

/**
 * 卡面宽高比 = **1.586:1**（ISO/IEC 7810 ID-1 银行卡比例）。
 *
 * v2.93 曾试过存根实测的 1.752，装机后「卡面丑得发毛」—— 卡片被压扁、内容挤在一起，
 * v2.94 回到 1.586 并**全站只留这一个比例**：详情页整卡、卡面页牌堆、卡面图裁剪框都读它。
 * ⚠️ 别再写死第二个比例；也别再用 `Deck.CardH` 单独算一套高度。
 */
const val CARD_ASPECT = 1.586f

/** 设计稿高 = 380 / 1.586 = 239.6 */
private const val DESIGN_H = DESIGN_W / CARD_ASPECT

/** 卡面宽高比 */
private const val CARD_RATIO = DESIGN_W / DESIGN_H

/** 透视焦距（档案 04 §6.3）：越大越"平"，越小透视越夸张 */
private const val FOCAL = 1100f

/** 卡片厚度（§6.3）：z = ±0.8 设计单位，用来画侧边金属条 */
private const val THICKNESS = 0.8f

/** 倾斜上限 ±14°（§6.5） */
private const val MAX_TILT_DEG = 14f

/** 圆角轮廓每角采样的段数：5 段在手机屏上已经看不出折线，再多只是白算 */
private const val ARC_STEPS = 5

/**
 * 投影自适应（§6.4）：把卡片四角投影后算"最大外扩倍数"，整体缩小 `1/maxRatio`，
 * 保证任何角度都不裁切。直接照档案里的 `accountCardProjectionFit` 移植。
 *
 * v3.0.1-beta2：`private` → `internal`，并**接到卡面自身的缩放上**。
 * 之前它只喂给金属边（`projectCardPoint`），卡片本体照样按 1.0 缩放旋转 ——
 * 倾斜到 ±14° 时四角还是会转出容器被裁掉。现在调用方（账户详情页）拿它乘进 `graphicsLayer`。
 */
internal fun cardProjectionFit(pitchDeg: Float, yawDeg: Float): Float {
    val p = Math.toRadians(pitchDeg.toDouble())
    val y = Math.toRadians(yawDeg.toDouble())
    val sp = sin(p); val cp = cos(p)
    val sy = sin(y); val cy = cos(y)
    val halfW = 190.0
    val halfH = (DESIGN_H / 2f).toDouble()   // 239.6 / 2
    var maxRatio = 1.0
    for (x in doubleArrayOf(-halfW, halfW)) {
        for (zz in doubleArrayOf(-halfH, halfH)) {
            val yProj = (zz * cy) + (x * sy * sp)
            val depth = FOCAL / (FOCAL - ((zz * sp) + ((-x) * sy * cp)))
            maxRatio = maxOf(
                maxRatio,
                maxOf(abs((x * cp) * depth) / halfW, abs(yProj * depth) / halfH)
            )
        }
    }
    return (1.0 / maxRatio).toFloat()
}

/**
 * 针孔相机投影（§6.3）：设计坐标 (x, y, z) → 屏幕像素。
 * 先绕 Y 轴（yaw）再绕 X 轴（pitch）旋转，深度进分母得到透视缩放。
 */
private fun projectCardPoint(
    x: Float, y: Float, z: Float,
    yawRad: Double, pitchRad: Double,
    fit: Float, scale: Float, cx: Float, cy: Float
): Offset {
    val cw = cos(yawRad).toFloat(); val sw = sin(yawRad).toFloat()
    val cpt = cos(pitchRad).toFloat(); val spt = sin(pitchRad).toFloat()
    val x1 = x * cw + z * sw
    val z1 = -x * sw + z * cw
    val y1 = y * cpt - z1 * spt
    val z2 = y * spt + z1 * cpt
    val k = FOCAL / (FOCAL - z2)
    return Offset(cx + x1 * k * fit * scale, cy + y1 * k * fit * scale)
}

/**
 * 圆角矩形轮廓（设计坐标，屏幕 y 向下，从左上角起顺时针采样）。
 *
 * 每角 [ARC_STEPS] 段。**必须是圆角**：卡片正面是 `clip(20dp 圆角)`，
 * 背面如果按方角矩形画，正面裁掉的那四个角就会露出背面的深色 —— 就是「四周有黑色角」。
 */
private fun roundedOutline(halfW: Float, halfH: Float, r: Float): List<Offset> {
    val rr = min(r, min(halfW, halfH))
    val pts = ArrayList<Offset>(4 * (ARC_STEPS + 1))
    fun arc(cx: Float, cy: Float, fromDeg: Float, toDeg: Float) {
        for (i in 0..ARC_STEPS) {
            val a = Math.toRadians((fromDeg + (toDeg - fromDeg) * i.toFloat() / ARC_STEPS).toDouble())
            pts.add(Offset(cx + (rr * cos(a)).toFloat(), cy + (rr * sin(a)).toFloat()))
        }
    }
    // 屏幕坐标 y 向下：180° → 270° 是左上角那一段（从左边中点走到上边中点）
    arc(-halfW + rr, -halfH + rr, 180f, 270f)
    arc(halfW - rr, -halfH + rr, 270f, 360f)
    arc(halfW - rr, halfH - rr, 0f, 90f)
    arc(-halfW + rr, halfH - rr, 90f, 180f)
    return pts
}

/**
 * 金属厚边（§6.3 + §6.9）：卡片是一块有厚度的圆角板 —— 画背面（z = -0.8，压暗），
 * 再沿轮廓**逐段挤出**侧边，亮度按档案公式分段算：
 * `p = clamp(((x1+x2)/760)·0.18 − ((y1+y2)/479.19)·0.25 + 0.68, 0.4, 0.9)`，
 * 侧边取近白的银色 `rgb(0.96p, 0.98p, p)` —— 顶边亮、底边暗，才是金属。
 *
 * v2.52.1 两处修正：
 * 1. 轮廓从「方角四边形」改成**和正面同一个 20dp 圆角的采样路径**（黑角 bug）；
 * 2. 侧边沿轮廓每一段都挤出，不再只画 4 条直边 —— 圆角处也就没有豁口；
 *    也去掉了法线剔除：朝背面的那些侧边本来就会被上面的正面盖住，不用挑。
 *
 * ⚠️ 必须在 `clip` **之前**画（`drawBehind`）：写在后面前就被裁进卡片里，边永远看不到。
 * 平放时（无倾斜）背面的投影只比正面小 0.07%、侧边宽约 0.3px，自然隐身。
 */
private fun DrawScope.drawCardMetalEdge(
    paint: CardPaint,
    yawDeg: Float, pitchDeg: Float,
    scale: Float
) {
    val hw = DESIGN_W / 2f
    val hh = DESIGN_H / 2f
    val yaw = Math.toRadians(yawDeg.toDouble())
    val pitch = Math.toRadians(pitchDeg.toDouble())
    val fit = cardProjectionFit(pitchDeg, yawDeg)
    val cx = size.width / 2f
    val cy = size.height / 2f
    fun proj(x: Float, y: Float, z: Float) =
        projectCardPoint(x, y, z, yaw, pitch, fit, scale, cx, cy)

    // 圆角半径取卡片正面的 clip 半径（Radius.pill），换算回设计坐标
    val outline = roundedOutline(hw, hh, Radius.pill.toPx() / scale)

    // 背面：整块压暗，倾侧时从侧边露出来
    val back = Path()
    outline.forEachIndexed { i, p ->
        val q = proj(p.x, p.y, -THICKNESS)
        if (i == 0) back.moveTo(q.x, q.y) else back.lineTo(q.x, q.y)
    }
    back.close()
    drawPath(back, lerp(paint.end, Color.Black, 0.55f))

    // 侧边：每段轮廓挤出一个四边形（前棱 z=+0.8 → 背棱 z=-0.8）
    val side = Path()
    for (i in outline.indices) {
        val a = outline[i]
        val b = outline[(i + 1) % outline.size]
        val p = (
            ((a.x + b.x) / (DESIGN_W * 2f)) * 0.18f
                - ((a.y + b.y) / (DESIGN_H * 2f)) * 0.25f + 0.68f
            ).coerceIn(0.4f, 0.9f)
        side.reset()
        val fa = proj(a.x, a.y, THICKNESS); side.moveTo(fa.x, fa.y)
        val fb = proj(b.x, b.y, THICKNESS); side.lineTo(fb.x, fb.y)
        val bb = proj(b.x, b.y, -THICKNESS); side.lineTo(bb.x, bb.y)
        val ba = proj(a.x, a.y, -THICKNESS); side.lineTo(ba.x, ba.y)
        side.close()
        drawPath(side, Color(0.96f * p, 0.98f * p, p))
    }
}

/**
 * 四段底色：**全部从账户主色派生**（v2.96.0 修正）。
 *
 * ⚠️ 原来第 1/2/3 段各自混了 `#8A9AFF` / `#3D8EFF` / `#9BE7FF` —— 那是厘米那张
 * 蓝卡的结构，色相锚死成蓝青紫。套到别的卡上是灾难：
 * 储值金 `#DDB255` 混 40% 青 → 灰绿；朱红 `#C94A40` 混 55% 蓝紫 → 发紫。
 * 一屏十几张卡同时被灌一层蓝，看着就是「脏」—— 截图里那些说不清颜色的土黄卡就是这么来的。
 *
 * 现在只做主色的明暗：左上提亮 → 主色 → 过渡 → 右下压深。
 * 这是真实银行卡的样子（一张卡一个色系），也是存根卡面的样子。
 */
private fun baseBrushOf(paint: CardPaint, size: Size, reversed: Boolean = false): Brush {
    val stops = arrayOf(
        0.00f to lerp(paint.start, Color.White, 0.16f),
        0.40f to paint.start,
        0.74f to lerp(paint.start, paint.end, 0.62f),
        1.00f to paint.end
    )
    return Brush.linearGradient(
        *stops,
        start = if (reversed) Offset(size.width, size.height) else Offset.Zero,
        end = if (reversed) Offset.Zero else Offset(size.width, size.height)
    )
}

/**
 * 卡面的「箔光四件套」唯一入口（v2.90.0）。
 *
 * 原本这五行只写在 [AccountCardFace] 的 Canvas 里。账户页改成卡堆之后，
 * 46dp 的卡头和 180dp 的展开态都要画同一套材质，所以抽出来共用 —— **内核一行没改**：
 * 四段底色（§6.6）→ 可选纹理 → 七色光谱 → 拉丝条纹 → 顶部高光。
 *
 * [foil] = false 时只画底色 + 纹理 + 顶光，跳过光谱和拉丝。
 * 收起态的卡一屏八九张，每张都跑全卡光谱会叠成「彩色波浪」，
 * 账户自己的主色反而被盖掉；而且那是 8 次全卡 gradient，卡堆每帧重画扛不住。
 */
internal fun DrawScope.drawCardFaceLayers(
    paint: CardPaint,
    texture: CardTexture,
    yawDeg: Float,
    pitchDeg: Float,
    scale: Float,
    foil: Boolean = true
) {
    drawRect(baseBrushOf(paint, size))
    drawCardTexture(texture, paint.sheen)
    if (foil) {
        val shimmer = cardShimmer(yawDeg, pitchDeg)
        drawCardSpectrum(cardLightPoint(yawDeg, pitchDeg), shimmer)
        drawCardStripes(shimmer, scale)
    }
    drawCardTopLight()
}

/** 箔光强度（§6.6）：`shimmer = min(0.5, |sin θ|·0.4 + (|pitch|+|yaw|)/26) + 0.45`，永远有底噪 */
private fun cardShimmer(yawDeg: Float, pitchDeg: Float): Float {
    val s = abs(sin(Math.toRadians(yawDeg.toDouble()))) * 0.4 +
        (abs(pitchDeg) + abs(yawDeg)) / 26.0
    return (min(0.5, s) + 0.45).toFloat()
}

/** 七色光谱带（§6.6）：RGB 顺序排列，透明度 = 0.6 × shimmer */
private val SpectrumColors = listOf(
    Color(0xFFFFDD2C), Color(0xFFFFE04F), Color(0xFFFFF069), Color(0xFF7BE33C),
    Color(0xFF3CB1FF), Color(0xFF7F5BFF), Color(0xFFFF9E3C)
)

/**
 * 高光点（§6.5 的姿态输出，档案里的 `pointer`）：
 * `x = (yaw/14)·0.3 + 0.5` → 0.2~0.8，`y = 0.35 − (pitch/14)·0.3` → 0.05~0.65。
 *
 * 这是厘米箔光的**唯一驱动量**：光线在卡面上连续滑动。旧实现是用
 * `sign(tiltX)` 决定光谱方向 —— 跨过 0 的那一帧整条彩虹带左右对调，
 * 所以看着是「生硬地左变右变过去」。改成一个移动的点，从根上没有翻转这回事。
 */
private fun cardLightPoint(yawDeg: Float, pitchDeg: Float): Offset {
    val x = ((yawDeg / MAX_TILT_DEG) * 0.3f + 0.5f).coerceIn(0.2f, 0.8f)
    val y = (0.35f - (pitchDeg / MAX_TILT_DEG) * 0.3f).coerceIn(0.05f, 0.65f)
    return Offset(x, y)
}

/**
 * 光谱箔光（§6.6）：一道斜向的彩虹带，**中心钉在高光点上**、整条带子随倾斜滑过卡面；
 * 轴角只跟着轻轻转几度（±8°），绝不翻转。两端留透明，免得在卡片边缘硬切一刀。
 */
private fun DrawScope.drawCardSpectrum(light: Offset, shimmer: Float) {
    // v2.96.0：0.6 → 0.30。shimmer 最低就有 0.45，也就是说**静止的卡上也常驻一层 27% 的彩虹**。
    // 一屏十几张卡每张一道彩虹 + 拉丝，卡面主色反而被盖掉 —— 折叠态早就因为这个关掉了（foil=false），
    // 展开态还留着就变成「展开卡和收起卡是两种东西」。
    val a = 0.30f * shimmer
    if (a <= 0.001f) return
    // 高光点相对卡面中心的偏移（归一化 → 像素）；0.95 是让滑动幅度贴合卡面
    val offX = (light.x - 0.5f) * size.width * 0.95f
    val offY = (light.y - 0.35f) * size.height * 0.95f
    // 轴角：42° 基准，横向倾斜 ±8° —— 连续，跨中线也不会突变
    val rad = Math.toRadians(42.0 + (light.x - 0.5f) * 26.0)
    val ux = cos(rad).toFloat()
    val uy = sin(rad).toFloat()
    val half = kotlin.math.hypot(size.width, size.height) * 0.60f
    val cx = size.width * 0.5f + offX
    val cy = size.height * 0.5f + offY
    drawRect(
        brush = Brush.linearGradient(
            *arrayOf(
                0.00f to Color.Transparent,
                0.10f to SpectrumColors[0].copy(alpha = a),
                0.24f to SpectrumColors[1].copy(alpha = a),
                0.38f to SpectrumColors[2].copy(alpha = a),
                0.52f to SpectrumColors[3].copy(alpha = a),
                0.66f to SpectrumColors[4].copy(alpha = a),
                0.82f to SpectrumColors[5].copy(alpha = a),
                0.94f to SpectrumColors[6].copy(alpha = a),
                1.00f to Color.Transparent
            ),
            start = Offset(cx - ux * half, cy - uy * half),
            end = Offset(cx + ux * half, cy + uy * half)
        )
    )
}

/**
 * 拉丝条纹（§6.6）：每 3 设计单位一条、`tanθ = 0.466` 的斜向白线，模拟金属拉丝。
 * 301 条线合成**一个 Path 一次画完** —— 逐条 drawLine 在低端机上是掉帧源。
 */
private fun DrawScope.drawCardStripes(shimmer: Float, scale: Float) {
    // v2.96.0：透明度 0.10 → 0.06、间距 3 → 4.5 设计单位。
    // 3 单位一条在 361dp 宽的卡上密到发灰（实测约 127 条白线叠在卡面上），
    // 放大后看得见一条条细纹，再叠上纹理层就成了「脏」。
    val a = 0.06f * shimmer
    if (a <= 0.001f) return
    val path = Path()
    var i = -70
    while (i < 141) {
        val x = i * 4.5f * scale
        path.moveTo(x, 0f)
        path.lineTo(x - size.height * 0.466f, size.height)
        i++
    }
    drawPath(path, Color.White.copy(alpha = a), style = Stroke(width = 1f * scale))
}

/** 顶部高光（§6.6）：上往下渐隐的 12% 白 */
private fun DrawScope.drawCardTopLight() {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.12f), Color.Transparent),
            startY = 0f,
            endY = size.height * 0.55f
        )
    )
}

// ---------------- v2.99.0：卡面页那叠卡的材质（存根钱包卡实测） ----------------

/**
 * 卡面页那叠卡的材质。
 *
 * 存根的钱包卡只有四层，**没有彩虹、没有纹理图案**：
 * ① 135° 渐变（左上亮 → 右下深），复用 [baseBrushOf]；
 * ② 一条**左下 → 右上**的斜向高光带（宽约 40% 卡宽、白 12%）—— 塑料卡反光，不是玻璃；
 * ③ 细竖向拉丝（1px 白 5%、间距 3dp）；
 * ④ 顶部高光（白 12% 往下渐隐）。
 *
 * ## 为什么不用 [drawCardFaceLayers]
 * 那套是厘米记账的箔光四件套（七色光谱 + 斜向拉丝 + 纹理图案），**继续给账户详情页用** ——
 * 那一页只有一张卡，「炫」是对的。卡面页一屏十几张，每张一道彩虹 + 一层纹理，
 * 主色全被盖掉，就是 v2.96 装机截图里「丑得发毛」的来源。
 */
internal fun DrawScope.drawWalletCardLayers(paint: CardPaint) {
    drawRect(baseBrushOf(paint, size))
    drawWalletSheenBand()
    drawWalletBrushed()
    drawCardTopLight()
}

/** 斜向高光带：沿「左下 → 右上」轴铺一条渐变，中段 40% 卡宽是 12% 白，两端渐隐 */
private fun DrawScope.drawWalletSheenBand() {
    val axis = kotlin.math.hypot(size.width, size.height)
    val half = (size.width * 0.40f / axis) / 2f
    // 中心略偏右上（0.56）：存根那条带子不在正中，偏右上更像「光从右上来」
    val c = 0.56f
    drawRect(
        brush = Brush.linearGradient(
            0f to Color.Transparent,
            (c - half) to Color.Transparent,
            c to Color.White.copy(alpha = 0.12f),
            (c + half) to Color.Transparent,
            1f to Color.Transparent,
            start = Offset(0f, size.height),
            end = Offset(size.width, 0f)
        )
    )
}

/**
 * 细竖向拉丝：每 3dp 一条 1px 的 5% 白线。
 *
 * 存根卡面上能看到的那层「细竖纹」就是它。合成**一个 Path 一次画完** ——
 * 逐条 drawLine 在低端机上是掉帧源（这条规矩从 v2.52 的斜向拉丝沿用）。
 */
private fun DrawScope.drawWalletBrushed() {
    val step = 3.dp.toPx()
    val path = Path()
    var x = step / 2f
    while (x < size.width) {
        path.moveTo(x, 0f)
        path.lineTo(x, size.height)
        x += step
    }
    drawPath(path, Color.White.copy(alpha = 0.05f), style = Stroke(width = 1f))
}

/**
 * 卡面文字（§6.9）：设计坐标 (x, y 是**基线**) + 字号 + 粗体 + 透明度 + 最大宽。
 * 超宽**等比缩字**（不是截断）；等宽字（卡号）加一层白色投影模拟压印。
 */
private fun DrawScope.drawCardText(
    text: String,
    xD: Float, yD: Float,
    sizeD: Float,
    bold: Boolean,
    alpha: Float,
    maxWidthD: Float = Float.MAX_VALUE,
    monospace: Boolean = false,
    scale: Float
) {
    if (text.isEmpty()) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isAntiAlias = true
        color = Color.White.copy(alpha = alpha).toArgb()
        textSize = sizeD * scale
        typeface = Typeface.create(
            if (monospace) "monospace" else "sans-serif",
            if (bold) Typeface.BOLD else Typeface.NORMAL
        )
        if (measureText(text) > maxWidthD * scale) {
            textSize = (maxWidthD * scale / measureText(text)) * textSize
        }
        if (monospace) {
            setShadowLayer(0.2f * scale, 0f, 1f * scale, Color.White.copy(alpha = 0.8f).toArgb())
        }
    }
    drawIntoCanvas { it.nativeCanvas.drawText(text, xD * scale, yD * scale, paint) }
}

/** 芯片（§6.9）：(24, 72) 44 × 34 圆角 7 + 两根竖向触点线（x = 37.2 / 54.8） */
private fun DrawScope.drawCardChip(scale: Float) {
    val x = 24f * scale
    val y = 72f * scale
    val w = 44f * scale
    val h = 34f * scale
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(Color(0xFFF8E4AC), Color(0xFFD9B35F), Color(0xFF9A742A)),
            start = Offset(x, y),
            end = Offset(x + w, y + h)
        ),
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(7f * scale)
    )
    val line = Color(0xFF7A5E22).copy(alpha = 0.45f)
    val sw = 1f * scale
    drawLine(line, Offset(37.2f * scale, y), Offset(37.2f * scale, y + h), sw)
    drawLine(line, Offset(54.8f * scale, y), Offset(54.8f * scale, y + h), sw)
}

/** 卡号分块（§6.7）：≤4 位一块；否则前 4 位 + 每 4 位一组 */
private fun holoNumberBlocks(digits: String): List<String> =
    if (digits.length <= 4) listOf(digits)
    else listOf(digits.take(4)) + digits.drop(4).chunked(4)

/** 正面打码（§6.7）：**最后一块永远明文**，其余用 • 占位 */
private fun maskedCardNumber(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    if (digits.isEmpty()) return "未设置卡号"
    val blocks = holoNumberBlocks(digits)
    return blocks.mapIndexed { i, b ->
        if (i == blocks.lastIndex) b else "•".repeat(b.length)
    }.joinToString(" ")
}

/**
 * 纹理绘制。透明度压到 7%——再高就会盖住文字，再低就看不出来。
 * （v2.52.0 起它是**可选叠加**：卡面本体的拉丝条纹见 [drawCardStripes]。）
 */
private fun DrawScope.drawCardTexture(kind: CardTexture, tint: Color) {
    val c = tint.copy(alpha = 0.07f)
    val sw = 1.dp.toPx()
    when (kind) {
        CardTexture.NONE -> Unit
        CardTexture.DIAG -> {
            val step = 9.dp.toPx()
            var x = -size.height
            while (x < size.width) {
                drawLine(c, Offset(x, size.height), Offset(x + size.height, 0f), sw)
                x += step
            }
        }
        CardTexture.GRID -> {
            val step = 15.dp.toPx()
            var x = 0f
            while (x <= size.width) {
                drawLine(c, Offset(x, 0f), Offset(x, size.height), sw)
                x += step
            }
            var y = 0f
            while (y <= size.height) {
                drawLine(c, Offset(0f, y), Offset(size.width, y), sw)
                y += step
            }
        }
        CardTexture.WAVE -> {
            val step = 22.dp.toPx()
            val cx = size.width * 1.18f
            val cy = -size.height * 0.12f
            var r = size.height * 0.3f
            while (r < size.width * 1.5f) {
                drawCircle(c, radius = r, center = Offset(cx, cy), style = Stroke(width = 1.1.dp.toPx()))
                r += step
            }
        }
    }
}

/**
 * 布局（380 × 239.6 设计坐标，比例 1.586）：左上账户名 / 右上类型 / 芯片 / 打码卡号 /
 * 底部两对标签值（余额 + 信用额度，没设额度就不凑右对）/ 右下币种。
 *
 * 纵向坐标按 239.6 排：名字 40、类型 38、芯片 72、卡号 151、标签 195、数字 216。
 * ⚠️ 改 DESIGN_H 必须同步这六个值，否则底部两行会掉出卡外。
 */
@Composable
fun AccountCardFace(
    account: Account,
    balanceCents: Long,
    modifier: Modifier = Modifier,
    /** 全息卡姿态；null = 不跟手（小组件、截图等静态场景） */
    tilt: HoloTilt? = null
) {
    val paint = cardPaintOf(account)
    val texture = cardTextureOf(account)
    val shape = ContShapes.of(Radius.pill)

    // v2.15.16：有自定义卡面图就显示图，没有才用程序卡面
    val appCtx = LocalContext.current
    val cardImage by produceState<android.graphics.Bitmap?>(null, account.cardImagePath, account.id) {
        value = if (account.cardImagePath.isBlank()) null
        else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.qingjizhang.app.data.CardImageStore.load(appCtx, account.cardImagePath)
        }
    }

    // v2.52.1：传感器是按采样点跳变的（32ms 节流 + 0.2 低通），不补间就是一段段台阶；
    // 这里在帧与帧之间插值，倾斜才是连续的滑动。
    val motion = LocalAppMotion.current
    val rawX = if (tilt != null && tilt.available) tilt.x else 0f
    val rawY = if (tilt != null && tilt.available) tilt.y else 0f
    val tiltX by animateFloatAsState(rawX, motion.tilt(), label = "cardTiltX")
    val tiltY by animateFloatAsState(rawY, motion.tilt(), label = "cardTiltY")
    val yawDeg = tiltX * MAX_TILT_DEG
    val pitchDeg = tiltY * MAX_TILT_DEG

    Box(
        modifier
            .fillMaxWidth()
            // v2.15.16：按真实银行卡比例。之前写死 178dp，在 360dp 宽的屏幕上
            // 比例是 2.02:1（明显偏扁），现在用 aspectRatio 保证任何屏幕都是 1.586:1
            .aspectRatio(CARD_RATIO)
            .drawBehind {
                // 金属厚边在 clip 之前画（§6.3/§6.9）：厚度方向跟倾斜走，
                // 轮廓是圆角（跟正面同一个半径），平放时完全藏在正面底下
                val s = size.width / DESIGN_W
                drawCardMetalEdge(paint, yawDeg, pitchDeg, s)
            }
            .clip(shape)
    ) {
        val img = cardImage
        if (img != null) {
            // 自定义卡面：铺满 + 15% 黑遮罩（保证白字在任何底图上都看得清）
            Image(
                bitmap = img.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.15f))
            )
            // v2.15.18：自定义卡面也叠一层纹理，和程序卡保持一致
            Canvas(Modifier.matchParentSize()) { drawCardTexture(texture, Color.White) }
        } else {
            // 箔光四件套（§6.6）：四段底色 → 可选纹理 → 七色光谱 → 拉丝条纹 → 顶部高光。
            // v2.90.0 起抽成 drawCardFaceLayers，账户页卡堆用的是同一个入口
            //
            // v3.0.1-beta5：光谱优先走 AGSL（连续色相），跑不起来才退回七段 Canvas。
            // 两者不能同时画 —— 两层彩虹叠在一起会脏，所以 shader 可用时 foil 传 false。
            // v3.0.1-beta8：shader 改成**每张卡一个**（`rememberCardFoilShader`），
            // 共享实例在多卡同帧时会因为 uniform 被后写覆盖而串色
            val foilShader = rememberCardFoilShader()
            val light = cardLightPoint(yawDeg, pitchDeg)
            val shimmer = cardShimmer(yawDeg, pitchDeg)
            val dark = LocalAppColors.current.isDark
            Canvas(Modifier.matchParentSize()) {
                drawCardFaceLayers(
                    paint = paint,
                    texture = texture,
                    yawDeg = yawDeg,
                    pitchDeg = pitchDeg,
                    scale = size.width / DESIGN_W,
                    foil = foilShader == null
                )
                if (foilShader != null) {
                    drawCardFoil(
                        shader = foilShader,
                        lightX = light.x,
                        lightY = light.y,
                        angleDeg = yawDeg,
                        dark = dark,
                        // 与七段那版同一档厚度：0.30 × shimmer（0.135~0.285）
                        sheen = 0.30f * shimmer
                    )
                }
            }
        }

        // 文字层（§6.9 的排版坐标）
        Canvas(Modifier.matchParentSize()) {
            val s = size.width / DESIGN_W
            // 左上：账户名（17 粗体）；右上：类型（11，半透明）—— 厘米的「卡组织」位
            drawCardText(account.name, 54f, 40f, 17f, bold = true, alpha = 1.0f, maxWidthD = 210f, scale = s)
            drawCardText(account.type, 282f, 38f, 11f, bold = false, alpha = 0.5f, maxWidthD = 74f, scale = s)
            // 芯片 + 打码卡号（末块明文）
            drawCardChip(s)
            drawCardText(
                maskedCardNumber(account.cardNumber), 24f, 151f, 20f,
                bold = false, alpha = 1.0f, maxWidthD = 332f, monospace = true, scale = s
            )
            // 底部左对：余额
            drawCardText("余额", 24f, 195f, 10f, bold = false, alpha = 0.45f, scale = s)
            drawCardText(
                "¥" + Money.text(balanceCents), 24f, 216f, 15f,
                bold = true, alpha = 1.0f, maxWidthD = 156f, scale = s
            )
            // 底部右对：设了信用额度才显示（厘米的右对位），不硬凑
            val limit = account.creditLimitCents.takeIf { it > 0L }
            if (limit != null) {
                drawCardText("信用额度", 195f, 195f, 10f, bold = false, alpha = 0.45f, scale = s)
                drawCardText(
                    "¥" + Money.text(limit), 195f, 216f, 15f,
                    bold = true, alpha = 1.0f, maxWidthD = 110f, scale = s
                )
            }
            // 右下角币种（厘米同款小字）
            drawCardText("CNY", 324f, 216f, 12f, bold = false, alpha = 0.6f, maxWidthD = 32f, scale = s)
        }
    }
}

/**
 * 背面卡号「滚动解锁」（§6.7）。
 *
 * 每 4 位一块，块间错峰 90ms、单块 520ms 逐字符解析；未解析到的位置显示
 * 跳动的假数字，公式必须照档案：`((t/32) + 块序×7 + 字符序×3) % 10`
 * （确定性、不引 Random，重翻一次看到的动画每次一样）。最后一块永远明文。
 *
 * [tEq] 是等价 timeMs（= 进度 × 总时长），解析粒度照档案的 32ms 一拍。
 */
private fun DrawScope.drawCardNumberUnlock(
    digits: String,
    blocks: List<String>,
    tEq: Long,
    scale: Float
) {
    if (digits.isBlank()) {
        drawCardText("未设置卡号", 36f, 111f, 15f, bold = true, alpha = 0.45f, maxWidthD = 308f, scale = scale)
        return
    }
    val settled = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isAntiAlias = true
        color = Color.White.copy(alpha = 0.45f).toArgb()
        textSize = 15f * scale
        typeface = Typeface.create("monospace", Typeface.BOLD)
    }
    // 还没解析到的字符暗一档，动效才读得出来
    val scrambling = Paint(settled).apply {
        color = Color.White.copy(alpha = 0.28f).toArgb()
    }
    var x = 36f * scale
    val space = settled.measureText(" ")
    blocks.forEachIndexed { i, block ->
        val t = (tEq - i * 90L).coerceAtLeast(0L)
        val bp = (t / 520.0).coerceIn(0.0, 1.0).toFloat()
        block.forEachIndexed { c, ch ->
            val done = i == blocks.lastIndex || bp >= (c + 1f) / block.length
            val shown = if (done) ch
            else '0' + (((tEq / 32) + i * 7 + c * 3) % 10).toInt()
            val txt = shown.toString()
            drawIntoCanvas { it.nativeCanvas.drawText(txt, x, 111f * scale, if (done) settled else scrambling) }
            x += settled.measureText(txt)
        }
        if (i != blocks.lastIndex) x += space
    }
}

/**
 * 账户详情页顶部的卡面 · 反面（v2.52.0 按档案 04 §6.9 重绘）。
 *
 * 厘米的反面只有三样：解锁的卡号（36, 111）+ 两行 10sp 说明（203.6 / 219.6），
 * 材料与正面同一套（反向渐变 + 箔光 + 拉丝 + 金属边）。以前自己加的磁条删了。
 */
@Composable
fun AccountCardBack(
    account: Account,
    modifier: Modifier = Modifier,
    tilt: HoloTilt? = null,
    /**
     * 调用方是否把整块反面又转了 180°（现在的账户页会）。
     * 转了的话「左右」在屏幕上正好反着，高光要反向补偿，否则往右倾、亮部往左跑。
     */
    mirrorTiltX: Boolean = false
) {
    val paint = cardPaintOf(account)
    val texture = cardTextureOf(account)
    val shape = ContShapes.of(Radius.pill)

    val motion = LocalAppMotion.current
    val rawX = if (tilt != null && tilt.available) (if (mirrorTiltX) -tilt.x else tilt.x) else 0f
    val rawY = if (tilt != null && tilt.available) tilt.y else 0f
    val tiltX by animateFloatAsState(rawX, motion.tilt(), label = "backTiltX")
    val tiltY by animateFloatAsState(rawY, motion.tilt(), label = "backTiltY")
    val yawDeg = tiltX * MAX_TILT_DEG
    val pitchDeg = tiltY * MAX_TILT_DEG

    // 背面卡号解锁动画（§6.7）：进度驱动，动画结束后自动停更（不常驻每帧）。
    // 时长走动效令牌：关闭档 snap（直接给全号）、精简档压到 160ms、其余按档案时长。
    val digits = remember(account.cardNumber) {
        account.cardNumber.filter { it.isDigit() }.ifEmpty { account.cardNumber }
    }
    val blocks = remember(digits) { holoNumberBlocks(digits) }
    val totalMs = 520L + 90L * (blocks.size - 1).coerceAtLeast(0)
    val progress = remember { Animatable(0f) }
    // 时长走动效令牌（组合期读）：关闭档 snap（直接给全号）、精简档压到 160ms、其余按档案时长
    val unlockSpec = LocalAppMotion.current.quick<Float>(totalMs.toInt())
    LaunchedEffect(digits) {
        progress.snapTo(0f)
        progress.animateTo(1f, unlockSpec)
    }
    val tEq = (progress.value * totalMs).toLong()

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(CARD_RATIO)
            .drawBehind {
                val s = size.width / DESIGN_W
                drawCardMetalEdge(paint, yawDeg, pitchDeg, s)
            }
            .clip(shape)
    ) {
        Canvas(Modifier.matchParentSize()) {
            val s = size.width / DESIGN_W
            // 反面用反过来的渐变，翻过去时才有"换了一面"的感觉
            drawRect(baseBrushOf(paint, size, reversed = true))
            drawCardTexture(texture, paint.sheen)
            val shimmer = cardShimmer(yawDeg, pitchDeg)
            drawCardSpectrum(cardLightPoint(yawDeg, pitchDeg), shimmer)
            drawCardStripes(shimmer, s)
            drawCardTopLight()
            // 解锁的卡号（15 粗体、半透明、等宽）
            drawCardNumberUnlock(digits, blocks, tEq, s)
        }

        // 底部两行说明（§6.9）
        Canvas(Modifier.matchParentSize()) {
            val s = size.width / DESIGN_W
            drawCardText("卡号只存在这台手机上", 24f, 203.6f, 10f, bold = false, alpha = 0.45f, scale = s)
            drawCardText(account.type, 24f, 219.6f, 10f, bold = false, alpha = 0.45f, scale = s)
        }
    }
}
