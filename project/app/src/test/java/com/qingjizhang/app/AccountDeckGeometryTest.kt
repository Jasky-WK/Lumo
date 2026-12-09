package com.qingjizhang.app

import com.qingjizhang.app.ui.components.DeckGeometry
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 卡堆几何（v2.90.0 建，v2.94.0 复测，**v2.99.0 按 12-09 录屏重定**）。
 *
 * 这些数全部来自存根录屏逐帧实测：卡恒高 228（361dp 宽 / 1.586）、收起露 76、
 * 抽出时其余压 12、抽出卡与色带摞之间 **12**、色带左右各内缩 **17**、
 * 堆底露头那张**不内缩**。
 * 算错的后果是「卡重叠成一坨」或者「中间空一大块」，只有上手机才看得出来 —— 所以钉在单测里。
 */
class AccountDeckGeometryTest {

    private val step = 76f
    private val cardH = 228f
    private val pile = 12f
    private val gap = 12f
    private val layerInset = 1.2f
    private val pileInset = 17f

    private fun top(i: Int, sel: Int?) = DeckGeometry.top(i, sel, step, cardH, pile, gap)
    private fun height(count: Int, sel: Int?) = DeckGeometry.height(count, sel, step, cardH, pile, gap)
    private fun inset(i: Int, count: Int, sel: Int?) =
        DeckGeometry.inset(i, sel, DeckGeometry.headIndex(count, sel), layerInset, pileInset)

    @Test
    fun `全部收起时每张只露 76`() {
        assertEquals(0f, top(0, null))
        assertEquals(76f, top(1, null))
        assertEquals(228f, top(3, null))
        assertEquals(76f * 5, height(5, null))
    }

    @Test
    fun `抽出中间一张时色带摞在展开卡下沿留 12`() {
        // 组里 3 张，抽第 2 张（下标 1）
        assertEquals(0f, top(1, 1))
        // 下标 0 是「排除选中项后的第 0 张」：228 + gap 12
        assertEquals(240f, top(0, 1))
        // 下标 2 是第 1 张：再压一条 12
        assertEquals(252f, top(2, 1))
    }

    @Test
    fun `抽出第一张时其余卡顺序不变`() {
        assertEquals(0f, top(0, 0))
        assertEquals(240f, top(1, 0))
        assertEquals(252f, top(2, 0))
    }

    @Test
    fun `抽出态高度等于展开卡加空隙加色带加堆底露头`() {
        // 3 张：228 + 12 + (3-2)*12 + 76 = 328
        assertEquals(328f, height(3, 1))
        // 2 张：228 + 12 + 0 + 76 = 316
        assertEquals(316f, height(2, 0))
        // 只有一张：没有色带堆，就是一张完整卡
        assertEquals(228f, height(1, 0))
    }

    @Test
    fun `堆底露头那张是除选中项外的最后一张`() {
        assertEquals(2, DeckGeometry.headIndex(3, 1))
        // 选中最后一张时，堆底是倒数第二张
        assertEquals(1, DeckGeometry.headIndex(3, 2))
        assertEquals(-1, DeckGeometry.headIndex(3, null))
        assertEquals(-1, DeckGeometry.headIndex(1, 0))
    }

    @Test
    fun `收起态每往下一层左右各内缩 1_2`() {
        assertEquals(0f, inset(0, 5, null))
        assertEquals(1.2f, inset(1, 5, null))
        assertEquals(2.4f, inset(2, 5, null))
    }

    @Test
    fun `抽出态抽出卡与堆底露头那张都是整卡宽 色带统一收窄 17`() {
        // 3 张、抽下标 1：堆底是下标 2
        assertEquals(0f, inset(1, 3, 1))
        assertEquals(0f, inset(2, 3, 1))
        assertEquals(17f, inset(0, 3, 1))
    }

    @Test
    fun `抽出未改变的高度差正好是下面那些卡的占位`() {
        // 5 张收起 5×76 = 380，抽出一张 228 + 12 + 3×12 + 76 = 352
        assertEquals(380f, height(5, null))
        assertEquals(228f + 12f + 3 * 12f + 76f, height(5, 2))
    }
}
