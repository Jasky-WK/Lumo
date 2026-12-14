package com.qingjizhang.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 胶囊与圆角的静态守卫（v2.87.0 建，v2.88.0 随票根下线收窄）。
 *
 * 这一版收编了 9 处各自实现的胶囊。收编容易在后续版本里「走回去」：
 * 新页面顺手再写一个私有 Chip、圆角语义档被随手改数。
 * 这些错误编译能过、单测能过，只有肉眼才看得出来，所以在这里做源码检查。
 */
class ChipTicketGuardTest {

    private val uiRoot: File by lazy {
        listOf(
            File("src/main/java/com/qingjizhang/app/ui"),
            File("app/src/main/java/com/qingjizhang/app/ui")
        ).firstOrNull { it.isDirectory }
            ?: error("找不到 ui 目录，CWD = ${File("").absolutePath}")
    }

    private fun file(rel: String): File = File(uiRoot, rel).also {
        check(it.isFile) { "找不到 $rel，CWD = ${File("").absolutePath}" }
    }

    private fun code(f: File): String = f.readText()
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
        .replace(Regex("//[^\\n]*"), " ")

    /**
     * 取一个函数声明后面的「函数体」。
     *
     * 不能简单截固定长度：`SmallChip` 改成一行委托后，后面紧跟的 `BottomButton` 里有
     * `.clip()/.background()`，会被算到它头上（v2.87.0 第一次跑守卫就被这个坑了）。
     * 这里先跳过长参数表的圆括号，再看是 `=`（表达式体 → 返回 null，说明已经是委托）
     * 还是 `{`（走大括号配对）。
     */
    private fun bodyAfter(text: String, declEnd: Int): String? {
        var i = declEnd
        // 跳过参数表
        while (i < text.length && text[i] != '(') i++
        if (i >= text.length) return null
        var depth = 0
        while (i < text.length) {
            when (text[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) { i++; break }
                }
            }
            i++
        }
        while (i < text.length && text[i].isWhitespace()) i++
        if (i >= text.length) return null
        if (text[i] == '=') return null
        if (text[i] != '{') return null
        val open = i
        depth = 0
        while (i < text.length) {
            when (text[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return text.substring(open, i + 1)
                }
            }
            i++
        }
        return text.substring(open)
    }

    /** ① 除 AppChip.kt 之外，任何 *Chip 函数都必须是一行委托，不许再自己画底和圆角 */
    @Test
    fun `全站胶囊只有 AppChip 一份实现`() {
        val impl = file("components/AppChip.kt")
        val chipDecl = Regex("""fun\s+\w*Chip\s*\(""")
        // DateChip 是「日期选择行」（文字 + › 箭头），不是胶囊；名字带 Chip 是历史原因
        val allowed = setOf("DateChip")

        val offenders = mutableListOf<String>()
        uiRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it != impl }
            .forEach { f ->
                val text = code(f)
                chipDecl.findAll(text).forEach { m ->
                    val name = Regex("""fun\s+(\w+)""").find(m.value)?.groupValues?.get(1).orEmpty()
                    if (name in allowed) return@forEach
                    val body = bodyAfter(text, m.range.last) ?: return@forEach
                    if (body.contains(".background(") && body.contains("ContShapes.")) {
                        offenders += "${f.name}: fun $name"
                    }
                }
            }

        assertTrue(
            "这些 *Chip 还在自己画底和圆角，应当改成一行 AppChip(...) 委托：$offenders",
            offenders.isEmpty()
        )
    }

    /** ② AppChip 必须保留「挤开」：选中时变宽 + 缩放，且走动画规格（关闭档才能降级） */
    @Test
    fun `AppChip 的挤开效果不会被删掉`() {
        val s = code(file("components/AppChip.kt"))
        assertTrue("选中态必须真的变宽（邻居才有位置可让）", s.contains("size.hPad + 2.dp"))
        assertTrue("选中态必须有缩放", s.contains("1.035f"))
        assertTrue("宽度变化必须走 animateDpAsState", s.contains("animateDpAsState"))
        assertTrue("尺寸变化必须走 animateContentSize", s.contains("animateContentSize"))
        assertTrue("动画规格必须取 LocalAppMotion，不许写字面量 spring", s.contains("LocalAppMotion.current"))
        assertTrue("三档尺寸缺一不可", s.contains("Small(") && s.contains("Normal(") && s.contains("Large("))
    }

    @Test
    fun `记账分类选中反馈跟随全局动效档位`() {
        val s = code(file("AddEntrySheet.kt"))
        assertTrue("分类圆底色应平滑切换", s.contains("categorySelectionColor"))
        assertTrue("分类图标色应平滑切换", s.contains("categorySelectionIcon"))
        assertTrue("分类文字色应平滑切换", s.contains("categorySelectionLabel"))
        assertTrue("分类选中缩放应平滑切换", s.contains("categorySelectionScale"))
        assertTrue("分类反馈应使用全局动效", s.contains("val motion = LocalAppMotion.current") && s.contains("animationSpec = motion.quick(160)"))
    }

    /**
     * ③ 票根已下线（v2.88.0）。
     *
     * v2.87.0 试过「账单行做成撕票」：主区 + 存根 + 锯齿缺口。实际装上真机后判定
     * **太花**——一屏 12 行全是锯齿，读金额的眼睛被缺口反复打断，深色主题下存根色和
     * 主区还几乎一样。整块撤掉，连文件一起删。
     *
     * 这条守卫是防止有人从 git 里把它捡回来：票根的代价不是那 180 行代码，
     * 而是 `SwipeRow` 要为它多出 `shape` / `contentBackground` 两个参数，
     * 让「行」的底座不再是一处定义。
     */
    @Test
    fun `票根不许再引入`() {
        val offenders = mutableListOf<String>()
        uiRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { f ->
                val text = code(f)
                // 文件本身不存在时 file() 会报错，所以这里只扫存在的文件
                listOf("TicketRow", "TicketShape", "Ticket.shape").forEach { bad ->
                    if (text.contains(bad)) offenders += "${f.name}: $bad"
                }
            }
        assertTrue("票根已在 v2.88.0 下线，这些文件又引用了它：$offenders", offenders.isEmpty())
    }

    /** ④ 圆角语义档的数值是实测值，改动等于改设计规范 */
    @Test
    fun `圆角语义档与实测一致`() {
        val t = code(file("theme/Tokens.kt"))
        // 只在 `object Radius {` 这一段里数：TypeScale 里也有 `val hero`（＝display），
        // 不限定范围会被它多算一个（v2.87.0 第一次跑守卫的第二个坑）
        val start = t.indexOf("object Radius {")
        assertTrue("Tokens.kt 里找不到 object Radius", start >= 0)
        var depth = 0
        var end = t.length
        var i = t.indexOf('{', start)
        while (i < t.length) {
            when (t[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) { end = i; break }
                }
            }
            i++
        }
        val radius = t.substring(start, end)

        mapOf(
            "cell" to "12.dp",
            "field" to "14.dp",
            "chip" to "18.dp",
            "row" to "22.dp",
            "card" to "24.dp",
            "hero" to "26.dp",
            "sheet" to "28.dp",
            "panel" to "36.dp"
        ).forEach { (name, v) ->
            assertTrue("Radius.$name 应为 $v", radius.contains("val $name = $v"))
        }
        assertEquals(
            "语义档必须正好 8 个（多了说明有人随手加档）",
            8,
            Regex("""val (cell|field|chip|row|card|hero|sheet|panel) =""").findAll(radius).count()
        )
    }
}
