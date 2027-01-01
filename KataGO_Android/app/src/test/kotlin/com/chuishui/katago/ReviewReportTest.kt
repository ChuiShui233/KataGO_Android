package com.chuishui.katago

import com.chuishui.katago.go.BoardState.Move
import org.junit.Assert.*
import org.junit.Test

class ReviewReportTest {
    @Test fun groupRiskRequiresTwoConnectedFriendlyStonesAndControlSwing() {
        for (side in "BW") {
            val sign = if (side == 'B') 1f else -1f
            val r = ReviewRecord("", 9, listOf(Move(80, side)), setup = listOf(Move(0, side), Move(1, side)))
            val before = point(.5f).copy(ownership = List(81) { sign * .8f })
            val after = point(.5f - sign * .25f).copy(ownership = List(81) { -sign * .8f })
            val points = mapOf(0 to before, 1 to after)
            assertEquals("group_risk", reviewDiagnostics(r, points).single().category)
            assertNotEquals("group_risk", reviewDiagnostics(r.copy(setup = emptyList()), points).single().category)
            assertNotEquals("group_risk", reviewDiagnostics(r, points + (1 to after.copy(ownership = emptyList()))).single().category)
        }
    }

    private fun point(rate: Float, lead: Float? = null) = ReviewPoint(rate, lead, emptyList(), 64)

    @Test fun pointLossFindsMistakesEvenWhenWinRateIsSaturated() {
        val record = ReviewRecord("", 9, listOf(Move(0, 'B'), Move(1, 'W')))
        val moves = reviewDiagnostics(record, mapOf(0 to point(.998f, 35f), 1 to point(.995f, 20f), 2 to point(.996f, 25f)))
        assertEquals(15f, moves[0].pointLoss)
        assertEquals(4, moves[0].severity)
        assertEquals(5f, moves[1].pointLoss)
        assertEquals(3, moves[1].severity)
        assertEquals("point_loss", moves[0].category)
    }

    @Test fun missingAndLowVisitPositionsDoNotProduceDiagnoses() {
        val r = ReviewRecord("", 9, listOf(Move(0, 'B'), Move(1, 'W'), Move(2, 'B')))
        assertTrue(reviewDiagnostics(r, mapOf(0 to point(.5f), 2 to point(.9f), 3 to point(.3f).copy(visits = 31))).isEmpty())
        for ((i, drop) in listOf(.01f, .02f, .05f, .1f, .2f).withIndex()) {
            val d = reviewDiagnostics(r, mapOf(1 to point(.5f), 2 to point(.5f + drop))).single()
            assertEquals(2, d.step)
            assertEquals(i, d.severity)
            assertNull(d.pointLoss)
        }
        assertTrue(reviewTurningPoint(point(.55f), point(.45f)))
        assertFalse(reviewTurningPoint(point(.51f), point(.49f)))
    }

    @Test fun bestMatchAndGoodMoveUseMoverPerspectiveAndSufficientAlternativeSearch() {
        val record = ReviewRecord("", 9, listOf(Move(0, 'W')))
        val best = ReviewCandidate("A9", .4f, null, 36)
        val alternative = ReviewCandidate("B8", .6f, null, 9)
        fun diagnose(other: ReviewCandidate, after: Float) = reviewDiagnostics(record, mapOf(
            0 to point(.4f).copy(candidates = listOf(best, other)), 1 to point(after))).single()
        assertTrue(diagnose(alternative, .39f).good)
        assertFalse(diagnose(alternative.copy(visits = 1), .39f).good)
        val unstable = diagnose(alternative, .8f)
        assertTrue(unstable.match)
        assertFalse(unstable.good)
        assertEquals(0, unstable.severity)
    }

    @Test fun factualTagsUseActualCapturesNotCommentsOrIncompleteSaveDeltas() {
        val game = ReviewRecord("", 9, listOf(Move(0, 'W'), Move(1, 'B'), Move(10, 'W'), Move(9, 'B')))
        val positions = (0..4).associateWith { point(.5f) }
        val diagnoses = reviewDiagnostics(game, positions)
        assertEquals("atari", diagnoses[1].category)
        assertEquals("capture", diagnoses[3].category)
        val captured = game.copy(moves = listOf(Move(0, 'W'), Move(9, 'B')), setup = listOf(Move(1, 'B')))
        assertEquals("captured", reviewDiagnostics(captured, positions).first().category)
        val direction = game.copy(moves = listOf(Move(0, 'B')))
        val distant = point(.7f).copy(pv = listOf("J1"))
        assertEquals("direction", reviewDiagnostics(direction, positions + (0 to distant)).single().category)
    }

    @Test fun phasesDependOnBoardSizeNotWhetherGameWasResignedEarly() {
        val record = ReviewRecord("", 9, List(41) { Move(-1, if (it % 2 == 0) 'B' else 'W', pass = true) })
        val evaluated = reviewDiagnostics(record, (0..41).associateWith { point(.5f) })
        assertEquals(listOf(0, 1, 2), listOf(9, 10, 40).map { evaluated[it].phase })
        assertTrue(evaluated.all { it.category == "pass" })
    }
}
