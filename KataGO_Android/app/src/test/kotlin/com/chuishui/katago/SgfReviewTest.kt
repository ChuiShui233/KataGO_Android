package com.chuishui.katago

import com.chuishui.katago.go.BoardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SgfReviewTest {
    private fun parse(sgf: String) = parseReviewSgf(sgf.toByteArray())

    @Test
    fun readsOnlyFirstGameAndMainLineIgnoringSgfInsideComments() {
        val record = parse(
            "\uFEFF (;FF[4]GM[1]SZ[13]PB[甲]PW[乙]KM[6.5]RU[Japanese]RE[W+R]" +
                "C[CA[GBK\\] (;B[aa\\])];B[bc](;W[](;B[tt])(;B[dd]))(;W[ee])) (;B[cc])",
        )
        assertEquals("甲 vs 乙", record.title)
        assertEquals(13, record.boardSize)
        assertEquals(6.5, record.komi!!, 0.0)
        assertEquals("japanese", record.rules)
        assertEquals("W+R", record.result)
        assertEquals(
            listOf(BoardState.Move(27, 'B'), BoardState.Move(-1, 'W', true), BoardState.Move(-1, 'B', true)),
            record.moves,
        )
    }

    @Test
    fun setupDoesNotConsumeMovesAndCapturedStonesAreRecorded() {
        val record = parse("(;SZ[9]HA[2]AB[aa][ii]AW[ba]KM[0.5];W[ab];B[ef])")
        assertEquals('W', record.nextPlayer)
        assertEquals(listOf(0, 80, 1), record.setup.map { it.vertex })
        assertEquals(2, record.moves.size)
        assertEquals(listOf(0), record.moves[0].removed)
        assertEquals(1, record.moves[0].captures)
    }

    @Test
    fun rangeSetupRemovalAndExplicitPlayer() {
        val record = parse("(;AB[aa:bb]HA[3];AE[ba]PL[B])")
        assertEquals(19, record.boardSize)
        assertEquals(listOf(0, 19, 20), record.setup.map { it.vertex })
        assertEquals('B', record.nextPlayer)
        assertTrue(record.moves.isEmpty())
        assertNull(record.komi)
        assertEquals('W', parse("(;HA[2]AB[aa][bb])").nextPlayer)
    }

    @Test
    fun declaredAndUndeclaredLegacyEncodingAndEscapes() {
        val text = "(;CA[GBK]GN[对\\]局\\\r\n一\\\\二];B[aa])"
        assertEquals("对]局一\\二", parseReviewSgf(text.toByteArray(charset("GBK"))).title)
        val fallback = "(;GN[围棋];B[aa])".toByteArray(charset("GBK"))
        assertEquals("围棋", parseReviewSgf(fallback).title)
    }

    @Test
    fun onlyKnownRulesCanReachEngine() {
        for ((input, expected) in mapOf(
            "Chinese Rules" to "chinese", "Chinese_KGS" to "chinese-ogs", "Korean" to "korean",
            "AGA" to "aga", "New Zealand" to "nz", "Tromp-Taylor" to "tromp-taylor",
        )) assertEquals(expected, parse("(;RU[$input];B[aa])").rules)
        assertNull(parse("(;RU[Japanese\nquit];B[aa])").rules)
    }

    @Test
    fun rejectsMalformedUnsupportedOrIllegalRecordsRatherThanReturningPartialGame() {
        for (sgf in listOf(
            "", "(;)", "(;GM[2];B[aa])", "(;SZ[20];B[aa])", "(;SZ[9];B[aj])",
            "(;B[aa]W[bb])", "(;B[aa][bb])", "(;B[aa];W[aa])", "(;B[aa];AB[bb])",
            "(;AB[aa]AW[aa])", "(;AB[ba][ab];W[aa])", "(;HA[2];W[aa])", "(;PL[X];B[aa])",
            "(;KM[NaN];B[aa])", "(;KM[7.25];B[aa])", "(;CA[bad-charset];B[aa])",
            "(;B[aa]", "(;B[aa])extra", "(;B[aa];C[broken)", "(;B[aa]())",
            "(;".repeat(65) + "B[aa]" + ")".repeat(65), "(" + ";B[]".repeat(2001) + ")",
        )) {
            try {
                parse(sgf)
                fail("Unexpectedly accepted ${sgf.take(80)}")
            } catch (_: IllegalArgumentException) {
                // Expected public import error.
            }
        }
    }
}
