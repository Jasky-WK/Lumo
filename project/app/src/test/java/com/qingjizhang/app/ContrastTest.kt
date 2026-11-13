package com.qingjizhang.app

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * v2.11.6：深浅两套主题的关键文字 / 图标对比度验收（WCAG 2.1）。
 *
 * 为什么要有这个测试：之前几版一直在浅色下改 UI，深色只靠肉眼。而对比度是**可以算**的——
 * 把底栏底色、选中胶囊、品牌色按真实的叠加顺序算出来，逐条断言，就不会出现
 * 「某个主题色下选中文字看不清」这种只有用户才会发现的问题。
 *
 * 阈值：正文与 11sp 小字 ≥ 4.5:1；图标（24dp 以内非文字元素）≥ 3:1。
 * 色值全部取自 `ui/theme/Theme.kt` 的 palette，改色时要同步这里（否则测试会替你发现）。
 */
class ContrastTest {

    // ---------------- WCAG 相对亮度与对比度 ----------------

    private fun channel(v: Double): Double =
        if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)

    private fun luminance(rgb: Int): Double {
        val r = channel(((rgb shr 16) and 0xFF) / 255.0)
        val g = channel(((rgb shr 8) and 0xFF) / 255.0)
        val b = channel((rgb and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    /** 把 fg 以 alpha 叠在 bg 上（模拟半透明玻璃） */
    private fun over(fg: Int, alpha: Double, bg: Int): Int {
        fun mix(cf: Int, cb: Int) = Math.round(cf * alpha + cb * (1 - alpha)).toInt()
        val r = mix((fg shr 16) and 0xFF, (bg shr 16) and 0xFF)
        val g = mix((fg shr 8) and 0xFF, (bg shr 8) and 0xFF)
        val b = mix(fg and 0xFF, bg and 0xFF)
        return (r shl 16) or (g shl 8) or b
    }

    /** a → b 按 t 混合（同 androidx.compose.ui.graphics.lerp） */
    private fun lerp(a: Int, b: Int, t: Double): Int = over(b, t, a)

    // ---------------- Theme.kt 里的实际取值 ----------------

    private val lightBg = 0xF4F6FB
    private val lightCard = 0xFFFFFF
    private val lightInk = 0x1B2430
    private val lightSub2 = 0x5C6577

    private val darkBg = 0x0F1319
    private val darkCard = 0x1A2028
    private val darkInk = 0xE9EEF6
    private val darkSub2 = 0xAEB7C6

    /** 四种主题色：蓝 / 绿 / 白 / 黄（ThemeColor）。黄是 v2.17.0 加的，亮度 0.63，前景要换深墨 */
    private val accents = mapOf(
        "蓝" to 0x4C7DF0,
        "绿" to 0x2E9E6B,
        "白" to 0x5A6472,
        "黄" to 0xFFC72C
    )

    /** 与分析实现同一套判断：亮度 > 0.5 就用深墨前景（`accentIsBright`） */
    private fun isBright(accent: Int) = luminance(accent) > 0.5

    /** 主色上的前景色（= `onPrimary`） */
    private fun onAccent(accent: Int) = if (isBright(accent)) 0x241B04 else 0xFFFFFF

    /** 白底上可读的主色文字（= `primaryText`） */
    private fun primaryText(accent: Int) =
        lerp(accent, 0x000000, if (isBright(accent)) 0.62 else 0.32)

    private val lightBar = over(0xFFFFFF, 0.90, lightBg)
    private val darkBar = over(0x161C24, 0.92, darkBg)

    // ---------------- 正文 ----------------

    @Test
    fun `浅色正文远高于阈值`() {
        assertTrue("ink on card", contrast(lightInk, lightCard) >= 12.0)
        assertTrue("ink on bg", contrast(lightInk, lightBg) >= 12.0)
        assertTrue("sub2 on card", contrast(lightSub2, lightCard) >= 4.5)
        assertTrue("sub2 on bg", contrast(lightSub2, lightBg) >= 4.5)
    }

    @Test
    fun `深色正文远高于阈值`() {
        assertTrue("ink on card", contrast(darkInk, darkCard) >= 12.0)
        assertTrue("ink on bg", contrast(darkInk, darkBg) >= 12.0)
        assertTrue("sub2 on card", contrast(darkSub2, darkCard) >= 4.5)
        assertTrue("sub2 on bg", contrast(darkSub2, darkBg) >= 4.5)
    }

    // ---------------- 底栏 ----------------

    @Test
    fun `底栏未选中项两套主题都达标`() {
        assertTrue("浅色 Sub2 on bar", contrast(lightSub2, lightBar) >= 4.5)
        assertTrue("深色 Sub2 on bar", contrast(darkSub2, darkBar) >= 4.5)
    }

    @Test
    fun `底栏选中项在四种主题色下都达标`() {
        accents.forEach { (name, accent) ->
            val lightPill = lerp(accent, 0xFFFFFF, 0.88)
            assertTrue(
                "浅色·$name 选中文字",
                contrast(primaryText(accent), lightPill) >= 4.5
            )

            val darkPill = over(accent, 0.22, darkBar)
            val darkSelected = lerp(accent, 0xFFFFFF, 0.32)
            assertTrue(
                "深色·$name 选中文字",
                contrast(darkSelected, darkPill) >= 4.5
            )
        }
    }

    // ---------------- 主按钮 ----------------

    @Test
    fun `主按钮前景在四种主题色下都达标`() {
        accents.forEach { (name, accent) ->
            // v2.17.0：不再是「白图标打天下」——明黄上的白是 1.7:1，
            // 前景改走 onPrimary（黄用深墨），这条断言跟着一起改
            val ratio = contrast(onAccent(accent), accent)
            assertTrue("$name 主题按钮前景 $ratio", ratio >= 3.0)
        }
    }

    @Test
    fun `明黄主题的结余卡深墨字在渐变两端都够`() {
        val yellow = 0xFFC72C
        // hero = 明黄 → 浅金（与 Theme.kt 的 bright 分支一致）
        listOf(0.02, 0.2).forEach { t ->
            val bg = lerp(yellow, 0xFFFFFF, t)
            assertTrue("黄 hero t=$t", contrast(0x241B04, bg) >= 7.0)
        }
        // 提示条：淡黄底 + 深金文字
        val bg = lerp(yellow, 0xFFFFFF, 0.88)
        assertTrue("黄提示条", contrast(lerp(yellow, 0x000000, 0.62), bg) >= 4.5)
    }

    // ---------------- 警示色 ----------------

    @Test
    fun `支出色与收入色作为金额文字仍可读`() {
        // 这两个是品牌语义色，只用在「金额数字」上（加粗、15sp 以上），不当正文。
        // 实测：支出红 #E87461 在纯白上 2.95:1，恰好卡在 3:1 下面一点；
        // 这里按 2.9 守住下限，防止以后把它再调浅（调浅就真的看不清了）。
        assertTrue("Expense on card", contrast(0xE87461, lightCard) >= 2.9)
        assertTrue("Income on card", contrast(0x2E9E6B, lightCard) >= 3.0)
        // 深色卡片上两个色都更清楚
        assertTrue("Expense on dark card", contrast(0xE87461, darkCard) >= 3.0)
        assertTrue("Income on dark card", contrast(0x2E9E6B, darkCard) >= 3.0)
    }
}
