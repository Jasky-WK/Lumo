package com.qingjizhang.app

import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.data.TxnType
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.vm.SearchFilter
import com.qingjizhang.app.vm.filterBySearch
import com.qingjizhang.app.vm.searchTimeWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * v2.10.0：搜索组合筛选的口径测试。
 *
 * 这里固定「今天」，所以时间档位（尤其跨年的「本月 / 近三月 / 今年」）不依赖真实系统时间。
 * 金额一律用「实际金额」比较（扣退款 / 优惠、加手续费），和列表里显示的数字一致。
 */
class SearchFilterTest {

    private val ledgerId = 1L

    /** 今天固定成 2026-01-15：本月 = 1 月，上月 = 2025-12，近三月 = 2025-11 起 */
    private val today = LocalDate.of(2026, 1, 15)

    private fun ms(y: Int, m: Int, d: Int): Long = DateFmt.toMillis(LocalDate.of(y, m, d))

    private fun cat(id: Long, name: String, parentId: Long = 0L) = Category(
        id = id,
        ledgerId = ledgerId,
        name = name,
        type = CategoryType.EXPENSE,
        parentId = parentId
    )

    private val cats = listOf(
        cat(10, "餐饮"),
        cat(11, "早餐", parentId = 10),
        cat(12, "晚餐", parentId = 10),
        cat(20, "交通")
    )

    private fun txn(
        id: Long,
        dateMillis: Long,
        amountCents: Long,
        categoryId: Long = 0L,
        accountId: Long = 1L,
        transferToAccountId: Long = 0L,
        refundCents: Long = 0L
    ) = Txn(
        id = id,
        ledgerId = ledgerId,
        accountId = accountId,
        transferToAccountId = transferToAccountId,
        categoryId = categoryId,
        type = TxnType.EXPENSE,
        amountCents = amountCents,
        dateMillis = dateMillis,
        refundCents = refundCents
    )

    private val jan15 = txn(1, ms(2026, 1, 15), 5000, categoryId = 11)
    private val jan05 = txn(2, ms(2026, 1, 5), 30000, categoryId = 20)
    private val dec20 = txn(3, ms(2025, 12, 20), 8000, categoryId = 10)
    private val nov01 = txn(4, ms(2025, 11, 1), 12000, categoryId = 12)
    private val oct31 = txn(5, ms(2025, 10, 31), 500, categoryId = 10)
    private val lastYear = txn(6, ms(2025, 3, 1), 9900, categoryId = 20)

    private val all = listOf(jan15, jan05, dec20, nov01, oct31, lastYear)

    @Test
    fun `不限时间返回 null 窗口`() {
        assertNull(searchTimeWindow(0, today))
        assertNull(searchTimeWindow(99, today))
    }

    @Test
    fun `本月是左闭右开`() {
        val (start, end) = searchTimeWindow(1, today)!!
        assertEquals(ms(2026, 1, 1), start)
        assertEquals(ms(2026, 2, 1), end)
        // 1 月 1 日 00:00 算进本月，2 月 1 日 00:00 不算
        assertTrue(ms(2026, 1, 1) >= start && ms(2026, 1, 1) < end)
        assertTrue(!(ms(2026, 2, 1) < end))
    }

    @Test
    fun `上月跨年时落在上一年 12 月`() {
        val (start, end) = searchTimeWindow(2, today)!!
        assertEquals(ms(2025, 12, 1), start)
        assertEquals(ms(2026, 1, 1), end)
    }

    @Test
    fun `近三月跨年时从去年 11 月起`() {
        val (start, end) = searchTimeWindow(3, today)!!
        assertEquals(ms(2025, 11, 1), start)
        assertEquals(ms(2026, 2, 1), end)
    }

    @Test
    fun `今年从 1 月 1 日到明年 1 月 1 日`() {
        val (start, end) = searchTimeWindow(4, today)!!
        assertEquals(ms(2026, 1, 1), start)
        assertEquals(ms(2027, 1, 1), end)
    }

    @Test
    fun `本月只留 1 月的两笔`() {
        val out = filterBySearch(all, SearchFilter(timeKind = 1), cats, today)
        assertEquals(setOf(1L, 2L), out.map { it.id }.toSet())
    }

    @Test
    fun `近三月含上月与上上月`() {
        val out = filterBySearch(all, SearchFilter(timeKind = 3), cats, today)
        assertEquals(setOf(1L, 2L, 3L, 4L), out.map { it.id }.toSet())
    }

    @Test
    fun `按一级分类筛选会连它的二级分类一起命中`() {
        val out = filterBySearch(all, SearchFilter(categoryId = 10), cats, today)
        // 餐饮下的早餐 / 晚餐 + 直接挂在餐饮上的账单
        assertEquals(setOf(1L, 3L, 4L, 5L), out.map { it.id }.toSet())
    }

    @Test
    fun `按二级分类只命中它自己`() {
        val out = filterBySearch(all, SearchFilter(categoryId = 12), cats, today)
        assertEquals(setOf(4L), out.map { it.id }.toSet())
    }

    @Test
    fun `账户筛选对互转两端都算命中`() {
        val list = listOf(
            txn(10, ms(2026, 1, 10), 1000, accountId = 1L, transferToAccountId = 2L),
            txn(11, ms(2026, 1, 11), 2000, accountId = 3L),
            txn(12, ms(2026, 1, 12), 3000, accountId = 2L)
        )
        val out = filterBySearch(list, SearchFilter(accountId = 2L), cats, today)
        assertEquals(setOf(10L, 12L), out.map { it.id }.toSet())
    }

    @Test
    fun `金额区间按实际金额算`() {
        // 原价 100 元、退款 40 元 → 实际 60 元，应落在 50~70 区间
        val refunded = txn(20, ms(2026, 1, 8), 10000, categoryId = 11, refundCents = 4000)
        val list = listOf(refunded, txn(21, ms(2026, 1, 9), 9000))
        val out = filterBySearch(
            list,
            SearchFilter(minCents = 5000, maxCents = 7000),
            cats,
            today
        )
        assertEquals(listOf(20L), out.map { it.id })
    }

    @Test
    fun `金额下限与上限可以单独使用`() {
        val onlyMin = filterBySearch(all, SearchFilter(minCents = 10000), cats, today)
        assertEquals(setOf(2L, 4L), onlyMin.map { it.id }.toSet())
        val onlyMax = filterBySearch(all, SearchFilter(maxCents = 1000), cats, today)
        assertEquals(setOf(5L), onlyMax.map { it.id }.toSet())
    }

    @Test
    fun `多个条件取交集`() {
        val f = SearchFilter(timeKind = 3, categoryId = 10, minCents = 6000)
        val out = filterBySearch(all, f, cats, today)
        // 近三月 + 餐饮（含子类）+ ≥60 元
        assertEquals(setOf(3L, 4L), out.map { it.id }.toSet())
    }

    @Test
    fun `空筛选原样返回`() {
        val out = filterBySearch(all, SearchFilter.EMPTY, cats, today)
        assertEquals(all.map { it.id }, out.map { it.id })
    }

    @Test
    fun `角标只统计真正生效的项`() {
        assertEquals(0, SearchFilter.EMPTY.badgeCount)
        assertEquals(1, SearchFilter(timeKind = 2).badgeCount)
        assertEquals(2, SearchFilter(timeKind = 2, minCents = 100).badgeCount)
        // 上下限只算一项
        assertEquals(1, SearchFilter(minCents = 100, maxCents = 200).badgeCount)
        assertTrue(SearchFilter(minCents = 100).active)
        assertTrue(!SearchFilter(minCents = 0, maxCents = 0).active)
    }
}
