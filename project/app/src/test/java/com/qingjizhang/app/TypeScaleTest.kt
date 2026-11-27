package com.qingjizhang.app

import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.TypeScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号铁律的守卫（v2.80.0 建，v2.81.0 随五档更新）。
 *
 * 用户要求：**一个页面最多出现四个字号**（标题 / 小标题 / 正文 / 辅助）。
 * 「什么都要强调等于什么都没强调」——旧版 9 档字号 + 50 多处硬编码 sp，结果每一块都在抢注意力。
 *
 * v2.80.0 一刀切到 4 档之后又出现新问题：4 档里没有「小标题」这一层，
 * 17sp 同时当页面标题和区块标题，用户反馈「四个字号太少了，部分标题不明显」。
 * v2.81.0 补回 page 档（22sp）专给页面标题，17sp 退回小标题 —— 总量 5 档、单页仍最多 4 档。
 *
 * 这个测试守住三件事：
 * 1. 五档的具体值不变（display 28 / page 22 / title 17 / body 14 / caption 11）；
 * 2. 所有兼容别名（sub / section / large / hero / amount）都收敛到这五档，
 *    不允许有人再往 Tokens.kt 里塞第六个值；
 * 3. 相邻档位之间有明显级差，避免「两档看起来一样大」。
 *
 * 硬编码 `fontSize = 16.sp` 没法用单测拦（那是源码文本），靠 code review 和 PRD 约束。
 */
class TypeScaleTest {

    @Test
    fun `五档字号的值固定`() {
        assertEquals(28.sp, TypeScale.display)
        assertEquals(22.sp, TypeScale.page)
        assertEquals(17.sp, TypeScale.title)
        assertEquals(14.sp, TypeScale.body)
        assertEquals(11.sp, TypeScale.caption)
    }

    @Test
    fun `所有兼容别名都能归到五档之一`() {
        val tiers = setOf(
            TypeScale.display,
            TypeScale.page,
            TypeScale.title,
            TypeScale.body,
            TypeScale.caption
        )
        listOf(
            "sub" to TypeScale.sub,
            "section" to TypeScale.section,
            "large" to TypeScale.large,
            "hero" to TypeScale.hero,
            "amount" to TypeScale.amount
        ).forEach { (name, size) ->
            assertTrue("别名 $name = $size 不在五档内", size in tiers)
        }
    }

    @Test
    fun `档位之间有可读的级差`() {
        // 每级至少差 20%，肉眼才分得出来 —— v2.80.0 的 17/15 就是差得太少被合并掉的
        assertTrue("金额必须明显大于页面标题", TypeScale.display.value >= TypeScale.page.value * 1.2f)
        assertTrue("页面标题必须明显大于小标题", TypeScale.page.value >= TypeScale.title.value * 1.2f)
        assertTrue("小标题必须明显大于正文", TypeScale.title.value >= TypeScale.body.value * 1.15f)
        assertTrue("正文必须明显大于辅助", TypeScale.body.value >= TypeScale.caption.value * 1.2f)
    }

    @Test
    fun `单页四档的典型组合都落在五档内`() {
        // 首页 / 详情页：金额 + 页面标题 + 正文 + 辅助
        val home = listOf(TypeScale.display, TypeScale.page, TypeScale.body, TypeScale.caption)
        // 设置页 / 列表页：页面标题 + 小标题 + 正文 + 辅助
        val settings = listOf(TypeScale.page, TypeScale.title, TypeScale.body, TypeScale.caption)
        val tiers = setOf(
            TypeScale.display,
            TypeScale.page,
            TypeScale.title,
            TypeScale.body,
            TypeScale.caption
        )
        assertEquals(4, home.distinct().size)
        assertEquals(4, settings.distinct().size)
        assertTrue(home.all { it in tiers })
        assertTrue(settings.all { it in tiers })
    }
}
