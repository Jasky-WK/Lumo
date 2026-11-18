package com.qingjizhang.app

import com.qingjizhang.app.vm.HOME_MODULE_DEFAULT
import com.qingjizhang.app.vm.canNudge
import com.qingjizhang.app.vm.normalizeModuleOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.67.0 · 首页模块带的顺序整理。
 *
 * 顺序是存成 id 串的（`home_module_order`），跨版本读写时要能兜住三种坏数据：
 * 不认识的 id、重复的 id、以及「这个版本新增了模块，老数据里没有」。
 *
 * 三条要求：
 * 1. 用户排过的顺序**原样保留**（第一项就是首页第一张卡）；
 * 2. 新模块补在**末尾**，不许插到前面把用户熟悉的东西顶走；
 * 3. 坏数据不能凭空多出一张卡（重复 id）也不能留个洞（未知 id）。
 */
class HomeModuleOrderTest {

    @Test
    fun `没存过时用默认顺序`() {
        assertEquals(HOME_MODULE_DEFAULT, normalizeModuleOrder(emptyList()))
        assertEquals(HOME_MODULE_DEFAULT, normalizeModuleOrder(listOf("", " ", ",")))
    }

    @Test
    fun `用户排过的顺序原样保留`() {
        val mine = listOf("lend", "budget", "reimburse", "saving", "arap", "recurring")
        assertEquals(mine, normalizeModuleOrder(mine))
    }

    @Test
    fun `老数据缺新模块时补在末尾`() {
        // 假设这是 v2.67 之前存的：只有前五个，没有报销
        val old = listOf("saving", "budget", "recurring", "arap", "lend")
        val fixed = normalizeModuleOrder(old)
        assertEquals(4, fixed.indexOf("lend"))
        assertEquals("reimburse", fixed.last())
        // 前五项的顺序一位都不能动
        assertEquals(old, fixed.take(5))
    }

    @Test
    fun `未知 id 被丢掉且不影响其它顺序`() {
        val dirty = listOf("whatsapp", "budget", "telegram", "saving")
        val fixed = normalizeModuleOrder(dirty)
        assertEquals("budget", fixed[0])
        assertEquals("saving", fixed[1])
        assertEquals(HOME_MODULE_DEFAULT.size, fixed.size)
        assertTrue(fixed.none { it == "whatsapp" || it == "telegram" })
    }

    @Test
    fun `重复 id 只留第一次`() {
        val dup = listOf("budget", "budget", "saving", "budget")
        val fixed = normalizeModuleOrder(dup)
        assertEquals(fixed.size, fixed.distinct().size)
        assertEquals("budget", fixed[0])
        assertEquals("saving", fixed[1])
    }

    @Test
    fun `整理结果永远是全集`() {
        // 任何输入都不该丢模块、也不该多模块
        listOf(
            emptyList(),
            listOf("budget"),
            listOf("lend", "lend", "lend"),
            listOf("nope", "reimburse")
        ).forEach { input ->
            assertEquals(HOME_MODULE_DEFAULT.toSet(), normalizeModuleOrder(input).toSet())
            assertEquals(HOME_MODULE_DEFAULT.size, normalizeModuleOrder(input).size)
        }
    }

    // ---------------- v2.68.0：排序面板的「还能不能上下移」 ----------------

    @Test
    fun `排序面板里能跳过被功能开关关掉的模块`() {
        // 应收应付 / 借贷在开关里关掉了，首页上画不出来，排序面板也不列它们。
        // 但持久化的顺序里它们还占着位置 —— 判断上下箭头是否可用时，必须跳过它们，
        // 否则「攒钱」的上移只是和看不见的 arap 换了个位置，用户点了没反应。
        val order = listOf("arap", "budget", "saving", "lend")
        val among = setOf("budget", "saving")

        assertTrue(canNudge(order, "saving", -1, among))
        assertEquals(false, canNudge(order, "budget", -1, among))
        assertEquals(false, canNudge(order, "saving", 1, among))
        assertTrue(canNudge(order, "budget", 1, among))
    }

    @Test
    fun `不在面板里的模块永远不能挪`() {
        val order = listOf("budget", "saving")
        assertEquals(false, canNudge(order, "arap", -1, setOf("budget", "saving")))
        assertEquals(false, canNudge(order, "budget", 0, setOf("budget", "saving")))
    }
}
