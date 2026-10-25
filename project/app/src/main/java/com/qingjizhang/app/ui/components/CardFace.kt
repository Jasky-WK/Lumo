package com.qingjizhang.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    val style = CardStyle.resolve(account.cardStyle, account)
    val shape = RoundedCornerShape(Radius.pill)
    Box(
        modifier
            .fillMaxWidth()
            .height(172.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(style.start, style.end)))
    ) {
        // 右上角柔光：两层半透明圆，制造"卡面反光"的层次
        Box(
            Modifier
                .size(190.dp)
                .offset(x = 118.dp, y = (-70).dp)
                .background(style.sheen.copy(alpha = 0.10f), CircleShape)
        )
        Box(
            Modifier
                .size(120.dp)
                .offset(x = 152.dp, y = (-34).dp)
                .background(style.sheen.copy(alpha = 0.07f), CircleShape)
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
                        .background(style.sheen.copy(alpha = 0.34f))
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
        }
    }
}
