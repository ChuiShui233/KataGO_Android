package com.chuishui.katago

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WinrateHistoryTest {
    @Test fun firstCandidateOnly() {
        val result = WinrateHistory.parse(
            "= info move D4 visits 12 winrate 5.2e-1 order 0 pv D4 Q16 pass " +
                "info move C3 winrate 0.22 pv C3 rootInfo winrate 0.4"
        )
        assertEquals(WinrateHistory.Analysis(0.52f, listOf("D4", "Q16", "pass")), result)
    }

    @Test fun noFallbackToSecondCandidateOrRoot() {
        assertEquals(WinrateHistory.Analysis(null, emptyList()), WinrateHistory.parse(
            "info move A1 visits 2 info move B2 winrate 1 pv B2"
        ))
        assertEquals(WinrateHistory.Analysis(0f, listOf("pass")), WinrateHistory.parse(
            "info\tmove pass winrate 0 pv pass rootInfo winrate 1"
        ))
        assertNull(WinrateHistory.parse("play D4"))
        for (bad in listOf("NaN", "Infinity", "1.01", "-0.5", "x")) {
            assertEquals(WinrateHistory.Analysis(null, listOf("A1")),
                WinrateHistory.parse("info move A1 winrate $bad pv A1 pvVisits 4"))
        }
    }

    @Test fun indexByPositionAndDropUndoneBranch() {
        val opening = WinrateHistory.record(emptyList(), 0, 0.4f)
        val before = WinrateHistory.record(opening, 3, 1f)
        val after = WinrateHistory.record(before, 1, 0f)
        assertEquals(listOf(0.4f, null, null, 1f), before)
        assertEquals(listOf(0.4f, 0f, null, 1f), after)
        val undone = WinrateHistory.resize(after, 1)
        assertEquals(listOf(0.4f, 0f, null, null), WinrateHistory.resize(undone, 3))
        assertEquals(undone, WinrateHistory.record(undone, 1, Float.NaN))
    }

    @Test fun rootSearchEstimateIsSeparateFromCandidateWinrate() {
        val line = "info move Q16 visits 3 winrate 0.510 order 0 pv Q16 " +
            "rootInfo visits 12 utility -0.03 winrate 0.493296 scoreLead -2.31 scoreSelfplay -3.0 pvVisits 7"
        assertEquals(WinrateHistory.Analysis(0.510f, listOf("Q16")), WinrateHistory.parse(line))
        assertEquals(WinrateHistory.RootEval(0.493296f, -2.31f), WinrateHistory.parseRoot(line))
        assertEquals(WinrateHistory.RootEval(null, null), WinrateHistory.parseRoot("rootInfo visits 3"))
        assertNull(WinrateHistory.parseRoot("winrate 0.4 scoreLead 1.2"))
    }
}
