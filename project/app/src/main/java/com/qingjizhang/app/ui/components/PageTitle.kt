package com.qingjizhang.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalAppColors
import com.qingjizhang.app.ui.theme.LocalTitleStyle
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.TitleStyle
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 顶栏标题（v2.58.0）：按 [TitleStyle] 渲染成四种样子之一。
 *
 * 四种都遵守同一条硬约束：**任何一个字都不能被裁、不能被背景吃掉**。
 * - 全部 `maxLines = 1` + `Ellipsis`，账本名再长也只是省略号，不会撑破顶栏；
 * - 装饰件（短横 / 圆点 / 竖线）都画在文字**外面**或文字下方，不压在字形上；
 * - 渐变那套的色标在深色主题下整组换成亮色版本 —— 深色底上用浅色渐变，
 *   否则字会糊成一团（这也是三套里唯一需要分主题给色的）。
 *
 * @param text 标题文字。首页传的是账本名（可能 4~6 字），所以所有装饰宽度都按 [fontSize] 与字数算，
 *   不写死像素
 * @param fontSize 默认 [TypeScale.page]（21sp）。设置页的样品会传小一点
 */
@Composable
fun PageTitle(
    text: String,
    modifier: Modifier = Modifier,
    style: TitleStyle = LocalTitleStyle.current,
    fontSize: TextUnit = TypeScale.page
) {
    val ink = Ink
    when (style) {
        TitleStyle.CLASSIC -> Text(
            text,
            modifier = modifier,
            fontSize = fontSize,
            // 21sp 大字号下「日常账本」四个字会散开，收一点
            letterSpacing = (-0.2).sp,
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        TitleStyle.INK -> InkedTitle(text, modifier, fontSize, ink)

        TitleStyle.FLOW -> FlowingTitle(text, modifier, fontSize)

        TitleStyle.SERIF -> SerifTitle(text, modifier, fontSize, ink)
    }
}

/**
 * 墨阶：Black 字重 + 收紧字距 + 下方短横 + 右上圆点。
 *
 * 两个字时字距 -0.9、四字时 -1.1 —— 字数越多越要收，否则四个 21sp 的字横向能铺满半个顶栏。
 * 短横长度跟着 [fontSize] 走（0.72 倍），所以设置页的小样品里比例也对。
 */
@Composable
private fun InkedTitle(text: String, modifier: Modifier, fontSize: TextUnit, ink: Color) {
    val accent = Primary
    val tight = if (text.length <= 2) (-0.9).sp else (-1.1).sp
    // 相对字号定尺寸：样品（19sp）和大标题（21sp）共用一套比例
    val barW: Dp = (fontSize.value * 0.72f).dp
    val dotD: Dp = (fontSize.value * 0.24f).dp
    val dotY: Dp = (fontSize.value * 0.14f).dp

    Box(modifier) {
        Text(
            text,
            fontSize = fontSize,
            letterSpacing = tight,
            fontWeight = FontWeight.Black,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // 下：给短横留位，否则短横会压在字脚上
            // 右：给圆点留位 —— 让圆点落在文字右侧的留白里，而不是挑到 Box 外面。
            // 挑出去会和紧跟的 ∨ 箭头叠在一起（首页标题带 caret），看着像箭头旁边一个脏点
            modifier = Modifier.padding(bottom = (fontSize.value * 0.20f).dp, end = dotD)
        )
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .offset(x = 1.dp)
                .width(barW)
                .height(2.dp)
                .background(accent, ContShapes.of(2.dp))
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                // 略微上提，落在字头的右上角，像一个「章」而不是「污点」
                .offset(y = dotY)
                .size(dotD)
                .background(accent, CircleShape)
        )
    }
}

/**
 * 流光：渐变灌进字里 + 一层错位的底色垫字。
 *
 * 垫字的作用：纯渐变字是「平」的，没有厚度；在下面偏移 1dp 铺一层同字形的底色，
 * 边缘会露出一线白（浅色）/ 一线深（深色），读起来像油墨压在纸上。
 *
 * ⚠️ 不做「流动」动画：`background-position` 在 Compose 里等于每帧重建 Brush + 文字离屏重绘，
 * 顶栏是常驻的，这个代价换不来多少观感。预览里那个流动只是为了说明它可以是活的。
 */
@Composable
private fun FlowingTitle(text: String, modifier: Modifier, fontSize: TextUnit) {
    val dark = LocalAppColors.current.isDark
    // 深色底必须用高明度色标：深蓝在 #0F1319 上对比度只有 2 点几，字会「陷进去」
    val stops = if (dark) {
        listOf(Color(0xFF93B4FF), Color(0xFFA9C8FF), Color(0xFF4FD8F2), Color(0xFFB49DFF))
    } else {
        listOf(Color(0xFF3A66D8), Color(0xFF4C7DF0), Color(0xFF19A8CE), Color(0xFF5E63F0))
    }
    val base = TextStyle(
        fontSize = fontSize,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.7).sp
    )
    Box(modifier) {
        // 下层垫字：只露一条边
        Text(
            text,
            style = base.copy(
                color = if (dark) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.85f)
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.offset(y = 1.dp)
        )
        Text(
            text,
            style = base.copy(brush = Brush.linearGradient(stops)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 书刊：衬线 + 展开字距 + 左侧竖线。
 *
 * 字距必须按字数分档：两个字放开到 3.2sp 很透气，四个字还 3.2 就会把顶栏右侧挤满。
 * 竖线高度取 0.9 倍字号（21sp → 19dp），比字矮一点点，视觉上像「栏目名前面的那道杠」。
 */
@Composable
private fun SerifTitle(text: String, modifier: Modifier, fontSize: TextUnit, ink: Color) {
    val accent = Primary
    val tracking = if (text.length <= 2) 3.2.sp else 2.2.sp
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(3.dp)
                .height((fontSize.value * 0.90f).dp)
                .background(accent, ContShapes.of(2.dp))
        )
        Spacer(Modifier.width((fontSize.value * 0.42f).dp))
        Text(
            text,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            letterSpacing = tracking,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
