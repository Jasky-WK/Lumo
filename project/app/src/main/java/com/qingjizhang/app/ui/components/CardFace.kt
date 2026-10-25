package com.qingjizhang.app.ui.components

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

    NAVY("深蓝", Color(0xFF2C4A7C), Color(0xFF16273F), Color(0xFF8FB4E8)),
    INDIGO("藏青", Color(0xFF33465E), Color(0xFF1B2734), Color(0xFF9DB2C8)),
    RED("朱红", Color(0xFFB8443C), Color(0xFF71211C), Color(0xFFF0A79F)),
    WINE("酒红", Color(0xFF8A2E42), Color(0xFF4E1524), Color(0xFFE9A2B0)),
    FOREST("墨绿", Color(0xFF2E5B46), Color(0xFF16301F), Color(0xFF9FD3B6)),
    PURPLE("紫罗兰", Color(0xFF5B4A9E), Color(0xFF2E2454), Color(0xFFC2B6F0)),
    BLACK_GOLD("黑金", Color(0xFF2A2620), Color(0xFF14110D), Color(0xFFD8B36A)),
    PLATINUM("铂金", Color(0xFF9AA4B2), Color(0xFF66707E), Color(0xFFF2F5F9)),
    WECHAT("微信绿", Color(0xFF2C9E5E), Color(0xFF146B3C), Color(0xFFA8E7C3)),
    ALIPAY("支付宝蓝", Color(0xFF2B7FE0), Color(0xFF14509E), Color(0xFFA9CBF5)),
    STORED("储值金", Color(0xFFB98A3E), Color(0xFF74521F), Color(0xFFF2D79B));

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
    modifier: Modifier = Modifier
) {
    val paint = cardPaintOf(account)
    val shape = RoundedCornerShape(Radius.pill)
    Box(
        modifier
            .fillMaxWidth()
            .height(172.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(paint.start, paint.end)))
    ) {
        // 右上角柔光：两层半透明圆，制造"卡面反光"的层次
        Box(
            Modifier
                .size(190.dp)
                .offset(x = 118.dp, y = (-70).dp)
                .background(paint.sheen.copy(alpha = 0.10f), CircleShape)
        )
        Box(
            Modifier
                .size(120.dp)
                .offset(x = 152.dp, y = (-34).dp)
                .background(paint.sheen.copy(alpha = 0.07f), CircleShape)
        )

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    account.name,
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.96f),
                    maxLines = 1
                )
                // 芯片：一块小圆角矩形，只是装饰，不是任何真实卡信息
                Box(
                    Modifier
                        .size(width = 26.dp, height = 19.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(paint.sheen.copy(alpha = 0.34f))
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                account.type,
                fontSize = TypeScale.caption,
                color = Color.White.copy(alpha = 0.62f)
            )
            Spacer(Modifier.weight(1f))
            Text(
                "¥" + Money.text(balanceCents),
                fontSize = TypeScale.hero,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            // v2.15.3：卡号只显示后 4 位，前面打码——截图分享时不会泄露完整卡号
            if (account.cardNumber.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    "•••• •••• •••• " + account.cardNumber.takeLast(4),
                    fontSize = TypeScale.caption,
                    color = Color.White.copy(alpha = 0.66f),
                    letterSpacing = 1.2.sp
                )
            }
        }
    }
}

/** 卡号分组显示：每 4 位一个空格 */
private fun formatCardNumber(raw: String): String =
    if (raw.isBlank()) "" else raw.chunked(4).joinToString(" ")

/**
 * 卡面反面（v2.15.5）：翻过来看卡号。
 *
 * 和真实卡一样：上方一条磁条、下方卡号。卡号在这里**完整显示**——
 * 正面只露后 4 位，完整信息要主动翻过来才看得到。
 */
@Composable
fun AccountCardBack(account: Account, modifier: Modifier = Modifier) {
    val paint = cardPaintOf(account)
    val shape = RoundedCornerShape(Radius.pill)
    Box(
        modifier
            .fillMaxWidth()
            .height(172.dp)
            .clip(shape)
            // 反面用反过来的渐变，翻过去时才有"换了一面"的感觉
            .background(Brush.linearGradient(listOf(paint.end, paint.start)))
    ) {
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
                Text(
                    if (account.cardNumber.isBlank()) "未填写卡号" else formatCardNumber(account.cardNumber),
                    fontSize = if (account.cardNumber.isBlank()) TypeScale.sub else 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (account.cardNumber.isBlank()) Color.White.copy(alpha = 0.55f) else Color.White,
                    fontFamily = if (account.cardNumber.isBlank()) null else FontFamily.Monospace,
                    letterSpacing = if (account.cardNumber.isBlank()) 0.sp else 1.5.sp
                )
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
