package com.chuishui.katago

import com.chuishui.katago.go.BoardState.Move
import org.junit.Assert.*
import org.junit.Test

class ReviewWorkspaceTest {
    private val game = ReviewRecord("A", 9, listOf(Move(0,'B'), Move(10,'W'), Move(21,'B')),
        blackWinrates = listOf(.5f,.6f,.3f,.7f), player = 'W', result = "B+R",
        branches = listOf(listOf(Move(0,'B'), Move(9,'W'))))

    @Test fun alternatePathCannotInheritMainlineOutcomeOrAnalysis() {
        assertSame(game, game.branch(0))
        val alternate = game.branch(1)
        assertEquals(game.branches.single(), alternate.moves)
        assertEquals(listOf(.5f,.6f), alternate.blackWinrates)
        assertNull(alternate.result)
        assertNull(alternate.player)
        assertNotEquals(reviewId(game), reviewId(alternate))
    }

    @Test fun verificationUsesOnlyPrefixAndLegalAnswer() {
        assertNull(trainingContinuation(game, 0, "D4"))
        assertNull(trainingContinuation(game, 1, "A9"))
        assertNull(trainingContinuation(game, 1, "I9"))
        assertNull(trainingContinuation(game, 3, "D3"))
        val answer = trainingContinuation(game, 1, "D4")!!
        assertEquals(listOf(Move(0,'B'), Move(48,'W')), answer.moves)
        assertNull(answer.result)
        assertEquals(3, game.moves.size)
        assertTrue(trainingContinuation(game, 1, "pass")!!.moves.last().pass)
    }
}
