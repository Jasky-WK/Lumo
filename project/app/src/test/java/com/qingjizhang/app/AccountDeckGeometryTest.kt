package com.qingjizhang.app

import com.qingjizhang.app.ui.components.DeckGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountDeckGeometryTest {
    private val ids = (1L..7L).toList()

    @Test
    fun `cardDimensionsMatchApprovedPreview`() {
        assertEquals(206f, DeckGeometry.cardHeight(358f), .001f)
        assertEquals(169.92f, DeckGeometry.cardHeight(288f), .001f)
        assertEquals(74f, DeckGeometry.step(358f), .001f)
        assertEquals(60.48f, DeckGeometry.step(288f), .001f)
    }

    @Test
    fun `fanIncludesWholeLastCard`() {
        val frame = DeckGeometry.frame(ids, null, 358f)
        assertEquals(650f, frame.height, .001f)
        assertEquals(444f, frame.cards.getValue(7L).top, .001f)
        assertEquals(206f, frame.cards.getValue(7L).visibleHeight, .001f)
        assertTrue(frame.cards.values.all { it.inset == 0f })
    }

    @Test
    fun `selectedCardIsAboveOneSharedCompactStack`() {
        val frame = DeckGeometry.frame(ids, 3L, 358f)
        val selected = frame.cards.getValue(3L)
        assertEquals(0f, selected.top, .001f)
        assertEquals(0f, selected.inset, .001f)
        assertEquals(206f, selected.visibleHeight, .001f)
        val rest = ids.filter { it != 3L }.map { frame.cards.getValue(it) }
        assertEquals(349f, frame.height, .001f)
        rest.forEachIndexed { index, pose ->
            assertEquals(231f + index * 12f, pose.top, .001f)
            assertEquals(231f, pose.maskTop, .001f)
            assertEquals(349f, pose.maskBottom, .001f)
            assertEquals(7f, pose.maskInset, .001f)
            assertEquals(7f + (rest.lastIndex - index) * 3f, pose.inset, .001f)
        }
        assertEquals(58f, rest.last().visibleHeight, .001f)
    }

    @Test
    fun `selectingLastCardPreservesRemainingOrder`() {
        val frame = DeckGeometry.frame(ids, 7L, 358f)
        assertEquals(0f, frame.cards.getValue(7L).top, .001f)
        assertEquals(291f, frame.cards.getValue(6L).top, .001f)
        assertEquals(58f, frame.cards.getValue(6L).visibleHeight, .001f)
    }

    @Test
    fun `emptyAndSingleAccountDoNotCreatePhantomStack`() {
        val empty = DeckGeometry.frame(emptyList(), null, 358f)
        assertEquals(0f, empty.height, .001f)
        assertTrue(empty.cards.isEmpty())
        val single = DeckGeometry.frame(listOf(8L), 8L, 358f)
        assertEquals(206f, single.height, .001f)
        assertEquals(0f, single.cards.getValue(8L).maskTop, .001f)
    }

    @Test
    fun `twoAccountStackIsNotClippedByShorterFanStage`() {
        val pair = listOf(1L, 2L)
        val fan = DeckGeometry.frame(pair, null, 358f)
        val open = DeckGeometry.frame(pair, 1L, 358f)
        assertEquals(280f, fan.height, .001f)
        assertEquals(289f, open.height, .001f)
        assertEquals(fan.stageHeight, open.stageHeight, .001f)
        assertTrue(open.stageHeight >= open.height)
        assertEquals(open.height, open.cards.getValue(2L).maskBottom, .001f)
    }

    @Test
    fun `deletedOrHiddenSelectionFallsBackToFan`() {
        assertEquals(DeckGeometry.frame(ids, null, 358f), DeckGeometry.frame(ids, 999L, 358f))
    }

    @Test
    fun `extractPathLiftsThenSettlesWithoutChangingCardDimensions`() {
        val fan = DeckGeometry.frame(ids, null, 358f)
        val open = DeckGeometry.frame(ids, 4L, 358f)
        val lifted = DeckGeometry.interpolate(fan, open, .7f, 4L)
        assertEquals(-8f, lifted.cards.getValue(4L).top, .001f)
        assertEquals(8f, lifted.cards.getValue(4L).horizontal, .001f)
        assertEquals(fan.cardHeight, lifted.cardHeight, .001f)
        assertEquals(open, DeckGeometry.interpolate(fan, open, 1f, 4L))
    }

    @Test
    fun `allSelectionsAndReturnsHaveExactRestingEndpoints`() {
        listOf(288f, 358f, 408f).forEach { width ->
            val fan = DeckGeometry.frame(ids, null, width)
            ids.forEach { first ->
                val origin = DeckGeometry.frame(ids, first, width)
                ids.forEach { second ->
                    val target = DeckGeometry.frame(ids, second, width)
                    assertEquals(origin.cards, DeckGeometry.interpolate(origin, target, 0f, second).cards)
                    assertEquals(target, DeckGeometry.interpolate(origin, target, 1f, second))
                    assertEquals(fan, DeckGeometry.interpolate(target, fan, 1f, null))
                    val nearEnd = DeckGeometry.interpolate(origin, target, .999999f, second)
                    target.cards.forEach { (id, pose) ->
                        assertEquals(pose.top, nearEnd.cards.getValue(id).top, .01f)
                        assertEquals(pose.maskBottom, nearEnd.cards.getValue(id).maskBottom, .01f)
                    }
                }
            }
        }
    }

    @Test
    fun `interruptedSwitchAndReturnStartAtCurrentFrame`() {
        val fan = DeckGeometry.frame(ids, null, 358f)
        val first = DeckGeometry.frame(ids, 2L, 358f)
        val second = DeckGeometry.frame(ids, 6L, 358f)
        val interrupted = DeckGeometry.interpolate(fan, first, .43f, 2L)
        val resumed = DeckGeometry.interpolate(interrupted, second, 0f, 6L)
        assertEquals(interrupted.cards, resumed.cards)
        assertEquals(interrupted.height, resumed.height, .001f)
        val interruptedAgain = DeckGeometry.interpolate(interrupted, second, .64f, 6L)
        assertEquals(interruptedAgain.cards, DeckGeometry.interpolate(interruptedAgain, fan, 0f, null).cards)
        assertEquals(fan, DeckGeometry.interpolate(interruptedAgain, fan, 1f, null))
    }

    @Test
    fun `addingOrRemovingAccountsDoesNotLeaveStaleCards`() {
        val origin = DeckGeometry.frame(ids, 2L, 358f)
        val remaining = listOf(1L, 3L, 9L)
        val target = DeckGeometry.frame(remaining, null, 358f)
        val mid = DeckGeometry.interpolate(origin, target, .5f, null)
        assertEquals(remaining.toSet(), mid.cards.keys)
        assertFalse(mid.cards.containsKey(2L))
        assertEquals(target.cards.getValue(9L), mid.cards.getValue(9L))
    }

    @Test
    fun `groupBoundsRemainValidForLargeAndSmallAccountCounts`() {
        listOf(288f, 358f, 408f).forEach { width ->
            listOf(1, 2, 3, 7, 25, 100).forEach { count ->
                val accounts = (1L..count.toLong()).toList()
                val frame = DeckGeometry.frame(accounts, accounts.first(), width)
                assertTrue(frame.stageHeight >= frame.height)
                frame.cards.values.forEach { pose ->
                    assertTrue(pose.maskBottom >= pose.maskTop)
                    assertTrue(pose.inset >= 0f)
                    assertTrue(pose.visibleHeight > 0f)
                }
            }
        }
    }
}
