package com.qingjizhang.app

import com.qingjizhang.app.data.Budget
import com.qingjizhang.app.data.BudgetDirection
import com.qingjizhang.app.data.BudgetPeriod
import com.qingjizhang.app.vm.BudgetProgress
import com.qingjizhang.app.vm.budgetAllocation
import com.qingjizhang.app.vm.isCategoryBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 月度预算的分配口径（v2.63.0）。
 *
 * 核心认知：分类预算不是第二套预算，而是**从月度总额里划出去的份额**。
 * ```
 * 总额 3,000 = 餐饮 1,000 + 交通 500 + 购物 800 + 未分配 700
 * ```
 * 这里钉住五件事，每一条都对应界面上一个具体的数字：
 *
 * 1. 没设总额时 `unallocated` 恒为 0（没有池子可分，不能算出「未分配 -2,300」这种数）；
 * 2. 正常拆分时 未分配 = 总额 − Σ分类；
 * 3. 拆多了 `overallocated` 给出差额、`over = true`，但**已分配照算不截断**（界面上要显示真实数字）；
 * 4. 暂停的分类预算不计入已分配（和它进度条显示「已暂停、进度清零」保持一致）；
 * 5. 结转额度算进可用额（`totalCents`），否则 Σ分类 会凭空少一块。
 */
class BudgetAllocationTest {

    private fun progress(
        amount: Long,
        enabled: Boolean = true,
        carried: Long = 0L,
        categoryId: Long = 1L,
        recurKind: Int = BudgetPeriod.MONTHLY
    ): BudgetProgress {
        val budget = Budget(
            id = 1L,
            ledgerId = 1L,
            name = "分类",
            startMillis = 0L,
            endMillis = 0L,
            amountCents = amount,
            direction = BudgetDirection.EXPENSE,
            categoryId = categoryId,
            recurKind = recurKind,
            enabled = enabled
        )
        // carriedCents 在构造里给，usedCents 给 0 —— 分配只看额度，不看花掉多少
        return BudgetProgress(budget = budget, usedCents = 0L, phase = 1, carriedCents = carried)
    }

    @Test
    fun `没设总额时不产生负数未分配`() {
        val a = budgetAllocation(0L, listOf(progress(100_000L), progress(50_000L)))
        assertFalse(a.hasTotal)
        assertEquals(0L, a.unallocated)   // coerceAtLeast(0) 生效：没有池子就没有「未分配」
        assertEquals(0L, a.overallocated)
        assertFalse(a.over)
        assertEquals(0L, a.available)
        assertEquals(0f, a.ratio, 0.0001f)
    }

    @Test
    fun `正常拆分`() {
        // 总额 3,000 = 1,000 + 500 + 800 + 未分配 700
        val a = budgetAllocation(
            300_000L,
            listOf(progress(100_000L), progress(50_000L), progress(80_000L))
        )
        assertEquals(230_000L, a.allocated)
        assertEquals(70_000L, a.unallocated)
        assertEquals(0L, a.overallocated)
        assertFalse(a.over)
        assertTrue(a.hasTotal)
        assertEquals(230_000f / 300_000f, a.ratio, 0.0001f)
    }

    @Test
    fun `拆多了只提示不截断`() {
        val a = budgetAllocation(300_000L, listOf(progress(200_000L), progress(150_000L)))
        assertEquals(350_000L, a.allocated)
        assertEquals(50_000L, a.overallocated)
        assertEquals(0L, a.unallocated)
        assertTrue(a.over)
        // 比例封顶 100%，但不能因为封顶就把 allocated 改小
        assertEquals(1f, a.ratio, 0.0001f)
        assertEquals(0L, a.available)
    }

    @Test
    fun `暂停的分类预算不占额度`() {
        val a = budgetAllocation(
            300_000L,
            listOf(progress(100_000L), progress(80_000L, enabled = false))
        )
        assertEquals(100_000L, a.allocated)
        assertEquals(200_000L, a.unallocated)
    }

    @Test
    fun `结转额度计入已分配`() {
        val a = budgetAllocation(300_000L, listOf(progress(100_000L, carried = 20_000L)))
        assertEquals(120_000L, a.allocated)
        assertEquals(180_000L, a.unallocated)
    }

    @Test
    fun `分类预算判定只看分类加每月`() {
        // 挂了分类 + 每月循环 = 分类预算（从总额里划分）
        assertTrue(progress(1L).budget.isCategoryBudget())
        // 挂了分类但不按月 = 时段预算（独立）
        assertFalse(progress(1L, recurKind = BudgetPeriod.WEEKLY).budget.isCategoryBudget())
        // 每月但不挂分类 = 时段预算（独立的每月额度）
        assertFalse(progress(1L, categoryId = 0L).budget.isCategoryBudget())
    }
}
