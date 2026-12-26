package com.chuishui.katago

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisStudyTest {
    @Test
    fun focusClauseMapsTopLeftVerticesToGtpCoordinates() {
        assertEquals("focus Q16 0.75", FocusStudy.gtpClause(72, 19))
        assertEquals("focus D4 0.75", FocusStudy.gtpClause(288, 19))
        assertEquals("focus A9 0.75", FocusStudy.gtpClause(0, 9))
        assertEquals("focus J1 0.75", FocusStudy.gtpClause(80, 9))
        assertEquals("focus N1 0.75", FocusStudy.gtpClause(13 * 13 - 1, 13))
        assertEquals("focus T19 0.75", FocusStudy.gtpClause(18, 19))
    }

    @Test
    fun focusClauseRejectsMissingOffBoardPassAndInvalidBoardSizes() {
        assertNull(FocusStudy.gtpClause(null, 19))
        assertNull(FocusStudy.gtpClause(-1, 19))
        assertNull(FocusStudy.gtpClause(361, 19))
        assertNull(FocusStudy.gtpClause(0, 0))
        assertNull(FocusStudy.gtpClause(0, 26))
    }

    @Test
    fun focusProbabilityIsFiniteRoundedAndFormattedForGtp() {
        assertEquals(0.75f, FocusStudy.normalizeProbability(0.754f), 0f)
        assertEquals(FocusStudy.DEFAULT_PROBABILITY, FocusStudy.normalizeProbability(Float.NaN), 0f)
        assertEquals(FocusStudy.DEFAULT_PROBABILITY, FocusStudy.normalizeProbability(Float.NEGATIVE_INFINITY), 0f)
        assertEquals(0.99f, FocusStudy.normalizeProbability(1f), 0f)
        assertEquals(0.1f, FocusStudy.normalizeProbability(-1f), 0f)
        assertTrue(FocusStudy.gtpClause(72, 19, 0.87f)!!.endsWith(" 0.87"))
        // Values supplied outside the dialog range stay valid for the engine.
        assertTrue(FocusStudy.gtpClause(72, 19, 0.33f)!!.endsWith(" 0.33"))
        assertEquals("1,234,567", FocusStudy.formatVisits(1_234_567L))
        assertEquals("-12", FocusStudy.formatVisits(-12L))
    }

    @Test
    fun focusWinrateFormattingHandlesMissingAndInvalidValues() {
        assertEquals("52.3%", FocusStudy.formatWinrate(0.5234f))
        assertEquals("100.0%", FocusStudy.formatWinrate(1f))
        assertNull(FocusStudy.formatWinrate(null))
        assertNull(FocusStudy.formatWinrate(Float.NaN))
        assertNull(FocusStudy.formatWinrate(1.2f))
        assertNull(FocusStudy.formatWinrate(-0.1f))
    }

    @Test
    fun candidateParserReadsKataFractionAndLzIntegerWinrates() {
        val result = SearchCandidates.parse(
            "info move D4 visits 100 winrate 0.5234 order 0 " +
                "info move Q16 visits 50 winrate 4812 order 1 " +
                "info move C3 visits 10 winrate 1.5 order 2 " +
                "info move D16 visits 5 winrate -0.2 order 3 " +
                "info move Q4 visits 4 winrate NAN order 4 " +
                "info move R4 visits 3 winrate 10001 order 5",
            19,
        )
        assertEquals(listOf(0.5234f, 0.4812f, null, null, null, null), result.map { it.winrate })
        assertEquals(listOf(288, 72, 306, 60, 300, 301), result.map { it.vertex })
    }

    @Test
    fun missingWinrateKeepsBackwardCompatibleNullDefault() {
        val candidate = SearchCandidates.parse("info move D4 visits 1 order 0", 19).single()
        assertEquals(SearchCandidate(288, 1, 1f, 0), candidate)
        assertNull(candidate.winrate)
    }

    @Test
    fun opponentCapNormalizesInvalidAndOutOfRangeInputs() {
        assertEquals(0, OpponentVisitCap.normalize(Int.MIN_VALUE))
        assertEquals(0, OpponentVisitCap.normalize(-3))
        assertEquals(0, OpponentVisitCap.normalize(0))
        assertEquals(0, OpponentVisitCap.normalize(1))
        assertEquals(2, OpponentVisitCap.normalize(2))
        assertEquals(32, OpponentVisitCap.normalize(32))
        assertEquals(OpponentVisitCap.MAX_VALUE, OpponentVisitCap.normalize(Int.MAX_VALUE))
    }

    @Test
    fun opponentCapConfigIsAbsentWhenOffAndIncludesRecommendedCompanionsWhenOn() {
        assertTrue(OpponentVisitCap.configOverrides(0).isEmpty())
        assertTrue(OpponentVisitCap.configOverrides(1).isEmpty())
        assertTrue(OpponentVisitCap.configOverrides(-5).isEmpty())
        assertEquals(
            listOf("visitCapContempt = 16", "useNoisePruning = false", "valueWeightExponent = 0"),
            OpponentVisitCap.configOverrides(16),
        )
        assertEquals("visitCapContempt = 1024", OpponentVisitCap.configOverrides(99999).first())
    }

    @Test
    fun opponentCapWarnsWhenCloseToSearchThreads() {
        assertTrue(OpponentVisitCap.isTooCloseToThreads(2, 1))
        assertTrue(OpponentVisitCap.isTooCloseToThreads(8, 4))
        assertFalse(OpponentVisitCap.isTooCloseToThreads(9, 4))
        assertFalse(OpponentVisitCap.isTooCloseToThreads(0, 4))
        assertFalse(OpponentVisitCap.isTooCloseToThreads(8, 0))
    }
}
