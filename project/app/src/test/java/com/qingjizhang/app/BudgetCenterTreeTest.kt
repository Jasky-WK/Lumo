package com.qingjizhang.app

import com.qingjizhang.app.data.Budget
import com.qingjizhang.app.ui.flattenBudgetTree
import com.qingjizhang.app.vm.BudgetProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预算中心的层级铺开（v2.62.0）。
 *
 * 预算中心把「分类预算」和「时段预算」分两段展示，时段预算那一段要按父子关系铺开：
 * 父在上、子缩进。这里钉住三条，都是真机上很难一眼看出来的：
 *
 * 1. 子预算紧跟在自己的父预算后面，不会被别家父预算插到中间；
 * 2. 孤儿（parentId 指向一条已经不存在的预算）当成顶层显示，不能消失；
 * 3. 环数据（A 的父是 B、B 的父是 A）不能让任何一条丢失 —— 宁可顺序丑，不能丢数据。
 */
class BudgetCenterTreeTest {

    private var nextId = 1L

    private fun p(parentId: Long = 0L, name: String = "预算"): BudgetProgress {
        val id = nextId++
        return BudgetProgress(
            budget = Budget(
                id = id,
                ledgerId = 1L,
                name = "$name$id",
                startMillis = 0L,
                endMillis = 0L,
                amountCents = 100_00L,
                parentId = parentId
            ),
            usedCents = 0L,
            phase = 1
        )
    }

    private fun ids(list: List<Pair<BudgetProgress, Boolean>>) =
        list.map { it.first.budget.id }

    @Test
    fun `子预算紧跟父预算，排在下一个父预算之前`() {
        val parentA = p(name = "A")
        val childA1 = p(parentId = parentA.budget.id, name = "A-1")
        val childA2 = p(parentId = parentA.budget.id, name = "A-2")
        val parentB = p(name = "B")

        // 故意打乱输入顺序：库里按 createdAt 出来，父不一定在前面
        val out = flattenBudgetTree(listOf(childA1, parentA, parentB, childA2))

        assertEquals(
            listOf(parentA.budget.id, childA1.budget.id, childA2.budget.id, parentB.budget.id),
            ids(out)
        )
        // 缩进标记：父 false、子 true
        assertEquals(listOf(false, true, true, false), out.map { it.second })
    }

    @Test
    fun `孤儿预算当顶层显示，不会消失`() {
        val orphan = p(parentId = 999L, name = "孤儿")
        val normal = p(name = "普通")
        val out = flattenBudgetTree(listOf(orphan, normal))

        assertEquals(2, out.size)
        assertTrue(out.none { it.second })
        assertTrue(ids(out).contains(orphan.budget.id))
    }

    @Test
    fun `环数据每条都保留`() {
        val a = p(name = "A")
        val b = p(parentId = a.budget.id, name = "B")
        // 人为造环：A 的父改成 B
        val aCyclic = a.copy(budget = a.budget.copy(parentId = b.budget.id))

        val out = flattenBudgetTree(listOf(aCyclic, b))
        assertEquals(2, out.size)
        assertEquals(setOf(a.budget.id, b.budget.id), ids(out).toSet())
    }

    @Test
    fun `空列表返回空`() {
        assertTrue(flattenBudgetTree(emptyList()).isEmpty())
    }

    @Test
    fun `三条同级父预算保持输入顺序`() {
        val x = p(name = "X")
        val y = p(name = "Y")
        val z = p(name = "Z")
        val out = flattenBudgetTree(listOf(x, y, z))
        assertEquals(
            listOf(x.budget.id, y.budget.id, z.budget.id),
            ids(out)
        )
    }
}
