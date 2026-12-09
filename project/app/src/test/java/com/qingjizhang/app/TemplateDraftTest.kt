package com.qingjizhang.app

import com.qingjizhang.app.data.BillTemplate
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.data.draftOf
import com.qingjizhang.app.data.joinTemplateTagIds
import com.qingjizhang.app.data.parseTemplateTagIds
import com.qingjizhang.app.data.quickEntryOrNull
import com.qingjizhang.app.data.visibleTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 记账模板套用与清洗（v2.42.0 · §8.6）。
 *
 * 模板是「很久以前存下来的东西」，它引用的分类 / 账户 / 标签随时可能被用户删掉。
 * 真机上点一下模板，最多看出「字段变了」，看不出「它带了一个已经不存在的分类 id」——
 * 那种脏数据会静默写进账单，统计里就多出一个查不到名字的黑洞，所以必须单测钉住。
 */
class TemplateDraftTest {

    private fun template(
        type: TxnType = TxnType.EXPENSE,
        amount: Long = 0L,
        categoryId: Long = 0L,
        accountId: Long = 0L,
        note: String = "",
        merchant: String = "",
        tags: String = "",
        pinned: Boolean = false,
        useCount: Int = 0,
        excludeStats: Boolean = false,
        excludeBudget: Boolean = false,
        refund: Long = 0L,
        fee: Long = 0L,
        discount: Long = 0L,
        id: Long = 1L
    ) = BillTemplate(
        id = id,
        ledgerId = 1L,
        name = "房租",
        type = type,
        amountCents = amount,
        categoryId = categoryId,
        accountId = accountId,
        note = note,
        merchant = merchant,
        tagIdsCsv = tags,
        excludeFromStats = excludeStats,
        excludeFromBudget = excludeBudget,
        refundCents = refund,
        feeCents = fee,
        discountCents = discount,
        pinned = pinned,
        useCount = useCount
    )

    // ---------------- 套用 ----------------

    @Test
    fun `字段原样带进面板`() {
        val t = template(amount = 250000L, categoryId = 7L, accountId = 3L, note = "房租", merchant = "房东", tags = "11,12")
        val d = t.draftOf(setOf(7L), setOf(3L), setOf(11L, 12L))
        assertEquals(TxnType.EXPENSE, d.type)
        assertEquals(250000L, d.amountCents)
        assertEquals(7L, d.categoryId)
        assertEquals(3L, d.accountId)
        assertEquals("房租", d.note)
        assertEquals("房东", d.merchant)
        assertEquals(listOf(11L, 12L), d.tagIds)
    }

    @Test
    fun `分类被删了就清成未选`() {
        val d = template(categoryId = 7L).draftOf(setOf(8L, 9L), setOf(3L), emptySet())
        assertEquals("带悬空分类 id 会让统计里多一个查不到名字的桶", 0L, d.categoryId)
    }

    @Test
    fun `账户被删了就清成未选`() {
        val d = template(accountId = 3L).draftOf(setOf(7L), setOf(4L), emptySet())
        assertEquals(0L, d.accountId)
    }

    @Test
    fun `只丢掉被删的标签其余保留`() {
        val d = template(tags = "11,12,13").draftOf(emptySet(), emptySet(), setOf(11L, 13L))
        assertEquals(listOf(11L, 13L), d.tagIds)
    }

    @Test
    fun `金额为 0 时保持 0 表示不预填`() {
        val d = template(amount = 0L).draftOf(emptySet(), emptySet(), emptySet())
        assertEquals(0L, d.amountCents)
    }

    @Test
    fun `收入模板保持收入`() {
        assertEquals(TxnType.INCOME, template(type = TxnType.INCOME).draftOf(emptySet(), emptySet(), emptySet()).type)
    }

    @Test
    fun `互转或借贷的脏数据兜底成支出`() {
        // 界面里存不出这种模板（只能存收入 / 支出），但历史数据 / 手改库可能留下
        assertEquals(TxnType.EXPENSE, template(type = TxnType.TRANSFER).draftOf(emptySet(), emptySet(), emptySet()).type)
        assertEquals(TxnType.EXPENSE, template(type = TxnType.LEND_BORROW).draftOf(emptySet(), emptySet(), emptySet()).type)
    }

    // ---------------- 口径与优惠（v2.50.0） ----------------

    @Test
    fun `口径开关原样带进面板`() {
        // 房租这类账每月都要拨一次「不计入预算」，模板要是记不住，等于每次都没省下那一步
        val d = template(excludeStats = true, excludeBudget = true)
            .draftOf(emptySet(), emptySet(), emptySet())
        assertTrue(d.excludeFromStats)
        assertTrue(d.excludeFromBudget)
    }

    @Test
    fun `退款手续费优惠原样带进面板`() {
        val d = template(refund = 1200L, fee = 300L, discount = 500L)
            .draftOf(emptySet(), emptySet(), emptySet())
        assertEquals(1200L, d.refundCents)
        assertEquals(300L, d.feeCents)
        assertEquals(500L, d.discountCents)
    }

    @Test
    fun `负数的退款手续费优惠归零`() {
        // 金额符号由收支类型表达，负数进面板会让「实计金额」算出比原价还高
        val d = template(refund = -1L, fee = -1L, discount = -1L)
            .draftOf(emptySet(), emptySet(), emptySet())
        assertEquals(0L, d.refundCents)
        assertEquals(0L, d.feeCents)
        assertEquals(0L, d.discountCents)
    }

    @Test
    fun `老模板没有口径字段时按关闭处理`() {
        // 升级前的模板这五列都是默认值，套用行为必须与 v2.49 完全一致
        val d = template().draftOf(emptySet(), emptySet(), emptySet())
        assertTrue(!d.excludeFromStats && !d.excludeFromBudget)
        assertEquals(0L, d.refundCents + d.feeCents + d.discountCents)
    }

    // ---------------- 一键记账（v2.97.0 · 随手记） ----------------

    @Test
    fun `金额分类账户三样齐全才能一键记`() {
        val d = template(amount = 1590L, categoryId = 7L, accountId = 3L)
            .quickEntryOrNull(setOf(7L), setOf(3L), emptySet())
        assertNotNull("三样齐全必须能一键落库", d)
        assertEquals(1590L, d!!.amountCents)
        assertEquals(7L, d.categoryId)
        assertEquals(3L, d.accountId)
    }

    @Test
    fun `金额为 0 不能一键记`() {
        // 0 元账单写进统计就是一条没有意义的记录；这种模板点下去要退回面板让用户补
        assertNull(
            template(amount = 0L, categoryId = 7L, accountId = 3L)
                .quickEntryOrNull(setOf(7L), setOf(3L), emptySet())
        )
    }

    @Test
    fun `分类被删不能一键记`() {
        assertNull(
            template(amount = 1590L, categoryId = 7L, accountId = 3L)
                .quickEntryOrNull(setOf(8L), setOf(3L), emptySet())
        )
    }

    @Test
    fun `账户被删不能一键记`() {
        // 账户为空 = 余额不动，用户会以为记上了
        assertNull(
            template(amount = 1590L, categoryId = 7L, accountId = 3L)
                .quickEntryOrNull(setOf(7L), setOf(4L), emptySet())
        )
    }

    @Test
    fun `标签被删不影响一键记`() {
        val d = template(amount = 1590L, categoryId = 7L, accountId = 3L, tags = "11,12")
            .quickEntryOrNull(setOf(7L), setOf(3L), setOf(11L))
        assertNotNull(d)
        assertEquals("只保留还存在的标签", listOf(11L), d!!.tagIds)
    }

    // ---------------- 标签串解析 ----------------

    @Test
    fun `标签串解析容错`() {
        assertEquals(emptyList<Long>(), parseTemplateTagIds(""))
        assertEquals(listOf(1L, 2L), parseTemplateTagIds("1,2"))
        assertEquals(listOf(1L, 2L), parseTemplateTagIds(" 1 , 2 , "))
        // 脏数据不抛异常，只丢掉
        assertEquals(listOf(5L), parseTemplateTagIds("x,5,,0,-1"))
        // 去重
        assertEquals(listOf(5L), parseTemplateTagIds("5,5"))
    }

    @Test
    fun `标签串拼回去时过滤 0 与重复`() {
        assertEquals("", joinTemplateTagIds(emptyList()))
        assertEquals("3,4", joinTemplateTagIds(listOf(3L, 3L, 0L, 4L)))
    }

    // ---------------- 横条截断 ----------------

    @Test
    fun `模板不超过上限时全部显示`() {
        val all = (1..5).map { template(id = it.toLong()) }
        assertEquals(5, visibleTemplates(all, limit = 8).size)
    }

    @Test
    fun `超过上限时置顶的优先保留`() {
        val all = listOf(
            template(id = 1, useCount = 99),
            template(id = 2, useCount = 98),
            template(id = 3, useCount = 97),
            template(id = 4, pinned = true)
        )
        val out = visibleTemplates(all, limit = 3)
        assertEquals(3, out.size)
        assertTrue("置顶的必须留下", out.any { it.id == 4L })
        // 剩下按原顺序（SQL 已排好）取前两个
        assertEquals(listOf(1L, 2L, 4L), out.map { it.id }.sorted())
    }

    @Test
    fun `置顶数量本身就超过上限时只留置顶`() {
        val all = (1..4).map { template(id = it.toLong(), pinned = true) } +
            template(id = 9, useCount = 100)
        val out = visibleTemplates(all, limit = 2)
        assertEquals(2, out.size)
        assertTrue(out.all { it.pinned })
    }
}
