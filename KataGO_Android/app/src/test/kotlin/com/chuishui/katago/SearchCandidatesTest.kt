package com.chuishui.katago

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchCandidatesTest {
    @Test
    fun parsesFullBatchAndSortsByOrderRatherThanVisits() {
        val result = SearchCandidates.parse(
            "= info move D4 visits 123 winrate 0.52 prior 0.1 order 1 pv D4 Q16 " +
                "info move Q16 visits 77 utility 0.2 order 0 pv Q16 D4",
            19,
        )
        assertEquals(listOf(72, 288), result.map { it.vertex })
        assertEquals(listOf(77L, 123L), result.map { it.visits })
        assertEquals(listOf(0, 1), result.map { it.order })
        assertEquals(0.385f, result[0].probability, 0.000001f)
        assertEquals(0.615f, result[1].probability, 0.000001f)
    }

    @Test
    fun passContributesToProbabilityDenominator() {
        val result = SearchCandidates.parse("info move A9 visits 3 info move pass visits 1", 9)
        assertEquals(listOf(0, -1), result.map { it.vertex })
        assertEquals(0.75f, result[0].probability, 0f)
        assertEquals(0.25f, result[1].probability, 0f)
    }

    @Test
    fun zeroVisitsRemainZeroIncludingPass() {
        val result = SearchCandidates.parse("info move A1 visits 0 info move pass visits 0", 9)
        assertEquals(2, result.size)
        assertTrue(result.all { it.probability == 0f })
    }

    @Test
    fun malformedVisitsAreRejectedWithoutDroppingFollowingCandidates() {
        val invalid = listOf("-1", "abc", "1.5", "+2", "9223372036854775808", "")
        for (visits in invalid) {
            val result = SearchCandidates.parse(
                "info move D4 visits $visits info move pass visits 7", 19,
            )
            assertEquals("visits=$visits", listOf(-1), result.map { it.vertex })
            assertEquals(1f, result.single().probability, 0f)
        }
        assertTrue(SearchCandidates.parse("info move D4 order 0 pv D4", 19).isEmpty())
    }

    @Test
    fun rejectsInvalidCoordinatesAndSkipsI() {
        val invalid = listOf("I9", "K9", "A0", "A10", "A-1", "A+1", "A1x", "AA1", "resign")
        for (move in invalid) {
            assertTrue(move, SearchCandidates.parse("info move $move visits 1", 9).isEmpty())
        }
        assertEquals(8, SearchCandidates.parse("info move J9 visits 1", 9).single().vertex)
    }

    @Test
    fun coordinatesUseActualBoardSizeAndTopLeftOrigin() {
        for ((size, corner) in listOf(9 to "J", 13 to "N", 19 to "T", 25 to "Z")) {
            val result = SearchCandidates.parse(
                "info move A$size visits 1 info move ${corner}1 visits 1", size,
            )
            assertEquals(listOf(0, size * size - 1), result.map { it.vertex })
        }
        assertEquals(0, SearchCandidates.parse("info move a1 visits 1", 1).single().vertex)
    }

    @Test
    fun firstValidDuplicateWinsAndIsOnlyCountedOnce() {
        val result = SearchCandidates.parse(
            "info move D4 visits nope info move D4 visits 3 order 1 " +
                "info move d4 visits 100 order 0 info move pass visits 1 order 2 " +
                "info move PASS visits 100 order 0", 19,
        )
        assertEquals(listOf(288, -1), result.map { it.vertex })
        assertEquals(listOf(3L, 1L), result.map { it.visits })
        assertEquals(0.75f, result[0].probability, 0f)
    }

    @Test
    fun missingOrInvalidOrdersFallBackToInputPositionWithStableTies() {
        val result = SearchCandidates.parse(
            "info move A9 visits 1 order 1 info move B9 visits 1 " +
                "info move C9 visits 1 order nope info move D9 visits 1 order -1", 9,
        )
        assertEquals(listOf(0, 1, 2, 3), result.map { it.vertex })
        assertEquals(listOf(1, 1, 2, 3), result.map { it.order })
    }

    @Test
    fun trailingRootInfoDoesNotOverrideCandidateOrCreateCandidates() {
        val result = SearchCandidates.parse(
            "info move D4 visits 3 order 0 rootInfo visits 900 order 10 info move pass visits 50", 19,
        )
        assertEquals(SearchCandidate(288, 3, 1f, 0), result.single())
    }

    @Test
    fun principalVariationIsNotParsedAsCandidateMetadata() {
        val result = SearchCandidates.parse("info move D4 visits 3 pv Q16 visits 900 order 10", 19)
        assertEquals(SearchCandidate(288, 3, 1f, 0), result.single())
    }

    @Test
    fun veryLargeVisitsDoNotOverflowProbabilityTotal() {
        val result = SearchCandidates.parse(
            "info move A1 visits ${Long.MAX_VALUE} info move pass visits ${Long.MAX_VALUE}", 9,
        )
        assertEquals(2, result.size)
        assertTrue(result.all { it.probability == 0.5f })
    }

    @Test
    fun emptyUnrelatedAndInvalidBoardInputsAreSafe() {
        for (line in listOf("", "  \n\t", "=", "play D4", "info", "info move", "rootInfo visits 10")) {
            assertTrue(SearchCandidates.parse(line, 19).isEmpty())
        }
        for (size in listOf(-1, 0, 26, Int.MAX_VALUE)) {
            assertTrue(SearchCandidates.parse("info move pass visits 1", size).isEmpty())
        }
    }
}
