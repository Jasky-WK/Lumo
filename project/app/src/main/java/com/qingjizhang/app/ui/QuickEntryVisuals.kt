package com.qingjizhang.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.qingjizhang.app.data.BillTemplate
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.ui.components.IconBadge
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.util.Money

/**
 * v2.98.0 · 随手记（= 记账模板）**三处入口共用的视觉规范**。
 *
 * ## 为什么要抽这一层
 * 同一份数据在三个地方出现：首页横带、随手记管理页、记一笔面板顶部的模板横条。
 * v2.97 之前三处各画各的 —— 首页用分类图标，管理页也用，但面板横条是一颗通用书签图标；
 * 金额有的地方写「¥11.00」，有的写「未设金额」；第二行有的写「分类 · 账户」，有的写「金额 · 账户」。
 * 同一个东西三种长相，用户就得学三遍。
 *
 * 现在三处都从这里取：徽标（[QuickBadge]）、金额（[quickAmountText]）、说明行（[quickMetaLine]）。
 * 以后要改样式只改这一个文件。
 *
 * ## 统一后的规格
 * | 部位 | 规格 |
 * |---|---|
 * | 徽标 | 分类自己的图标 + 分类色，底 `color.copy(0.12f)`；大号 40dp / 小号 24dp |
 * | 名称 | `TypeScale.body` + SemiBold + Ink |
 * | 说明行 | `TypeScale.caption` + Sub |
 * | 金额 | `¥` + `Money.text`，`TypeScale.body` + SemiBold；没设金额写「未设金额」用 Sub |
 * | 圆角 | 小卡 `Radius.chip`(18dp)；面板里的胶囊 `ContShapes.pill()` |
 */

/** 随手记的图标徽标：大号 40dp（首页卡 / 管理页行）、小号 24dp（面板横条） */
@Composable
internal fun QuickBadge(
    template: BillTemplate,
    category: Category?,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    radius: Dp = Radius.cell
) {
    IconBadge(
        categoryIcon(category, template.name) ?: Icons.Rounded.Bookmark,
        categoryColor(category, template.name),
        size = size,
        iconSize = iconSize,
        radius = radius
    )
}

/** 金额文案。没设金额不写「¥0.00」—— 那会被读成「这条是 0 元」 */
internal fun quickAmountText(t: BillTemplate): String =
    if (t.amountCents > 0L) "¥" + Money.text(t.amountCents) else "未设金额"

/** 金额有没有设（决定金额文字用墨色还是次要色） */
internal fun quickHasAmount(t: BillTemplate): Boolean = t.amountCents > 0L

/**
 * 说明行：分类 · 账户。
 *
 * 收入模板前面补一个「收入」—— 同一张列表里两类混着，光看分类名分不出是收是支。
 * 分类 / 账户被删过的写「未选分类 / 未选账户」，不写空白：空白会被读成「这一行没内容」。
 */
internal fun quickMetaLine(
    t: BillTemplate,
    category: Category?,
    accountName: String
): String = buildList {
    if (t.type == TxnType.INCOME) add("收入")
    add(category?.name ?: "未选分类")
    add(accountName.ifBlank { "未选账户" })
}.joinToString(" · ")
