package com.qingjizhang.app

import androidx.compose.ui.graphics.Color
import com.qingjizhang.app.ui.components.BubbleLayout
import com.qingjizhang.app.ui.components.DonutSlice
import com.qingjizhang.app.ui.components.bubbleClickHandler
import com.qingjizhang.app.ui.components.gravityBubbles
import com.qingjizhang.app.ui.components.packBubbles
import com.qingjizhang.app.ui.components.spacedBubbles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * v2.55.0：气泡图的三种形态。
 *
 * 三种形态共用同一套「半径 ∝ √占比」的权重，差别只在**落点**：
 * - 堆叠（packed）：贴底密堆，不重叠；
 * - 散开（spaced）：黄金角螺旋 + 斥力松弛，铺满画布，不重叠；
 * - 漂浮（gravity）：sin-hash 确定性散落，球更小，允许互相穿插。
 *
 * 这里守住三条底线：**不重叠（前两种）、不出画布、同一份数据永远长一个样**。
 */
class BubbleLayoutTest {

    private val weights = listOf(0.33f, 0.21f, 0.14f, 0.11f, 0.08f, 0.06f, 0.04f, 0.03f)
    private val w = 1000f
    private val h = 640f

    private fun assertInside(r: Float, cx: Float, cy: Float) {
        assertTrue("左越界 r=$r cx=$cx", cx - r >= -0.5f)
        assertTrue("右越界 r=$r cx=$cx", cx + r <= w + 0.5f)
        assertTrue("上越界 r=$r cy=$cy", cy - r >= -0.5f)
        assertTrue("下越界 r=$r cy=$cy", cy + r <= h + 0.5f)
    }

    private fun assertNoOverlap(list: List<com.qingjizhang.app.ui.components.PackedBubble>) {
        for (i in list.indices) {
            for (j in i + 1 until list.size) {
                val a = list[i]
                val b = list[j]
                val d = hypot(a.cx - b.cx, a.cy - b.cy)
                assertTrue("第 $i 与第 $j 个圆重叠：d=$d 应 >= ${a.r + b.r}", d >= a.r + b.r - 1f)
            }
        }
    }

    @Test
    fun `散开形态不重叠且都在画布内`() {
        val out = spacedBubbles(weights, w, h, minRadius = 30f, maxRadius = 150f)
        assertEquals(weights.size, out.size)
        out.forEach { assertInside(it.r, it.cx, it.cy) }
        assertNoOverlap(out)
    }

    @Test
    fun `散开形态同一份数据结果完全一致`() {
        val a = spacedBubbles(weights, w, h, 30f, 150f)
        val b = spacedBubbles(weights, w, h, 30f, 150f)
        assertEquals(a, b)
    }

    @Test
    fun `散开形态不会退化成贴底`() {
        val packed = packBubbles(weights, w, h, 30f, 150f)
        val spaced = spacedBubbles(weights, w, h, 30f, 150f)
        // 堆叠整体贴底（重心偏下），散开铺满画布（重心趋近中线）
        val packedMiddle = packed.sumOf { it.cy.toDouble() } / packed.size
        val spacedMiddle = spaced.sumOf { it.cy.toDouble() } / spaced.size
        assertTrue(
            "散开的重心应更靠上：spaced=$spacedMiddle packed=$packedMiddle",
            spacedMiddle < packedMiddle
        )
    }

    @Test
    fun `漂浮形态数量与边界正确`() {
        val out = gravityBubbles(weights, w, h, minRadius = 24f, maxRadius = 120f)
        assertEquals(weights.size, out.size)
        out.forEach { assertInside(it.r, it.cx, it.cy) }
        assertTrue("漂浮的球都该有半径", out.all { it.r > 0f })
    }

    @Test
    fun `漂浮形态球比堆叠小`() {
        val packed = packBubbles(weights, w, h, 30f, 150f)
        val gravity = gravityBubbles(weights, w, h, 24f, 120f)
        assertTrue("漂浮的球应该更小", gravity[0].r < packed[0].r)
    }

    @Test
    fun `漂浮形态同一份数据结果完全一致`() {
        val a = gravityBubbles(weights, w, h, 24f, 120f)
        val b = gravityBubbles(weights, w, h, 24f, 120f)
        assertEquals(a, b)
    }

    @Test
    fun `极端窄画布也不崩`() {
        val narrow = spacedBubbles(weights, 60f, 400f, minRadius = 8f, maxRadius = 24f)
        assertFalse(narrow.isEmpty())
        assertEquals(weights.size, narrow.size)
        val tall = gravityBubbles(weights, 60f, 400f, 8f, 24f)
        assertEquals(weights.size, tall.size)
    }

    @Test
    fun `形态索引循环`() {
        assertEquals(BubbleLayout.PACKED, BubbleLayout.of(0))
        assertEquals(BubbleLayout.SPACED, BubbleLayout.of(1))
        assertEquals(BubbleLayout.GRAVITY, BubbleLayout.of(2))
        assertEquals(BubbleLayout.PACKED, BubbleLayout.of(3))
        assertEquals(BubbleLayout.PACKED, BubbleLayout.of(-1).let { it })
    }

    @Test
    fun `未分类气泡仍可点击 其他保留回调交给调用方提示`() {
        var clicked: Long? = null
        val unclassified = DonutSlice("未分类", 1000L, Color.Gray, id = 0L, drillable = true)
        val other = DonutSlice("其他（2 类）", 500L, Color.Gray, id = -1L, drillable = false)
        val handler = bubbleClickHandler(unclassified) { clicked = it }
        assertTrue(handler != null)
        handler!!()
        assertEquals(0L, clicked)

        val otherHandler = bubbleClickHandler(other) { clicked = it }
        assertTrue(otherHandler != null)
        otherHandler!!()
        assertEquals(-1L, clicked)

        assertEquals(null, bubbleClickHandler(unclassified, null))
    }
}
