package com.chuishui.katago

import com.chuishui.katago.go.BoardState.Move
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewAnalysisTest {
    private val info = "info move D4 visits 9 winrate 0.75 scoreLead 5 pv D4 pass " +
        "info move C3 visits 1 pv C3 rootInfo visits 64 utility 0 winrate 0.625 scoreLead -1.5"
    private val point = ReviewPoint(0.625f, -1.5f, listOf("D4", "pass"), 64,
        listOf(ReviewCandidate("D4", 0.75f, 5f, 9)))

    @Test fun ownershipAndCandidatesKeepNativeBlackPerspectiveAndOrder() {
        val moves = (1..6).joinToString(" ") { "info move A$it visits 8 edgeVisits 7 winrate 0.4 scoreLead -3.2 order ${it-1} pv A$it" }
        val prefix = "$moves rootInfo visits 88 winrate 0.7 scoreLead 4.2 ownership "
        val board = List(81) { when (it) { 0 -> 1f; 9 -> -0.8f; else -> 0f } }
        val line = prefix + board.joinToString(" ")
        val parsed = parseReviewPoint(line, 9)!!
        assertEquals(board, parsed.ownership)
        assertEquals(0.7f, parsed.blackRate)
        assertEquals(5, parsed.candidates.size)
        assertEquals(ReviewCandidate("A5", 0.4f, -3.2f, 8), parsed.candidates.last())
        assertTrue(parseReviewPoint(line, 13)!!.ownership.isEmpty())
        assertTrue(parseReviewPoint(line.replace("-0.8", "NaN"), 9)!!.ownership.isEmpty())
        assertTrue(parseReviewPoint(line.replace("winrate 0.4", "winrate 1.2"), 9)!!.candidates.isEmpty())
    }

    @Test fun onlyRootStatisticsAndFirstVariation() {
        assertEquals(point, parseReviewPoint(info))
        assertEquals(point.copy(blackLead = null), parseReviewPoint(info.replace("-1.5", "NaN")))
        assertNull(parseReviewPoint(info.substringBefore("rootInfo")))
        assertNull(parseReviewPoint(info.replace("visits 64", "visits 0")))
        for (bad in listOf("NaN", "1.1", "-0.1", "Infinity")) {
            assertNull(parseReviewPoint(info.replace("0.625", bad)))
        }
    }

    @Test fun lossIsForTheMoverAndRequiresTwoAdequateSearches() {
        val worse = point.copy(blackRate = 0.375f)
        assertEquals(0.25f, reviewLoss(point, worse, 'B'))
        assertEquals(0.25f, reviewLoss(worse, point, 'W'))
        assertEquals(0f, reviewLoss(point, worse, 'W'))
        assertEquals(0f, reviewLoss(worse, point, 'B'))
        assertNull(reviewLoss(point, worse, '?'))
        assertNull(reviewLoss(point.copy(visits = 0), worse, 'B'))
        assertNull(reviewLoss(point, worse.copy(visits = 31), 'B'))
        assertNull(reviewLoss(point.copy(blackRate = Float.NaN), worse, 'B'))
    }

    @Test fun replaySparseStepsWithSetupPassAndNonAlternatingColors() = runBlocking {
        val record = ReviewRecord(
            "", 9, listOf(Move(8, 'W'), Move(-1, 'W', pass = true), Move(10, 'B')),
            setup = listOf(Move(0, 'B'), Move(80, 'W')), nextPlayer = 'W',
            komi = 0.5, rules = "japanese",
        )
        val commands = mutableListOf<String>()
        val results = mutableListOf<Pair<Int, ReviewPoint>>()
        runReview(record, 64, listOf(3, 1, 0, 1), { step, p -> results.add(step to p) }) { cmd, receive ->
            commands.add(cmd)
            if (receive == null) "= " else {
                receive(info.replace("visits 64", "visits 3"))
                receive(info)
                "play D4"
            }
        }
        val search = "kata-search_analyze_cancellable W 50 rootInfo true maxmoves 5 ownership true"
        assertEquals(listOf(
            "boardsize 9", "clear_board", "kata-set-rules japanese", "komi 0.5",
            "kata-set-param maxVisits 64", "set_position B A9 W J1", search,
            "play W J9", search, "play W pass", "play B B8", search,
        ), commands)
        assertEquals(listOf(0 to point, 1 to point, 3 to point), results)
    }

    @Test fun noStalePointAfterFailureOrMissingInfo() = runBlocking {
        val record = ReviewRecord("", 19, listOf(Move(0, 'B')))
        for (failure in listOf("? illegal move", "= ERR write failed", "= timeout", "play cancelled", "play D4")) {
            val delivered = mutableListOf<Int>()
            val error = runCatching {
                runReview(record, 64, listOf(0, 1), { step, _ -> delivered.add(step) }) { cmd, receive ->
                    when {
                        cmd == "play B A19" && !failure.startsWith("play") -> failure
                        receive == null -> ""
                        delivered.isEmpty() -> { receive(info); "play D4" }
                        else -> { if (failure == "play cancelled") receive(info); failure }
                    }
                }
            }.exceptionOrNull()
            assertTrue(error is IllegalStateException)
            assertEquals(listOf(0), delivered)
        }
    }
}
