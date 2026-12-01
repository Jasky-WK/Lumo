package com.qingjizhang.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 分类管理「点不动」三轮修复的静态守卫（v2.83.0）。
 *
 * 这个页面在 v2.80.1 / v2.82.0 / v2.83.0 连着修了三次，每次都是同一类病：
 * **把点击落点交给一个会浮动或会残留在屏幕上的东西**。踩过的三种：
 *
 * 1. 行内 `DropdownMenu`（Popup）—— 锚点在滚动容器里，滚动后菜单算到屏幕外；
 * 2. 页面内玻璃浮层 —— 遮罩是全屏 `clickable`，面板没画出来就变成「看不见但吃触摸」的板；
 * 3. 居中 `AppDialog`（280dp 卡片）—— 盖在列表中间，点列表时事件落在窗口上，
 *    表现就是「下面那片点不动」，而且屏幕上完全看不出多了个窗口。
 *
 * 这类错误编译能过、单测能过，只有真机上用手指才发现，所以在这里做源码静态检查：
 * 守住「不用 Popup / 不用居中窗口当操作面板 / 整行点击必须是展开收起」这三条。
 */
class CategoryTapRegressionTest {

    private val source: String by lazy {
        val candidates = listOf(
            "src/main/java/com/qingjizhang/app/ui/CategoryScreen.kt",
            "app/src/main/java/com/qingjizhang/app/ui/CategoryScreen.kt"
        ).map(::File)
        val f = candidates.firstOrNull { it.isFile }
            ?: error("找不到 CategoryScreen.kt，CWD = ${File("").absolutePath}")
        // 去掉注释再检查：注释里为了解释历史会提到这些名字
        f.readText()
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
            .replace(Regex("//[^\\n]*"), " ")
    }

    /** ① 滚动容器里禁止 Popup 系（DropdownMenu / 裸 Popup）：锚点矩形滚动后与真实落点错开 */
    @Test
    fun `分类页不使用Popup系菜单`() {
        assertFalse(
            "分类管理页不允许出现 DropdownMenu / Popup：它们按锚点矩形定位，" +
                "在 verticalScroll 里滚动后会和真实落点错开（菜单飘到屏幕外 = 点了没反应）",
            source.contains("DropdownMenu(") || source.contains("Popup(")
        )
    }

    /** ② 操作面板必须是底部面板：整宽贴底，出现就是一大块，不存在「弹了看不见还在吃触摸」 */
    @Test
    fun `操作面板与合并选择走底部面板`() {
        assertTrue(
            "操作面板 / 合并目标选择必须用 ModalBottomSheet（整宽贴底），" +
                "不能再回到居中 AppDialog —— 280dp 的居中窗口盖在列表正中间，" +
                "会让用户点列表时事件落到窗口上，表现成「下面点不动」",
            source.contains("ModalBottomSheet(")
        )
        listOf("CategoryActionsSheet", "CategoryPickSheet").forEach { fn ->
            val body = functionBody(fn)
            assertTrue("$fn 应该用 ModalBottomSheet 实现", body.contains("ModalBottomSheet("))
            assertFalse(
                "$fn 不允许用 AppDialog：居中窗口会盖住列表并吃掉下面的触摸",
                body.contains("AppDialog(")
            )
        }
    }

    /** ③ 一级分类整行点击＝展开 / 收起（纯状态），不是弹面板 */
    @Test
    fun `一级分类整行点击是展开收起`() {
        assertTrue(
            "一级分类的整行 clickable 必须是展开 / 收起（纯内存状态，点了必有反应）；" +
                "弹操作面板走行尾独立的 ⋯",
            source.contains("clickable { expanded[parent.id] = !isOpen }")
        )
        assertFalse(
            "整行点击不能直接弹操作面板：整行弹窗会把行本身变成「看不见的触发器」，" +
                "而且和行尾 ⋯ 抢同一个动作",
            source.contains("clickable { actionsFor = parent }")
        )
        // 行尾必须同时有「箭头」和「⋯」两个独立 44dp 目标
        assertTrue("行尾要保留展开箭头", source.contains("KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown"))
        assertTrue("行尾要有操作入口 ⋯", source.contains("Icons.Rounded.MoreVert"))
    }

    /** 取某个顶层函数的函数体（按 4 空格缩进的 `}` 收尾，够用且不依赖语法树） */
    private fun functionBody(name: String): String {
        val lines = source.lines()
        val start = lines.indexOfFirst { it.contains("fun $name(") }
        require(start >= 0) { "找不到函数 $name" }
        var end = start + 1
        while (end < lines.size && lines[end] != "}") end++
        return lines.subList(start, minOf(end + 1, lines.size)).joinToString("\n")
    }
}
