package com.qingjizhang.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 分类管理「点不动」四轮修复的静态守卫（v2.84.0）。
 *
 * 这个页面连着修了四次，每次都是同一类病：**把「点完之后要看到的东西」交给一个窗口**。
 * 踩过的四种：
 *
 * 1. 行内 `DropdownMenu`（Popup）—— 锚点在滚动容器里，滚动后菜单算到屏幕外；
 * 2. 页面内玻璃浮层 —— 遮罩是全屏 `clickable`，面板没画出来就变成「看不见但吃触摸」的板；
 * 3. 居中 `AppDialog`（280dp 卡片）—— 盖在列表中间，点列表时事件落在窗口上；
 * 4. `ModalBottomSheet`—— 用户实测点行尾 ⋯ 依然不出面板。
 *
 * v2.84.0 的结论：**操作面板不再交给任何窗口，就地在行下面展开**。
 * 这类错误编译能过、单测能过，只有真机上用手指才发现，所以在这里做源码静态检查。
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

    /** ① 操作入口必须就地展开：不许再用任何浮层 / 弹窗承载操作按钮 */
    @Test
    fun `分类页操作区不使用任何弹窗或浮层`() {
        listOf(
            "ModalBottomSheet(" to "底部面板在真机上出不来（v2.83.0 实测），别再用",
            "DropdownMenu(" to "锚点在滚动容器里，滚动后会和真实落点错开",
            "Popup(" to "同上，锚点矩形不可靠",
            "AlertDialog(" to "裸 AlertDialog 不跟主题，且同样是居中窗口",
            "ConfirmDialog(" to "删除 / 合并确认已改成就地二次确认，不要再弹确认框",
            "GlassOverlay(" to "浮层遮罩会吃掉下层触摸"
        ).forEach { (token, why) ->
            assertFalse("分类管理页不允许出现 $token —— $why", source.contains(token))
        }
    }

    /** ② 操作区必须是行内组件，且 ⋯ 专门负责切换它 */
    @Test
    fun `点行尾省略号就地展开操作区`() {
        assertTrue(
            "操作区必须由 CategoryInlineActions 就地渲染（同一 Column 里多出来的一段）",
            source.contains("CategoryInlineActions(")
        )
        assertTrue(
            "行尾 ⋯ 的点击必须切换 actionFor（纯内存状态，点了必然有视觉变化）",
            source.contains("actionFor = if (actionOpen) null else parent.id")
        )
        // 操作区要能覆盖到原来的全部动作
        listOf("编辑", "加二级", "上移", "下移", "隐藏", "合并", "删除").forEach { label ->
            assertTrue("操作区缺少「$label」入口", source.contains("\"$label\""))
        }
    }

    /** ③ 一级分类整行点击＝展开 / 收起（纯状态），不是弹面板 */
    @Test
    fun `一级分类整行点击是展开收起`() {
        assertTrue(
            "一级分类的整行 clickable 必须是展开 / 收起（纯内存状态，点了必有反应）",
            source.contains("clickable { expanded[parent.id] = !isOpen }")
        )
        assertFalse(
            "整行点击不能弹操作面板：整行弹窗会把行本身变成「看不见的触发器」",
            source.contains("clickable { actionFor = parent.id }")
        )
        // 行尾必须同时有「箭头」和「⋯」两个独立 44dp 目标
        assertTrue("行尾要保留展开箭头", source.contains("KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown"))
        assertTrue("行尾要有操作入口 ⋯", source.contains("Icons.Rounded.MoreVert"))
    }

    /** ④ 整行 clickable 只能挂在左侧内容区上，不能挂在容纳图标的 Row 上 */
    @Test
    fun `点击区三段互不重叠`() {
        val idx = source.indexOf("clickable { expanded[parent.id] = !isOpen }")
        require(idx > 0) { "找不到整行 clickable" }
        // 往前 200 字符内必须出现 weight(1f)：说明 clickable 挂在左侧内容区
        val before = source.substring(maxOf(0, idx - 200), idx)
        assertTrue(
            "整行 clickable 必须挂在 weight(1f) 的左侧内容区上；" +
                "挂到含箭头 / ⋯ 的外层 Row 上会让父子两层抢同一个点击",
            before.contains("weight(1f)")
        )
    }

    /**
     * ⑤ 列表容器必须是 LazyColumn，且底部留白要够厚（v2.84.1）。
     *
     * 这是「点不动」的真正原因：整页一个两千多 dp 高的 `Column(verticalScroll)` 里塞
     * 几十行，超出视口的那几行看得见、滚得动，但触摸打不到（10 个分类全展开时是第 9、10 个）。
     * 同时底部只留 `navBottom + 26dp`，最后 1~2 行还压在系统手势的触摸区里。
     */
    @Test
    fun `列表用LazyColumn且底部留白足够`() {
        assertTrue("分类列表必须用 LazyColumn", source.contains("LazyColumn("))
        assertFalse(
            "分类列表不能退回 Column + verticalScroll：长内容会让视口外的行触摸失效",
            Regex("Column\\([^)]*verticalScroll").containsMatchIn(source)
        )
        assertTrue(
            "底部留白必须 ≥ 96dp（手势导航最下面那条会吃掉触摸），当前写法要含 bottomPad",
            source.contains("+ 96.dp") && source.contains("bottom = bottomPad")
        )
    }
}
