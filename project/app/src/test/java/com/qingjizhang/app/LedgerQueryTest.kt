package com.qingjizhang.app

import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.LedgerQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * v2.95.0：本机自然语言查询的解析规则。
 *
 * 只测「口语 → Query」这一段：它是纯函数，最容易因为加一个关键词就踩掉另一个。
 * 回答那一半依赖 Txn 列表，逻辑简单（过滤 + 求和），由 UI 自测覆盖。
 */
class LedgerQueryTest {

    private val today = LocalDate.of(2026, 12, 9)

    private val cats = listOf(
        Category(id = 1, ledgerId = 1, name = "餐饮", type = CategoryType.EXPENSE),
        Category(id = 2, ledgerId = 1, name = "午饭", type = CategoryType.EXPENSE, parentId = 1),
        Category(id = 3, ledgerId = 1, name = "交通", type = CategoryType.EXPENSE),
        Category(id = 4, ledgerId = 1, name = "工资", type = CategoryType.INCOME)
    )

    private fun q(text: String) = LedgerQuery.parse(text, today, cats)

    @Test
    fun `上个月默认支出且区间是整月`() {
        val r = q("上个月花了多少")!!
        assertEquals(LedgerQuery.Metric.EXPENSE, r.metric)
        assertEquals(LocalDate.of(2026, 11, 1), r.start)
        assertEquals(LocalDate.of(2026, 11, 30), r.end)
        assertEquals("上月", r.periodLabel)
    }

    @Test
    fun `这个月吃饭命中餐饮一级并带上子类`() {
        val r = q("这个月吃饭花了多少")!!
        assertEquals("餐饮", r.categoryLabel)
        assertTrue("要包含子类午饭", r.categoryIds.contains(2L))
        assertEquals(LocalDate.of(2026, 12, 1), r.start)
        assertEquals(today, r.end)
    }

    @Test
    fun `最近N天按天回推`() {
        val r = q("最近7天支出")!!
        assertEquals(LocalDate.of(2026, 12, 3), r.start)
        assertEquals(today, r.end)
        assertEquals("最近 7 天", r.periodLabel)
    }

    @Test
    fun `今年收入`() {
        val r = q("今年收入多少")!!
        assertEquals(LedgerQuery.Metric.INCOME, r.metric)
        assertEquals(LocalDate.of(2026, 1, 1), r.start)
        assertEquals("今年", r.periodLabel)
    }

    @Test
    fun `上周打车是交通加整周区间`() {
        val r = q("上周打车多少钱")!!
        assertEquals("交通", r.categoryLabel)
        // 2026-12-09 是周三，上周一 = 11-30
        assertEquals(LocalDate.of(2026, 11, 30), r.start)
        assertEquals(LocalDate.of(2026, 12, 6), r.end)
    }

    @Test
    fun `最大一笔`() {
        val r = q("这个月最大一笔支出")!!
        assertEquals(LedgerQuery.Metric.MAX, r.metric)
    }

    @Test
    fun `几笔走 COUNT`() {
        val r = q("这个月几笔")!!
        assertEquals(LedgerQuery.Metric.COUNT, r.metric)
    }

    @Test
    fun `余额走 BALANCE`() {
        val r = q("余额还有多少")!!
        assertEquals(LedgerQuery.Metric.BALANCE, r.metric)
    }

    @Test
    fun `分类名长短互不吃掉`() {
        // 造一个更长的分类，确保命中最长的那个
        val longer = cats + Category(id = 9, ledgerId = 1, name = "餐饮外卖", type = CategoryType.EXPENSE)
        val r = LedgerQuery.parse("这个月餐饮外卖花了多少", today, longer)!!
        assertEquals("餐饮外卖", r.categoryLabel)
    }

    @Test
    fun `不认识的话不硬猜`() {
        // 没有分类命中、也没有指标 —— 仍然会走默认（本月支出）：
        // 这是刻意的，宁可给一个明确标注「本月」的答案，也不说「听不懂」
        val r = q("你好呀")!!
        assertNotNull(r)
        assertEquals(LedgerQuery.Metric.EXPENSE, r.metric)
        assertEquals("本月", r.periodLabel)
        assertNull(r.categoryLabel)
    }

    @Test
    fun `空输入返回null`() {
        assertNull(q("   "))
    }
}
