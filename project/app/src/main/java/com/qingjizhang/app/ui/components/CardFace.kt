package com.qingjizhang.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.remember
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.data.Account
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money

/**
 * 账户卡面（v2.15.1）。
 *
 * 只在账户详情页顶部展示。样式由 [Account.cardStyle] 决定：
 * 0 = 自动（按账户类型 + id 推一个稳定的样式），其余为下表里的固定样式。
 *
 * 配色都是自己定的深色渐变，不走别人的视觉；卡面上的文字只有账户名 / 余额 / 类型，
 * 没有伪造的卡号或银行 logo。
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
    STORED("储值金", Color(0xFFDDB255), Color(0xFF61400F), Color(0xFFFBEBBA));

    companion object {
        /** 可选样式（不含 AUTO），用于「换卡面」的选择器 */
        val pickable: List<CardStyle> get() = values().filter { it != AUTO }

        /**
         * 把 `cardStyle` 解析成实际样式。
         *
         * 自动分配不是随机的——同一个账户每次进详情页都必须是同一张卡，
         * 否则用户会觉得"卡面在乱跳"。所以用「账户 id + 类型」做稳定映射。
         */
        fun resolve(cardStyle: Int, account: Account): CardStyle {
            if (cardStyle > 0 && cardStyle < values().size) return values()[cardStyle]
            val name = account.type + account.name
            val byType = when {
                name.contains("信用") || name.contains("贷记") -> RED
                name.contains("储值") || name.contains("预付") -> STORED
                name.contains("微信") -> WECHAT
                name.contains("支付宝") -> ALIPAY
                name.contains("现金") || name.contains("钱包") -> FOREST
                name.contains("电子") || name.contains("网络") || name.contains("支付") -> ALIPAY
                name.contains("储蓄") || name.contains("借记") || name.contains("银行") -> NAVY
                else -> null
            }
            if (byType != null) {
                // 同类型里有多个账户时错开一下，避免一屏全是同一张卡
                val pool = values().filter {
                    it != AUTO && it != byType &&
                        when (byType) {
                            RED -> it in listOf(RED, WINE, BLACK_GOLD)
                            NAVY -> it in listOf(NAVY, INDIGO, PLATINUM)
                            ALIPAY -> it in listOf(ALIPAY, WECHAT, INDIGO)
                            FOREST -> it in listOf(FOREST, STORED, PLATINUM)
                            else -> false
                        }
                }
                if (pool.isEmpty()) return byType
                return if (account.id % 3 == 0L) pool[(account.id % pool.size).toInt()] else byType
            }
            val pool = listOf(NAVY, INDIGO, FOREST, PURPLE, WINE, STORED, PLATINUM)
            return pool[(account.id % pool.size).toInt()]
        }
    }
}

/**
 * 一张卡面实际用的三色（起点、终点、高光）。
 * 预设样式和自定义色都归一到这个结构，渲染层不用关心来源。
 */
/**
 * 卡面纹理（v2.15.15）。
 *
 * 纯渐变会让卡面显得"平"，加一层 8~10% 的白色纹理就有了材质感——
 * 真实银行卡的哑光/织物/金属纹，本质上就是这个。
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

/**
 * 账户详情页顶部的卡面。
 *
 * 布局：渐变底 + 右上角柔光圆 + 芯片 + 账户名 / 类型 / 余额。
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
    val shape = RoundedCornerShape(Radius.pill)

    // v2.15.16：有自定义卡面图就显示图，没有才用渐变+纹理
    val appCtx = LocalContext.current
    val cardImage by produceState<android.graphics.Bitmap?>(null, account.cardImagePath, account.id) {
        value = if (account.cardImagePath.isBlank()) null
        else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.qingjizhang.app.data.CardImageStore.load(appCtx, account.cardImagePath)
        }
    }

    // v2.15.15：进页面时扫一道高光，让卡面看起来是"亮"的
    val shine = remember { Animatable(-1.2f) }
    LaunchedEffect(account.id) {
        shine.snapTo(-1.2f)
        shine.animateTo(1.2f, tween(durationMillis = 1500, easing = LinearEasing))
    }

    // v2.49.0 · A1 金属厚边：卡片不再是「一张贴纸」，而是有薄薄一层侧边。
    //
    // 做法是自己画一层**错位的暗色卡片**垫在卡面底下（档案 04 §6.1 的 `z = ±0.8` 思路）：
    // 层层递进叠 6 片，越远的越暗越透明，露出来的那条边就是「厚度」。
    // 厚度方向跟着倾斜走 —— 手机往右倾，边就从左边露出来，和真卡在手里的观感一致。
    //
    // v2.51.0：黑边收细。原来错位 7dp + 底边 1.6dp，叠出来是一圈明显的粗黑框，
    // 像卡面「镶了边」而不是「有厚度」；错位减到 3dp、底边 0.7dp，
    // 现在只在倾侧时隐约看到一线侧边。
    // ⚠️ `drawBehind` 必须写在 `clip` **之前**：写在后面前就被裁进卡片里，边永远看不到。
    val tiltX = if (tilt != null && tilt.available) tilt.x else 0f
    val tiltY = if (tilt != null && tilt.available) tilt.y else 0f

    Box(
        modifier
            .fillMaxWidth()
            // v2.15.16：按真实银行卡比例。之前写死 178dp，在 360dp 宽的屏幕上
            // 比例是 2.02:1（明显偏扁），现在用 aspectRatio 保证任何屏幕都是 1.586:1
            .aspectRatio(1.586f)
            .drawBehind {
                val edgeColor = lerp(paint.end, Color.Black, 0.55f)
                val far = 6
                for (k in far downTo 1) {
                    val f = k / far.toFloat()
                    drawRoundRect(
                        color = edgeColor.copy(alpha = 0.85f * f * f),
                        topLeft = Offset(
                            x = tiltX * 3.dp.toPx() * f,
                            y = tiltY * 3.dp.toPx() * f + 0.7.dp.toPx() * f
                        ),
                        size = size,
                        cornerRadius = CornerRadius(
                            Radius.pill.toPx() * 0.92f,
                            Radius.pill.toPx() * 0.92f
                        )
                    )
                }
            }
            .clip(shape)
            .background(Brush.linearGradient(listOf(paint.start, paint.end)))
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
            // v2.15.18：自定义卡面也叠一层纹理，和渐变卡保持一致
            Canvas(Modifier.matchParentSize()) { drawCardTexture(texture, Color.White) }
        } else {
            // ① 纹理：让纯渐变有材质感
            Canvas(Modifier.matchParentSize()) { drawCardTexture(texture, paint.sheen) }

            // ② 右上角柔光：两层叠加，制造卡面的球面感
            Box(
                Modifier
                    .size(200.dp)
                    .offset(x = 118.dp, y = (-76).dp)
                    .background(paint.sheen.copy(alpha = 0.09f), CircleShape)
            )
            Box(
                Modifier
                    .size(124.dp)
                    .offset(x = 152.dp, y = (-38).dp)
                    .background(paint.sheen.copy(alpha = 0.06f), CircleShape)
            )
        }

        // ③ 光泽：进场扫一道 + 常态跟手的全息高光（v2.23.0）+ 箔光（v2.44.0）
        Canvas(Modifier.matchParentSize()) {
            drawShine(shine.value)
            if (tilt != null && tilt.available) {
                drawHoloPointer(tilt.x, tilt.y)
                // v2.44.0：虹彩箔光。必须画在白色高光之后 —— 箔是「金属表面的彩膜」，
                // 逻辑上盖在漫反射之上；反过来会让卡片看起来像蒙了层塑料纸
                drawHoloFoil(tilt.x, tilt.y)
            }
        }

        // ④ 内容：账户名与卡号尾号同行，余额做主角，类型收在底部
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // v2.49.0 · A3：长名字等比缩字号。
                // 以前 12.5sp 定死 + 省略号，「招商银行信用卡（尾号8842）」会变成
                // 「招商银行信用卡（尾…」—— 卡面上最重要的身份信息被裁掉一半。
                // 按字数分档降字号，比省略号体面：字小一点但读得全。
                Text(
                    account.name,
                    fontSize = when (account.name.length) {
                        in 0..9 -> 12.5f
                        in 10..13 -> 11.5f
                        in 14..18 -> 10f
                        else -> 9f
                    }.sp,
                    letterSpacing = 0.6.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(10.dp))
                Spacer(Modifier.weight(1f))
                if (account.cardNumber.isNotBlank()) {
                    Text(
                        "•• " + account.cardNumber.takeLast(4),
                        fontSize = 12.5.sp,
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            CardChip()
            Spacer(Modifier.weight(1f))
            Text(
                "¥" + Money.text(balanceCents),
                fontSize = 34.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.6).sp,
                color = Color.White
            )
            Spacer(Modifier.height(3.dp))
            Text(
                account.type,
                fontSize = 11.sp,
                letterSpacing = 0.4.sp,
                color = Color.White.copy(alpha = 0.45f)
            )
        }
    }
}

/** 金色芯片：渐变底 + 触点刻线 */
@Composable
private fun CardChip(modifier: Modifier = Modifier) {
    Canvas(modifier.size(38.dp, 27.dp)) {
        val r = 5.dp.toPx()
        drawRoundRect(
            brush = Brush.linearGradient(
                listOf(Color(0xFFF8E4AC), Color(0xFFD9B35F), Color(0xFF9A742A))
            ),
            cornerRadius = CornerRadius(r, r)
        )
        val line = Color(0xFF7A5E22).copy(alpha = 0.5f)
        val sw = 1.1.dp.toPx()
        drawLine(line, Offset(size.width * 0.16f, size.height / 3f), Offset(size.width * 0.84f, size.height / 3f), sw)
        drawLine(line, Offset(size.width * 0.16f, size.height * 2f / 3f), Offset(size.width * 0.84f, size.height * 2f / 3f), sw)
        drawLine(line, Offset(size.width / 2f, size.height * 0.12f), Offset(size.width / 2f, size.height * 0.88f), sw)
    }
}

/**
 * 纹理绘制。透明度压到 9%——再高就会盖住文字，再低就看不出来。
 */
private fun DrawScope.drawCardTexture(kind: CardTexture, tint: Color) {
    val c = tint.copy(alpha = 0.09f)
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

/** 光泽：一条横向的白色渐变带，从左侧扫到右侧 */
private fun DrawScope.drawShine(pos: Float) {
    if (pos < -1f || pos > 1f) return
    val band = size.width * 0.45f
    val cx = -band + (size.width + band * 2f) * ((pos + 1f) / 2f)
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.15f), Color.Transparent),
            startX = cx - band,
            endX = cx + band
        ),
        topLeft = Offset.Zero,
        size = size
    )
}

/**
 * 全息高光（v2.23.0）：跟着设备倾斜走的反光点。
 *
 * 和 [drawShine] 的分工：扫光是「进场一次」的仪式感，这个是「常态」的材质感——
 * 手机往左倾，亮部往左跑，卡面才像一张有厚度的箔卡而不是一张贴图。
 *
 * 两个光斑叠加：
 * - 大光斑（半径 0.62 宽）负责整体明暗转移，透明度很低（0.13 → 0），只做氛围；
 * - 小光斑（半径 0.16 宽）是真正的「镜面反射点」，稍亮一点（0.22），让边缘有锐度。
 *
 * 位置映射照档案 04 §6.5 的 pointer 公式：中心 0.5 / 0.38，偏移幅度 0.3。
 */
private fun DrawScope.drawHoloPointer(tx: Float, ty: Float) {
    val cx = size.width * (0.5f + tx * 0.30f)
    val cy = size.height * (0.38f - ty * 0.30f)

    val big = size.width * 0.62f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.13f),
                Color.White.copy(alpha = 0.05f),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = big
        ),
        radius = big,
        center = Offset(cx, cy)
    )

    val small = size.width * 0.16f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(cx, cy),
            radius = small
        ),
        radius = small,
        center = Offset(cx, cy)
    )
}

// ---- v2.44.0：全息箔光（iridescent foil）----

/** 箔光的四段色：紫 / 青 / 金 / 粉。真实箔膜是薄膜干涉，色相随角度连续变，四段够用 */
private val FoilPurple = Color(0xFFB18CFF)
private val FoilCyan = Color(0xFF7FE3E0)
private val FoilGold = Color(0xFFFFD98E)
private val FoilPink = Color(0xFFFF9EB5)

/**
 * 卡面虹彩箔光：一道斜向的彩虹带，跟着倾斜方向移动、倾斜越大越明显。
 *
 * 和上面的 [drawHoloPointer] 是两个东西：
 * - 白色高光是**漫反射**（球面感，永远在朝向你的那一侧更亮）；
 * - 箔光是**薄膜干涉**（只在斜看时出现，颜色随角度扫过紫→青→金）。
 *
 * 实现上就是一条 [Brush.linearGradient]：方向和中心都由 (tx, ty) 决定，
 * 中部色 stops 用四段虹彩、两端透明，所以看不出「一条带子」的边界。
 *
 * 强度用 `hypot(tx,ty)` 而不是 cos⁴：箔光恰恰在**倾斜时**最明显，
 * 正对（0 倾斜）时几乎不可见 —— 用 cos⁴ 会反过来，平放时满屏彩虹，像贴纸。
 */
private fun DrawScope.drawHoloFoil(tx: Float, ty: Float) {
    val mag = kotlin.math.sqrt(tx * tx + ty * ty).coerceIn(0f, 1f)
    // 死区：手没动时 mag 可能停在 0.01 上下，一直被重组重绘没意义
    if (mag < 0.03f) return

    // 倾斜方向 → 扫光方向。dx/dy 至少留一点分量，免得只剩水平/垂直两种死板方向
    val dirX = (if (tx >= 0f) 1f else -1f) * (0.55f + 0.45f * kotlin.math.abs(tx))
    val dirY = (if (ty >= 0f) 1f else -1f) * (0.55f + 0.45f * kotlin.math.abs(ty))
    val hw = size.width * 0.62f
    val hh = size.height * 0.82f
    // 光带跟着倾斜平移，但只走半张卡的距离，太多会像图层错位
    val shiftX = tx * size.width * 0.12f
    val shiftY = ty * size.height * 0.12f
    val from = Offset(size.width * 0.5f - dirX * hw + shiftX, size.height * 0.5f - dirY * hh + shiftY)
    val to = Offset(size.width * 0.5f + dirX * hw + shiftX, size.height * 0.5f + dirY * hh + shiftY)

    drawRect(
        brush = Brush.linearGradient(
            colorStops = arrayOf(
                0.00f to Color.Transparent,
                0.26f to FoilPurple.copy(alpha = 0.10f * mag),
                0.44f to FoilCyan.copy(alpha = 0.16f * mag),
                0.58f to FoilGold.copy(alpha = 0.14f * mag),
                0.74f to FoilPink.copy(alpha = 0.09f * mag),
                1.00f to Color.Transparent
            ),
            start = from,
            end = to
        )
    )

    // 镜面亮带：一条更窄更亮的白线，压在虹彩中间。
    // 少了它，虹彩看着像「彩色雾气」；有了它才像金属箔被光扫过的那道亮边。
    val bandFrom = Offset(
        size.width * 0.5f - dirX * hw * 0.34f + shiftX,
        size.height * 0.5f - dirY * hh * 0.34f + shiftY
    )
    val bandTo = Offset(
        size.width * 0.5f + dirX * hw * 0.34f + shiftX,
        size.height * 0.5f + dirY * hh * 0.34f + shiftY
    )
    drawRect(
        brush = Brush.linearGradient(
            colorStops = arrayOf(
                0.00f to Color.Transparent,
                0.42f to Color.White.copy(alpha = 0.05f * mag),
                0.52f to Color.White.copy(alpha = 0.16f * mag),
                0.62f to Color.White.copy(alpha = 0.05f * mag),
                1.00f to Color.Transparent
            ),
            start = bandFrom,
            end = bandTo
        )
    )
}

/** 卡号分组显示：每 4 位一个空格 */private fun formatCardNumber(raw: String): String =
    if (raw.isBlank()) "" else raw.chunked(4).joinToString(" ")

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
    val shape = RoundedCornerShape(Radius.pill)

    // v2.15.18：反面也有扫光，和正面同一套
    val shine = remember { Animatable(-1.2f) }
    LaunchedEffect(account.id) {
        shine.snapTo(-1.2f)
        shine.animateTo(1.2f, tween(durationMillis = 1500, easing = LinearEasing))
    }

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1.586f)
            .clip(shape)
            // 反面用反过来的渐变，翻过去时才有"换了一面"的感觉
            .background(Brush.linearGradient(listOf(paint.end, paint.start)))
    ) {
        // 纹理（与正面一致）
        Canvas(Modifier.matchParentSize()) { drawCardTexture(texture, paint.sheen) }
        // 右上角柔光
        Box(
            Modifier
                .size(190.dp)
                .offset(x = 120.dp, y = (-74).dp)
                .background(paint.sheen.copy(alpha = 0.07f), CircleShape)
        )
        // 扫光 + 跟手的全息高光（反面和正面同一套）
        Canvas(Modifier.matchParentSize()) {
            drawShine(shine.value)
            if (tilt != null && tilt.available) {
                drawHoloPointer(if (mirrorTiltX) -tilt.x else tilt.x, tilt.y)
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(vertical = 16.dp)
        ) {
            // 磁条：真实卡片背面顶部那条黑带
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .background(Color.Black.copy(alpha = 0.55f))
            )
            Spacer(Modifier.weight(1f))
            Column(Modifier.padding(horizontal = 18.dp)) {
                if (account.cardNumber.isBlank()) {
                    Text(
                        "未填写卡号",
                        fontSize = TypeScale.sub,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.55f)
                    )
                } else {
                    // v2.49.0 · A2：翻到背面时卡号「解锁」—— 分块错峰，逐字符从乱码落定。
                    // 档案 04 §6.2 的做法（((t/32) + i*7 + c*3) % 10）。纯装饰，但它是
                    // 「这是一张真卡」的最后一个暗示；末四位永远明文，和正面一致。
                    CardNumberUnlock(account.cardNumber)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "卡号只存在这台手机上",
                    fontSize = TypeScale.caption,
                    color = Color.White.copy(alpha = 0.5f)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                account.type,
                fontSize = TypeScale.caption,
                color = Color.White.copy(alpha = 0.45f),
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }
    }
}

/**
 * 背面卡号解锁动画（v2.49.0 · A2）。
 *
 * 每 4 位一块，块与块之间错峰 90ms，块内逐字符再错一点；末 4 位永远明文（与正面一致，
 * 也让用户在动画结束前就能核对尾号）。乱码用 `((t*34) + i*7 + c*3) % 10` 生成 ——
 * 和档案 04 里的公式同一个思路：确定性、不引 Random，重进页面看到的动画每次一样。
 */
@Composable
private fun CardNumberUnlock(raw: String) {
    val formatted = remember(raw) { formatCardNumber(raw) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(formatted) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 820, easing = LinearEasing))
    }
    val p = progress.value
    val chars = remember(formatted) { formatted.toList() }
    val seed = (p * 34f).toInt()
    Row(verticalAlignment = Alignment.CenterVertically) {
        chars.forEachIndexed { i, ch ->
            if (ch == ' ') {
                Spacer(Modifier.width(7.dp))
            } else {
                val block = i / 5
                val settle = 0.24f + block * 0.12f + (i % 5) * 0.02f
                val isTail = i >= chars.size - 4
                val shown = if (isTail || p >= settle) ch
                else '0' + ((seed + i * 7 + ch.code * 3) % 10)
                Text(
                    shown.toString(),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isTail || p >= settle) Color.White else Color.White.copy(alpha = 0.72f),
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.sp
                )
            }
        }
    }
}
