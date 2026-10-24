package com.qingjizhang.app

import com.qingjizhang.app.data.HouseInsight
import com.qingjizhang.app.data.RecurringRule
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * v2.15.0：三个「洞察」功能的测试。
 *
 * 核心原则和 SuggestionEngine 一样——**宁可不提示，也不要猜错**。
 * 所以每个功能都有「不该提示」的反例：只出现两次、同月重复、金额差太多、变化太小。
 */
class HouseInsightTest {

    private fun millis(y: Int, m: Int, d: Int): Long =
        LocalDate.of(y, m, d).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun exp(
        y: Int, m: Int, d: Int,
        amountCents: Long,
        categoryId: Long = 10L,
        accountId: Long = 1L,
        note: String = ""
    ) = Txn(
        ledgerId = 1L,
        accountId = accountId,
        categoryId = categoryId,
        type = TxnType.EXPENSE,
        amountCents = amountCents,
        note = note,
        dateMillis = millis(y, m, d)
    )

    // ---------------- 周期识别 ----------------

    @Test
    fun `每月同一天同金额出现三次能被识别`() {
        val txns = listOf(
            exp(2026, 7, 15, 800_00L, note = "房租"),
            exp(2026, 8, 15, 800_00L, note = "房租"),
            exp(2026, 9, 15, 800_00L, note = "房租")
        )
        val list = HouseInsight.recurringCandidates(txns)
        assertEquals(1, list.size)
        val c = list.first()
        assertEquals(800_00L, c.amountCents)
        assertEquals(15, c.dayOfMonth)
        assertEquals(3, c.count)
    }

    @Test
    fun `只出现两次不提示`() {
        val txns = listOf(
            exp(2026, 8, 15, 800_00L),
            exp(2026, 9, 15, 800_00L)
        )
        assertTrue(HouseInsight.recurringCandidates(txns).isEmpty())
    }

    @Test
    fun `同一个月内记三笔不算周期`() {
        val txns = listOf(
            exp(2026, 9, 3, 800_00L),
            exp(2026, 9, 12, 800_00L),
            exp(2026, 9, 22, 800_00L)
        )
        assertTrue(HouseInsight.recurringCandidates(txns).isEmpty())
    }

    @Test
    fun `每周一次不会被误判成月付`() {
        val txns = listOf(
            exp(2026, 7, 1, 30_00L),
            exp(2026, 7, 8, 30_00L),
            exp(2026, 7, 15, 30_00L),
            exp(2026, 7, 22, 30_00L)
        )
        assertTrue(HouseInsight.recurringCandidates(txns).isEmpty())
    }

    @Test
    fun `金额波动太大会被拆成不同簇而不误报`() {
        val txns = listOf(
            exp(2026, 7, 15, 800_00L),
            exp(2026, 8, 15, 1200_00L),
            exp(2026, 9, 15, 800_00L)
        )
        assertTrue("两种金额各出现不到 3 次，不该建议", HouseInsight.recurringCandidates(txns).isEmpty())
    }

    @Test
    fun `已经设过周期规则的不再建议`() {
        val txns = listOf(
            exp(2026, 7, 15, 800_00L),
            exp(2026, 8, 15, 800_00L),
            exp(2026, 9, 15, 800_00L)
        )
        val first = HouseInsight.recurringCandidates(txns)
        assertEquals(1, first.size)
        val sig = HouseInsight.signatureOf(first.first())

        // 模拟为用户已建好的规则（同分类/账户/金额）
        val rule = RecurringRule(
            ledgerId = 1L,
            name = "房租",
            accountId = 1L,
            categoryId = 10L,
            amountCents = 800_00L,
            startMillis = millis(2026, 7, 15)
        )
        assertEquals(sig, HouseInsight.signatureOfRule(rule))

        val again = HouseInsight.recurringCandidates(txns, existingSignatures = setOf(sig))
        assertTrue("已有规则时不该再建议", again.isEmpty())
    }

    // ---------------- 月度对比 ----------------

    @Test
    fun `分类支出明显增加能算对百分比`() {
        val cur = listOf(exp(2026, 10, 5, 140_00L))
        val prev = listOf(exp(2026, 9, 5, 100_00L))
        val changes = HouseInsight.monthCompare(cur, prev)
        assertEquals(1, changes.size)
        val c = changes.first()
        assertEquals(40, c.percent)
        assertTrue(c.up)
    }

    @Test
    fun `变化金额太小不提示`() {
        val cur = listOf(exp(2026, 10, 5, 105_00L))
        val prev = listOf(exp(2026, 9, 5, 100_00L))   // 只多 5 元
        assertTrue(HouseInsight.monthCompare(cur, prev).isEmpty())
    }

    @Test
    fun `上月没有本月有的分类标为新增`() {
        val cur = listOf(exp(2026, 10, 5, 88_00L, categoryId = 20L))
        val changes = HouseInsight.monthCompare(cur, emptyList())
        assertEquals(1, changes.size)
        assertTrue(changes.first().isNew)
        assertEquals(-1, changes.first().percent)
    }

    @Test
    fun `只返回变化最大的两项`() {
        val cur = listOf(
            exp(2026, 10, 5, 500_00L, categoryId = 1L),
            exp(2026, 10, 5, 300_00L, categoryId = 2L),
            exp(2026, 10, 5, 100_00L, categoryId = 3L)
        )
        val changes = HouseInsight.monthCompare(cur, emptyList(), limit = 2)
        assertEquals(2, changes.size)
        assertEquals(500_00L, changes.first().currentCents)
    }

    // ---------------- 预算预测 ----------------

    @Test
    fun `按当前节奏能算出预计超支`() {
        // 第 10 天花了 1500，预算 3000 → 线性外推 31 天约 4650，超 1650
        val f = HouseInsight.forecast(
            spentCents = 1500_00L,
            budgetCents = 3000_00L,
            dayOfMonth = 10,
            daysInMonth = 31
        )
        assertNotNull(f)
        assertEquals(4650_00L, f!!.projectedCents)
        assertEquals(1650_00L, f.overspendCents)
        assertEquals(21, f.daysLeft)
    }

    @Test
    fun `月初样本太少不预测`() {
        assertNull(
            HouseInsight.forecast(spentCents = 800_00L, budgetCents = 3000_00L, dayOfMonth = 3, daysInMonth = 31)
        )
    }

    @Test
    fun `没设预算不预测`() {
        assertNull(
            HouseInsight.forecast(spentCents = 800_00L, budgetCents = 0L, dayOfMonth = 15, daysInMonth = 31)
        )
    }

    @Test
    fun `预计超支太小不提示`() {
        // 第 20 天花 1950，预算 3000 → 外推 3022，只超 22 元
        assertNull(
            HouseInsight.forecast(spentCents = 1950_00L, budgetCents = 3000_00L, dayOfMonth = 20, daysInMonth = 31)
        )
    }
}
