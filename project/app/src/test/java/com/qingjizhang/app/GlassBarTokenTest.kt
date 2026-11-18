package com.qingjizhang.app

import androidx.compose.ui.unit.dp
import com.qingjizhang.app.ui.theme.barGlassToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.60.0：顶栏族玻璃的「尺寸 → 材质」令牌。
 *
 * 这三档是**手调出来的观感值**，收成令牌的意义只有一条：以后改任何一个顶栏控件，
 * 只需要报高度，不用再去翻另外两个文件对齐数字。所以测试钉两件事：
 *
 * 1. 三个真实控件的高度（32 / 40 / 44）算出来必须**和当初手调的一字不差** ——
 *    否则这一版就变成偷偷改观感了；
 * 2. 两条规律不能破：折射带 ≤ 短边 30%（硬约束是 ≤ 圆角半径 = 短边一半），
 *    膜浓度随高度单调变透。
 */
class GlassBarTokenTest {

    // ---------------- 三档实测值 ----------------

    @Test
    fun `32dp 区间胶囊`() {
        val t = barGlassToken(32.dp)
        assertEquals(0.58f, t.alpha, 0.001f)
        assertEquals(10.dp, t.refraction)
    }

    @Test
    fun `40dp 图标胶囊`() {
        val t = barGlassToken(40.dp)
        assertEquals(0.55f, t.alpha, 0.001f)
        assertEquals(12.dp, t.refraction)
    }

    @Test
    fun `44dp 页签条`() {
        val t = barGlassToken(44.dp)
        assertEquals(0.52f, t.alpha, 0.001f)
        assertEquals(13.dp, t.refraction)
    }

    // ---------------- 折射带 = 短边 30%（硬约束）----------------

    @Test
    fun `折射带永远不超过短边的三分之一`() {
        // stadium 的圆角半径就是短边一半；折射带一旦吃满圆角，整块面积都在变形（像放大镜）
        var h = 16
        while (h <= 96) {
            val t = barGlassToken(h.dp)
            val r = t.refraction.value
            assertTrue("${h}dp 的折射带 $r 超出了短边 1/3", r <= h / 3f + 0.5f)
            assertTrue("${h}dp 的折射带 $r 不该是 0", r >= 1f)
            h += 2
        }
    }

    // ---------------- 膜浓度：越矮越实 ----------------

    @Test
    fun `高度越大膜越透`() {
        val samples = listOf(24, 32, 36, 40, 44, 52, 64).map { barGlassToken(it.dp).alpha }
        samples.zipWithNext { a, b ->
            assertTrue("膜浓度应该随高度递减：$samples", b <= a + 0.0001f)
        }
    }

    @Test
    fun `区间以外不会失控`() {
        // 比最薄那档还薄：不能一路涨到纯白（那就是一块实心白片）
        val thin = barGlassToken(8.dp)
        assertTrue("8dp 的膜太浓：${thin.alpha}", thin.alpha <= 0.62f)
        // 比最厚那档还厚：也不能一路变到全透（那就没膜了）
        val thick = barGlassToken(120.dp)
        assertTrue("120dp 的膜太透：${thick.alpha}", thick.alpha >= 0.48f)
    }

    @Test
    fun `插值落在相邻锚点之间`() {
        val t = barGlassToken(36.dp)
        assertTrue("36dp 应该落在 0.55 与 0.58 之间，实际 ${t.alpha}", t.alpha in 0.55f..0.58f)
        val u = barGlassToken(42.dp)
        assertTrue("42dp 应该落在 0.52 与 0.55 之间，实际 ${u.alpha}", u.alpha in 0.52f..0.55f)
    }

    @Test
    fun `跟手光斑越矮越亮`() {
        // 光斑半径 = 短边 × 0.95：小控件上只是一小团，可以亮；
        // 页签条那种 360dp 长的玻璃给亮值会糊出一整条白雾
        val small = barGlassToken(32.dp).pointerLight
        val large = barGlassToken(44.dp).pointerLight
        assertTrue("32dp($small) 应该比 44dp($large) 更亮", small > large)
        assertTrue("光斑强度越界：$small", small in 0.18f..0.34f)
    }

    @Test
    fun `高度原样带回`() {
        // 调用方可能要拿它做别的推导，令牌不能偷偷改高度
        assertEquals(37.dp, barGlassToken(37.dp).height)
    }
}
