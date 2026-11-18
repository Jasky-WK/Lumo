package com.qingjizhang.app.ui.theme

import androidx.compose.runtime.compositionLocalOf

/**
 * 小标题（区块标题 / 账户分组 / 设置分组）的写法（v2.61.0）。
 *
 * 起因：账户页的「网络账户 / 银行卡 / 现金与储值」、总览的「分类排行 / 每日净消费」、
 * 设置里的组名，全都是一行「15sp 加粗 + 深墨」，和正文里的账单名长得太像 ——
 * 扫列表时看不出哪一行是「组」，哪一行是一条记录。
 *
 * 四套的差别不在字号，而在**怎么把标题和内容分开**：
 * - [LINE] 竖线：靠一条竖线划出边界，标题仍是 15sp 粗体，改动最小；
 * - [TAG] 小标 + 收尾线：标题压小、放开字距、转灰，右侧一条渐隐细线接到数值 ——
 *   一眼就知道这是「标签」，不是一条账单（四套里最不像正文的一套）；
 * - [SERIF] 衬线：和顶栏的「书刊」标题同一套语言，整机更书卷；
 * - [CHIP] 胶囊：标题装进浅色胶囊，分组边界最清楚，但一屏四五个会热闹。
 *
 * ⚠️ 四套都只用系统字体，理由同 [TitleStyle]：不为几行标题背字体文件。
 */
enum class SubtitleStyle(val label: String, val desc: String) {
    LINE("竖线", "左侧一道品牌色渐隐竖线，最稳，和现在的排版接得最紧"),
    TAG("小标", "压小 + 放开字距 + 一条渐隐细线，最不像正文"),
    SERIF("衬线", "宋体 + 上标计数，和顶栏「书刊」是一套语言"),
    CHIP("胶囊", "装进浅色胶囊，分组边界最清楚");

    companion object {
        /** 越界一律落回 [LINE]：偏好是持久化的，从新版退回旧版时索引可能超界 */
        fun of(index: Int): SubtitleStyle =
            if (index in values().indices) values()[index] else LINE
    }
}

/**
 * 当前生效的小标题样式。
 *
 * 走 CompositionLocal 的理由和 [LocalTitleStyle] 一样：SectionTitle 有 48 个调用点，
 * 分组标题散在账户页与设置页，加参数要改几十处纯透传。
 */
val LocalSubtitleStyle = compositionLocalOf { SubtitleStyle.LINE }
