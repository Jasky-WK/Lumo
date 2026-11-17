package com.qingjizhang.app

import com.qingjizhang.app.ui.barStretchAxes
import com.qingjizhang.app.ui.theme.stiffnessFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.56.0：动效参数的两条纯函数。
 *
 * 这两条都会**直接改观感**，而且错法都是「看不出来但很怪」：
 * - 刚度算错 → 弹层不是太快就是慢得像糖浆，肉眼看不出是哪一步错了；
 * - 拉伸算错 → 底栏被压扁成一条线（v2.44.0 真的发生过，因为变量被同名遮蔽）。
 * 所以钉在测试里。
 */
class MotionTuningTest {

    // ---------------- 刚度反解：K = (4.744 / t)² ----------------

    @Test
    fun `350 毫秒对应的刚度`() {
        // (4.744 / 0.35)² ≈ 183.7 —— 厘米 Modal 的「完整」档
        assertEquals(183.7f, stiffnessFor(350), 0.5f)
    }

    @Test
    fun `220 毫秒对应的刚度`() {
        // (4.744 / 0.22)² ≈ 465 —— 厘米「精简」档
        assertEquals(465f, stiffnessFor(220), 2f)
    }

    @Test
    fun `时长越长刚度越小`() {
        val a = stiffnessFor(160)
        val b = stiffnessFor(240)
        val c = stiffnessFor(400)
        assertTrue("160 < 240 < 400 的刚度应该递减：$a $b $c", a > b && b > c)
    }

    @Test
    fun `极短与极长都被夹在可用区间`() {
        assertTrue("不能退化成无限大", stiffnessFor(1) <= 12000f)
        assertTrue("不能低到像糖浆", stiffnessFor(5000) >= 20f)
    }

    // ---------------- 底栏惯性拉伸：非对称映射 ----------------

    @Test
    fun `向右甩 横向拉长 纵向压薄`() {
        val (sx, sy) = barStretchAxes(0.09f)
        assertTrue("横向该被拉长：$sx", sx > 1f)
        assertTrue("纵向该压薄：$sy", sy < 1f)
    }

    @Test
    fun `向左甩 横向压窄 纵向变厚`() {
        val (sx, sy) = barStretchAxes(-0.09f)
        assertTrue("横向该压窄：$sx", sx < 1f)
        assertTrue("纵向该变厚：$sy", sy > 1f)
    }

    @Test
    fun `横向幅度是纵向的三倍`() {
        val s = 0.08f
        val (sx, sy) = barStretchAxes(s)
        val dx = kotlin.math.abs(sx - 1f)
        val dy = kotlin.math.abs(sy - 1f)
        // X 走除法会略微非线性，给 20% 容差
        assertEquals(3f, dx / dy, 0.6f)
    }

    @Test
    fun `静止时严格是 1`() {
        val (sx, sy) = barStretchAxes(0f)
        assertEquals(1f, sx, 0.0001f)
        assertEquals(1f, sy, 0.0001f)
    }

    @Test
    fun `任何输入都不会翻负或为 0`() {
        // scaleX <= 0 会让整条底栏消失，scaleY < 0 会上下翻转 —— 都是灾难级的
        listOf(-1f, -0.5f, -0.2f, 0f, 0.2f, 0.5f, 1f).forEach { s ->
            val (sx, sy) = barStretchAxes(s)
            assertTrue("输入 $s 得 scaleX=$sx", sx > 0.1f)
            assertTrue("输入 $s 得 scaleY=$sy", sy > 0.1f)
        }
    }

    @Test
    fun `超范围输入被夹住`() {
        val (a, _) = barStretchAxes(99f)
        val (b, _) = barStretchAxes(0.2f)
        assertEquals(b, a, 0.0001f)
    }
}
