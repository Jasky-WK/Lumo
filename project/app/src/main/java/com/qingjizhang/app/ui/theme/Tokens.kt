package com.qingjizhang.app.ui.theme

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * v2.9.2 设计 token。
 *
 * 之前全项目有 12 种圆角、14 种字号，同一个"卡片"在不同页面差 1~2dp，看起来"每块都不太一样"。
 * 这里收敛成有限档位，新代码一律用 token；老页面在 v2.9.2 做了全量替换。
 *
 * 只收敛"形状与文字"两套；间距暂不强制（列表内边距和卡片内边距语义不同，
 * 机械替换容易把紧凑的列表行撑开），新页面按 4 的倍数走。
 */

/** 圆角档位：小标签 → 输入/小按钮 → 卡片内元素 → 卡片/面板 → 胶囊 */
object Radius {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val pill = 20.dp
}

/**
 * 字号档位：辅助说明 → 次要正文 → 正文 → 区块标题 → 卡片/弹窗标题 → 页面标题 → 大数字 → 金额主数字。
 * 半档（11.5 / 13.5 / 14.5）已并入相邻档。
 *
 * v2.48.0 · **标题层级**：以前 14sp 既是正文又是卡片标题、16sp 既是列表项又是弹窗标题，
 * 于是「这一页叫什么」「这一块叫什么」都读不出来 —— 用户的原话是
 * 「很多应该是标题的页面文字不够突出」。现在把三档拆开：
 *
 * | 档 | 用途 | 之前 |
 * |---|---|---|
 * | [section] | 卡片 / 分组标题（SectionTitle、卡内小标题） | 14sp（和正文一样） |
 * | [title] | 弹窗标题、卡片主标题 | 16sp |
 * | [page] | 顶栏页面名 | 16sp（v2.47 先改成 21sp 写死在 TopBar 里） |
 */
object TypeScale {
    val caption = 11.sp
    val sub = 12.5.sp
    val body = 14.sp

    /** 区块标题：比正文重一档、字号大 1sp，配合 Bold 才能和正文分开 */
    val section = 15.sp

    val title = 17.sp

    /** 页面标题（顶栏左侧那个名字） */
    val page = 21.sp

    val large = 22.sp
    val hero = 27.sp

    /** 记一笔 / 傻瓜模式里输入中的大金额（比 hero 再大一档） */
    val amount = 31.sp
}
