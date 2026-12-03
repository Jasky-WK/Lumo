package com.qingjizhang.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalSubtitleStyle
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.PrimaryBg
import com.qingjizhang.app.ui.theme.PrimaryText
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.SubtitleStyle
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 小标题（v2.61.0）：按 [SubtitleStyle] 渲染成四种样子之一。
 *
 * 只负责「标题 + 计数 + 右侧内容」，不管外边距 —— 调用方（SectionTitle / 账户分组 / 设置分组）
 * 各自的行高和 padding 差别很大，统一进这里会互相打架。
 *
 * @param sup 计数或修饰，如账户分组的 `(3)`。衬线样式会把它做成上标
 * @param trailing 右侧内容（金额、箭头、说明文字）。为 null 时，[SubtitleStyle.TAG] 的细线会占满剩余宽度
 */
@Composable
fun SubtitleTitle(
    text: String,
    modifier: Modifier = Modifier,
    sup: String? = null,
    /** 紧凑档：设置页的分组标题用（11sp 那一档），四套各缩一档 */
    dense: Boolean = false,
    trailing: (@Composable () -> Unit)? = null
) {
    val style = LocalSubtitleStyle.current
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        when (style) {
            SubtitleStyle.LINE -> {
                // 竖线用「上浓下淡」的渐变，底部化进背景里 —— 齐头齐尾的实线会把标题框死
                Box(
                    Modifier
                        .width(if (dense) 2.dp else 3.dp)
                        .height(if (dense) 11.dp else 15.dp)
                        .clip(ContShapes.of(2.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Primary, Primary.copy(alpha = 0f))
                            )
                        )
                )
                Spacer(Modifier.width(if (dense) 6.dp else 8.dp))
                Text(
                    text,
                    fontSize = if (dense) TypeScale.body else TypeScale.title,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    color = Ink
                )
                if (sup != null) {
                    Spacer(Modifier.width(4.dp))
                    Text(sup, fontSize = TypeScale.caption, fontWeight = FontWeight.SemiBold, color = Sub)
                }
            }

            SubtitleStyle.TAG -> {
                Text(
                    text,
                    fontSize = TypeScale.caption,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = if (dense) 1.3.sp else 1.6.sp,
                    color = Sub2
                )
                if (sup != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(sup, fontSize = TypeScale.caption, color = Sub)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Ink.copy(alpha = 0.10f), Color.Transparent)
                            )
                        )
                )
            }

            SubtitleStyle.SERIF -> {
                Text(
                    text,
                    fontFamily = FontFamily.Serif,
                    fontSize = if (dense) TypeScale.body else TypeScale.title,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp,
                    color = Ink
                )
                if (sup != null) {
                    // 上标：抬到基线上方，字号降到 9sp。用 padding 抬而不是 offset —— offset 不占位，
                    // 下一行的细线会压到它头上
                    Text(
                        sup,
                        fontSize = TypeScale.caption,
                        fontWeight = FontWeight.Bold,
                        color = Primary,
                        modifier = Modifier.padding(start = 3.dp, bottom = 8.dp)
                    )
                }
            }

            SubtitleStyle.CHIP -> {
                Box(
                    Modifier
                        .clip(ContShapes.pill())
                        .background(PrimaryBg)
                        .padding(horizontal = if (dense) 8.dp else 10.dp, vertical = if (dense) 2.dp else 3.dp)
                ) {
                    Text(
                        text,
                        fontSize = if (dense) TypeScale.caption else TypeScale.body,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryText
                    )
                }
                if (sup != null) {
                    Spacer(Modifier.width(5.dp))
                    Text(sup, fontSize = TypeScale.caption, color = Sub)
                }
            }
        }

        if (trailing != null) {
            // TAG 的细线已经把中间吃掉了，再塞 weight 会把线压没
            if (style != SubtitleStyle.TAG) Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}
