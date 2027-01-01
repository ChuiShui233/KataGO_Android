package com.chuishui.katago

import com.chuishui.katago.go.BoardState.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewBoardTest {
    @Test fun trialRespectsSetupCapturesPassAndUndoBoundary() {
        val history = ReviewTimeline(9, listOf(Move(1, 'W'), Move(80, 'W')), emptyList(), listOf(Move(0, 'B')))
        val original = history.frame(false, 1)
        val trial = history.trialAt(1)
        assertEquals('W', trial.frame().nextPlayer)
        assertFalse(trial.play(1))
        assertFalse(trial.play(-2))
        assertFalse(trial.play(81))
        assertTrue(trial.play(9))
        assertEquals(' ', trial.frame().grid[0])
        assertEquals(1, trial.frame().numbers[9])
        assertEquals(0, trial.frame().numbers[1])
        assertTrue(trial.play(-1))
        assertEquals('W', trial.frame().nextPlayer)
        repeat(3) { trial.undo() }
        assertEquals(0, trial.count)
        assertEquals(original.grid, trial.frame().grid)
        assertEquals(original, history.frame(false, 1))
        assertEquals('W', history.frame(false, 2).grid[80])
    }

    @Test fun trialCarriesKoBanFromTheGamePrefix() {
        // Black captures C8 at C9. Both adjacent white stones have another liberty.
        val setup = listOf(Move(1, 'W'), Move(3, 'W'), Move(11, 'W'), Move(10, 'B'), Move(12, 'B'), Move(20, 'B'))
        val history = ReviewTimeline(9, listOf(Move(2, 'B')), emptyList(), setup)
        val trial = history.trialAt(1)
        assertEquals(' ', trial.frame().grid[11])
        assertEquals('W', trial.frame().grid[1])
        assertFalse(trial.play(11))
        assertTrue(trial.play(80))
        assertTrue(trial.play(79))
        assertTrue(trial.play(11))
        assertEquals(' ', trial.frame().grid[2])
        repeat(3) { trial.undo() }
        assertFalse(trial.play(11))
    }

    @Test fun criticalNavigationUsesStrictSortedMoveNumbers() {
        val critical = setOf(8, 5, 0, 2, 99)
        assertEquals(2, adjacentCritical(critical, 5, 10, false))
        assertEquals(8, adjacentCritical(critical, 5, 10, true))
        assertNull(adjacentCritical(critical, 8, 10, true))
        assertNull(adjacentCritical(critical, 2, 10, false))
    }

    @Test fun candidatesUseRootVisitsAndKeepPassRank() {
        val point = ReviewPoint(.5f, null, emptyList(), 100, listOf(
            ReviewCandidate("pass", .6f, null, 45), ReviewCandidate("J9", .5f, null, 30),
            ReviewCandidate("I9", .5f, null, 10)))
        val rendered = reviewCandidates(9, point)
        assertEquals(listOf(-1, 8), rendered.map { it.vertex })
        assertEquals(.3f, rendered.last().probability, 1e-6f)
        assertEquals(1, rendered.last().order)
    }
}
