package com.qingjizhang.app

import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.TypeScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.80.0 · 字号四档铁律的守卫。
 *
 * 用户要求：**一个页面只允许出现四个字号**（标题 / 小标题 / 正文 / 辅助）。
 * 「什么都要强调等于什么都没强调」——旧版 9 档字号 + 50 多处硬编码 sp，
 * 结果每一块都在抢注意力。
 *
 * 这个测试守住两件事：
 * 1. 四档的具体值不变（display 28 / title 17 / body 14 / caption 11）；
 * 2. 所有兼容别名（sub / section / page / large / hero / amount）都收敛到这四档，
 *    不允许有人再往 Tokens.kt 里塞第五个值。
 *
 * 硬编码 `fontSize = 16.sp` 没法用单测拦（那是源码文本），靠 code review 和 PRD 约束。
 */
class TypeScaleTest {

    @Test
    fun `四档字号的值固定`() {
        assertEquals(28.sp, TypeScale.display)
        assertEquals(17.sp, TypeScale.title)
        assertEquals(14.sp, TypeScale.body)
        assertEquals(11.sp, TypeScale.caption)
    }

    @Test
    fun `所有兼容别名都能归到四档之一`() {
        val four = setOf(TypeScale.display, TypeScale.title, TypeScale.body, TypeScale.caption)
        listOf(
            "sub" to TypeScale.sub,
            "section" to TypeScale.section,
            "page" to TypeScale.page,
            "large" to TypeScale.large,
            "hero" to TypeScale.hero,
            "amount" to TypeScale.amount
        ).forEach { (name, size) ->
            assertTrue("别名 $name = $size 不在四档内", size in four)
        }
    }

    @Test
    fun `档位之间有可读的级差`() {
        assertTrue("标题必须明显大于小标题", TypeScale.display.value >= TypeScale.title.value * 1.5f)
        assertTrue("小标题必须大于正文", TypeScale.title.value >= TypeScale.body.value * 1.15f)
        assertTrue("正文必须大于辅助", TypeScale.body.value >= TypeScale.caption.value * 1.2f)
    }
}
