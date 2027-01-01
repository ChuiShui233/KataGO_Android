package com.chuishui.katago

import com.chuishui.katago.go.BoardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewTimelineTest {
    @Test fun setupIsUnnumberedAndVariationUsesActualPlayerAtBranch() {
        val record = parseReviewSgf("(;SZ[9]AB[aa][ii]HA[2]PL[W];W[ba];B[dd])".toByteArray())
        val history = ReviewTimeline(9, record.moves, emptyList(), record.setup, record.nextPlayer)
        val start = history.frame(false, 0)
        assertEquals('W', start.nextPlayer)
        assertEquals('B', start.grid[0])
        assertEquals(0, start.numbers[0])
        val branch = ReviewTimeline(9, emptyList(), listOf("A8", "D4"), record.setup, start.nextPlayer)
        assertEquals('W', branch.frame(true, 1).grid[9])
        assertEquals('B', branch.frame(true, 2).grid[48])
        assertEquals(' ', history.frame(false, 2).grid[9])
        assertEquals(1, history.frame(false, 1).numbers[1])
    }

    @Test fun singleMoveAndResumeSkipCachedPositions() {
        assertEquals(listOf(0), reviewSteps(0, 5, false, emptySet()))
        assertEquals(listOf(2, 3), reviewSteps(3, 5, false, emptySet()))
        assertEquals(listOf(0, 1, 4, 5), reviewSteps(3, 5, true, setOf(2, 3)))
        assertTrue(reviewSteps(3, 5, false, setOf(2, 3)).isEmpty())
    }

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
