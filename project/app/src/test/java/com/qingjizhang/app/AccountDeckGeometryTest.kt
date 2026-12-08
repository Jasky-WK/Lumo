package com.qingjizhang.app

import com.qingjizhang.app.ui.components.DeckGeometry
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 卡堆几何（v2.90.0）。
 *
 * 这些数不是随便定的，全部来自存根实测：
 * 卡恒高 180、收起露 46、抽出时其余压 8、抽出卡与色带之间 24、色带比卡窄 22/边。
 * 算错的后果是「卡重叠成一坨」或者「中间空一大块」，只有上手机才看得出来 —— 所以钉在单测里。
 */
class AccountDeckGeometryTest {

    private val step = 46f
    private val cardH = 180f
    private val pile = 8f
    private val gap = 24f
    private val layerInset = 1.2f
    private val pileInset = 22f

    private fun top(i: Int, sel: Int?) = DeckGeometry.top(i, sel, step, cardH, pile, gap)
    private fun height(count: Int, sel: Int?) = DeckGeometry.height(count, sel, step, cardH, pile, gap)

    @Test
    fun `全部收起时每张只露 46`() {
        assertEquals(0f, top(0, null))
        assertEquals(46f, top(1, null))
        assertEquals(138f, top(3, null))
        assertEquals(46f * 5, height(5, null))
    }

    @Test
    fun `抽出中间一张时其余卡从卡高加空隙之后开始压`() {
        // 组里 3 张，抽第 2 张（下标 1）
        assertEquals(0f, top(1, 1))
        // 下标 0 是「排除选中项后的第 0 张」
        assertEquals(180f + 24f, top(0, 1))
        // 下标 2 是第 1 张
        assertEquals(180f + 24f + 8f, top(2, 1))
    }

    @Test
    fun `抽出第一张时其余卡顺序不变`() {
        assertEquals(0f, top(0, 0))
        assertEquals(204f, top(1, 0))
        assertEquals(212f, top(2, 0))
    }

    @Test
    fun `抽出态高度等于展开卡加空隙加色带加堆底露头`() {
        // 3 张：180 + 24 + (3-2)*8 + 46 = 258
        assertEquals(258f, height(3, 1))
        // 2 张：180 + 24 + 0 + 46 = 250
        assertEquals(250f, height(2, 0))
        // 只有一张：没有色带堆，就是一张完整卡
        assertEquals(180f, height(1, 0))
    }

    @Test
    fun `收起态每往下一层左右各内缩 1_2`() {
        assertEquals(0f, DeckGeometry.inset(0, null, layerInset, pileInset))
        assertEquals(1.2f, DeckGeometry.inset(1, null, layerInset, pileInset))
        assertEquals(2.4f, DeckGeometry.inset(2, null, layerInset, pileInset))
    }

    @Test
    fun `抽出态抽出卡回到最宽 色带统一收窄`() {
        assertEquals(0f, DeckGeometry.inset(1, 1, layerInset, pileInset))
        // 两条色带必须完全等宽 —— 留层间差会在左边缘出现阶梯
        assertEquals(
            DeckGeometry.inset(0, 1, layerInset, pileInset),
            DeckGeometry.inset(2, 1, layerInset, pileInset)
        )
        assertEquals(22f, DeckGeometry.inset(0, 1, layerInset, pileInset))
    }

    @Test
    fun `抽出未改变的高度差正好是下面那些卡的占位`() {
        // 与「单测里说人话」的版本对照：5 张收起 230，抽出一张 356
        assertEquals(230f, height(5, null))
        assertEquals(180f + 24f + 3 * 8f + 46f, height(5, 2))
    }
}
