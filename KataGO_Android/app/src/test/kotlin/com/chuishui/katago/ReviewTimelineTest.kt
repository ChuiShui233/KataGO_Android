package com.chuishui.katago

import com.chuishui.katago.go.BoardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewTimelineTest {
    @Test fun captureAndPassInVariationLeaveTheRealGameIntact() {
        val live = BoardState(9)
        live.forcePlay(1, 'B')
        live.forcePlay(0, 'W')
        val timeline = ReviewTimeline(9, live.moves, listOf("A8", "pass", "D4"))
        val frame = timeline.frame(true, 3)
        assertEquals(' ', frame.grid[0])
        assertEquals(0, frame.numbers[1])
        assertEquals(1, frame.numbers[9])
        assertEquals(3, frame.numbers[48])
        assertEquals('B', frame.grid[48])
        assertTrue(timeline.frame(true, 2).last!!.pass)
        assertEquals('W', live.grid[0])
        assertEquals(2, live.moves.size)
        assertEquals(live.grid, timeline.frame(true, 0).grid)
        assertEquals(live.grid, timeline.frame(false, 2).grid)
        assertTrue(timeline.frame(false, 0).grid.all { it == ' ' })
    }

    @Test fun replayUsesOnlyTheSelectedPrefix() {
        val moves = listOf(BoardState.Move(1, 'B'), BoardState.Move(0, 'W'), BoardState.Move(9, 'B'))
        val timeline = ReviewTimeline(9, moves, listOf("B9", "C9"))
        assertEquals(0, timeline.variationLength)
        assertEquals(0, timeline.frame(false, 3).numbers[0])
        assertEquals(2, timeline.frame(false, 2).numbers[0])
        assertEquals('W', timeline.frame(false, 2).grid[0])
    }

    @Test fun variationStopsAtIllegalTokenOrTwoPasses() {
        assertEquals(1, ReviewTimeline(9, emptyList(), listOf("J9", "I9", "B2")).variationLength)
        assertEquals(2, ReviewTimeline(9, emptyList(), listOf("pass", "PASS", "B2")).variationLength)
    }

    @Test fun gapsAndOpeningAreNotFilledOrShifted() {
        assertEquals(listOf(null, 0f, null, null, 1f, null),
            reviewRates(listOf(null, 0f, Float.NaN, 2f, 1f), 5))
        assertEquals(listOf(.34f), reviewRates(listOf(.34f, .9f), 0))
        assertEquals(0, reviewStep(.8f, 0))
        assertEquals(0, reviewStep(-.1f, 15))
        assertEquals(8, reviewStep(.5f, 15))
        assertEquals(15, reviewStep(1.1f, 15))
    }
}
