package com.qingjizhang.app

import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.util.categoryPathLabel
import com.qingjizhang.app.util.orderedCategories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.57.0：分类列表的「父子归组」。
 *
 * 这个函数修的是一个真实 bug：批量改分类的弹窗里，「└ 午餐」会出现在「交通出行」下面，
 * 用户以为点的是交通出行的午餐，实际点中的是餐饮美食的午餐。
 *
 * 根因是 `CategoryDao.observeByLedger` 只按 `type, sortOrder, id` 排 —— `sortOrder`
 * 是全局自增流水号（分类管理页里一级、二级各自独立编号），所以父子在列表里是交错的。
 */
class CatOrderTest {

    private fun cat(
        id: Long,
        name: String,
        parentId: Long = 0L,
        sort: Int = 0,
        type: CategoryType = CategoryType.EXPENSE
    ) = Category(
        id = id,
        ledgerId = 1L,
        name = name,
        type = type,
        sortOrder = sort,
        parentId = parentId
    )

    /** 输入就是 Dao 给出的顺序：type, sortOrder, id —— 父子交错 */
    private val interleaved = listOf(
        cat(1, "餐饮美食", sort = 0),
        cat(2, "房租物业", parentId = 1, sort = 1),
        cat(3, "交通出行", sort = 2),
        cat(4, "午餐", parentId = 1, sort = 3),
        cat(5, "打车", parentId = 3, sort = 4),
        cat(6, "居家生活", sort = 5)
    )

    @Test
    fun `二级分类紧跟它的父级`() {
        val out = orderedCategories(interleaved).map { it.name }
        assertEquals(
            listOf("餐饮美食", "房租物业", "午餐", "交通出行", "打车", "居家生活"),
            out
        )
    }

    @Test
    fun `一级分类之间的相对顺序不变`() {
        val out = orderedCategories(interleaved).filter { it.parentId == 0L }.map { it.name }
        assertEquals(listOf("餐饮美食", "交通出行", "居家生活"), out)
    }

    @Test
    fun `子分类之间也保持原有先后`() {
        // 房租物业(sort=1) 在 午餐(sort=3) 之前
        val kids = orderedCategories(interleaved).filter { it.parentId == 1L }.map { it.name }
        assertEquals(listOf("房租物业", "午餐"), kids)
    }

    @Test
    fun `一项都不丢 长度不变`() {
        assertEquals(interleaved.size, orderedCategories(interleaved).size)
    }

    @Test
    fun `父级不在列表里的孤儿当成一级`() {
        // 父级被删了 / 跨账本引用：不能让它从界面上消失（否则账单会显示「未分类」）
        val orphan = listOf(cat(9, "孤儿子类", parentId = 999L, sort = 0), cat(10, "交通出行", sort = 1))
        val out = orderedCategories(orphan).map { it.name }
        assertTrue("孤儿必须在列表里：$out", out.contains("孤儿子类"))
        assertEquals(2, out.size)
    }

    @Test
    fun `环状坏数据不会让分类消失`() {
        // A 的父是 B、B 的父是 A —— 两个都不满足「parentId == 0」，归组会漏掉它们
        val cycle = listOf(cat(20, "A", parentId = 21), cat(21, "B", parentId = 20))
        val out = orderedCategories(cycle)
        assertEquals(2, out.size)
        assertEquals(setOf(20L, 21L), out.map { it.id }.toSet())
    }

    @Test
    fun `单元素与空列表原样返回`() {
        assertEquals(emptyList<Category>(), orderedCategories(emptyList()))
        assertEquals(1, orderedCategories(listOf(cat(1, "餐饮美食"))).size)
    }
    @Test
    fun `二级分类带父级路径 同名也能分开`() {
        // 用户账本里真的同时存在一级「午餐」和「餐饮美食 / 午餐」
        val lunchTop = cat(30, "午餐", sort = 0)
        val food = cat(31, "餐饮美食", sort = 1)
        val lunchSub = cat(32, "午餐", parentId = 31, sort = 2)
        val all = listOf(lunchTop, food, lunchSub)
        assertEquals("午餐", categoryPathLabel(all, lunchTop))
        assertEquals("　└ 餐饮美食 / 午餐", categoryPathLabel(all, lunchSub))
    }

    @Test
    fun `父级缺失时退回只显示自己的名字`() {
        val orphan = cat(40, "午餐", parentId = 999, sort = 0)
        assertEquals("午餐", categoryPathLabel(listOf(orphan), orphan))
    }
}
