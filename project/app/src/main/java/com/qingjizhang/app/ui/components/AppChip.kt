package com.qingjizhang.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.Muted
import com.qingjizhang.app.ui.theme.OnPrimary
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.PrimaryBg
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.TypeScale

/**
 * 全站唯一的胶囊（v2.87.0）。
 *
 * 为什么要收编：v2.86.1 之前有 **9 处各自实现**的胶囊（`AttrChip` / `TemplateChip` /
 * `ActionChip` / `BarChip` / `SmallChip` / `ModeChip` / `GroupChip` / `KindChip` / `SubChip`），
 * 圆角在 `sm / md / lg / pill` 之间乱跳，选中态有的用 12% 主色、有的用实心、有的干脆只变字重。
 * 结果是同一屏里「胶囊」看起来像三种东西。这个文件是它们唯一的出口。
 *
 * 挤开（对标存根 §4「标签挤开」）：选中的那颗**真的会变宽**（横向 padding +2dp），
 * 由 `animateContentSize` 走弹簧，`FlowRow` / `Row` 会把邻居真实推开 —— 不是只给它加个描边。
 * 同时 scale 到 1.035。两者都搭 [LocalAppMotion]，关闭档直接跳变，不会出现「关掉动画还在动」。
 */

/** 胶囊的语义色。[Field] 是默认（灰底 → 主色淡底），[Solid] 用于单选组，[Plain] 是白底按钮。 */
enum class ChipTone {
    /** 灰底，选中变主色 12% 淡底 + 主色文字。表单属性、筛选器用这个 */
    Field,

    /** 灰底，选中变**主色实底** + 反色文字。单选组（收支类型、小类）用这个 */
    Solid,

    /** 恒定主色淡底 + 主色文字，没有选中态。轻量动作（导入页的「全选」）用它 */
    Accent,

    /** 白底，选中变主色淡底。卡片上的按钮（分类管理的操作区）用这个，因为它铺在白卡上 */
    Plain,

    /** 淡红底 + 红字。删除是块内唯一需要被认出来的动作 */
    Danger
}

/** 胶囊尺寸。只分三档，别再为某个页面单独加一档。 */
enum class ChipSize(private val font: androidx.compose.ui.unit.TextUnit, internal val hPad: Dp, internal val vPad: Dp, internal val minHeight: Dp) {
    /** 11sp / 11+6：模板条、CSV 导入的小标签 */
    Small(TypeScale.caption, 11.dp, 6.dp, 0.dp),

    /** 14sp / 12+7：属性胶囊、分组胶囊（默认） */
    Normal(TypeScale.sub, 12.dp, 7.dp, 0.dp),

    /** 14sp / 12+9、至少 36dp：操作区按钮（触摸目标要够） */
    Large(TypeScale.body, 12.dp, 9.dp, 36.dp);

    val fontSize: androidx.compose.ui.unit.TextUnit get() = font
}

@Composable
fun AppChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    tone: ChipTone = ChipTone.Field,
    size: ChipSize = ChipSize.Normal,
    shape: Shape = ContShapes.pill(),
    icon: ImageVector? = null,
    /** 图标颜色；null 跟随文字色 */
    iconTint: androidx.compose.ui.graphics.Color? = null,
    enabled: Boolean = true,
    /** 撑满一行（`KindChip` / `ModeChip` 这种等分按钮用） */
    fillWidth: Boolean = false,
    /** 文字最大宽度，超出省略。长标签名会挤走后面的胶囊，必须截断 */
    maxTextWidth: Dp = Dp.Unspecified,
    /** 覆盖 [ChipSize] 的纵向内边距。只有「等分大按钮」这类需要精确复刻旧尺寸的地方才传 */
    padV: Dp = Dp.Unspecified,
    /** 文字后面跟的东西（下拉箭头、置顶小点）。跟着文字一起挤 */
    trailing: (@Composable () -> Unit)? = null,
    /** 覆盖语义色算出来的文字色。只在「灰底但字要用墨色」这种特例上传 */
    contentColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    /**
     * v2.98.0：文字前面自定义内容（替代 [icon]）。
     *
     * 随手记的模板胶囊要带一颗**分类色徽标**，那不是一枚单色图标能表达的；
     * 走这个槽位，胶囊自己的高度 / 内边距 / 字号都还是同一套，不会因为塞了徽标就比邻居高半头。
     */
    leading: (@Composable () -> Unit)? = null,
    fieldFeedback: Boolean = false,
    onClick: () -> Unit
) {
    val motion = LocalAppMotion.current

    // 选中时真的变宽 2dp，让邻居有位置可让；关闭档拿到的是 snap()，不会动画
    val hPad by animateDpAsState(
        targetValue = if (selected && !fieldFeedback) size.hPad + 2.dp else size.hPad,
        animationSpec = motion.press(),
        label = "chipPad"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected && !fieldFeedback) 1.035f else 1f,
        animationSpec = motion.press(),
        label = "chipScale"
    )

    val targetBackground = when (tone) {
        ChipTone.Field -> if (selected) Primary.copy(alpha = 0.12f) else FieldBg
        ChipTone.Solid -> if (selected) Primary else FieldBg
        ChipTone.Accent -> PrimaryBg
        ChipTone.Plain -> if (selected) Primary.copy(alpha = 0.12f) else CardWhite
        ChipTone.Danger -> Expense.copy(alpha = 0.10f)
    }
    val bg = if (fieldFeedback) {
        animateColorAsState(targetBackground, motion.quick(140), label = "fieldTint").value
    } else targetBackground
    val fg = when {
        contentColor != androidx.compose.ui.graphics.Color.Unspecified -> contentColor
        !enabled -> Muted
        tone == ChipTone.Solid -> if (selected) OnPrimary else Sub2
        tone == ChipTone.Danger -> Expense
        tone == ChipTone.Accent -> Primary
        selected -> Primary
        tone == ChipTone.Plain -> Ink
        else -> Sub2
    }
    val weight = when {
        tone == ChipTone.Solid && selected -> FontWeight.Bold
        tone == ChipTone.Accent -> FontWeight.SemiBold
        selected -> FontWeight.SemiBold
        size == ChipSize.Large -> FontWeight.SemiBold
        else -> FontWeight.Normal
    }

    Row(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = size.minHeight)
            // 缩放只走绘制层，不参与测量，否则会来回抖
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .animateContentSize(motion.expand())
            .clip(shape)
            .background(bg)
            .then(when {
                !enabled -> Modifier
                fieldFeedback -> Modifier
                    .semantics { if (selected) stateDescription = "已设置" }
                    .pressable(onClick, shape = shape, scale = false, ripple = false)
                else -> Modifier.clickable(onClick = onClick)
            })
            .padding(horizontal = hPad, vertical = if (padV != Dp.Unspecified) padV else size.vPad),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(if (size == ChipSize.Small) 5.dp else 6.dp))
        } else if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = iconTint ?: fg,
                modifier = Modifier.size(if (size == ChipSize.Small) 13.dp else 15.dp)
            )
            Spacer(Modifier.width(if (size == ChipSize.Small) 3.dp else 5.dp))
        }
        Text(
            text,
            fontSize = size.fontSize,
            fontWeight = weight,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (maxTextWidth != Dp.Unspecified) Modifier.widthIn(max = maxTextWidth) else Modifier
        )
        if (trailing != null) trailing()
    }
}
