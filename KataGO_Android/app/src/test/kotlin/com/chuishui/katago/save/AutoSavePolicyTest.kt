package com.chuishui.katago.save

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSavePolicyTest {
    @Test fun defaultIntervalSavesEveryAcceptedMove() {
        assertEquals(1, AutoSavePolicy.DEFAULT_INTERVAL_MOVES)
        assertFalse(AutoSavePolicy.isAutoSaveDue(0, 0, AutoSavePolicy.DEFAULT_INTERVAL_MOVES))
        assertTrue(AutoSavePolicy.isAutoSaveDue(1, 0, AutoSavePolicy.DEFAULT_INTERVAL_MOVES))
        assertTrue(AutoSavePolicy.isAutoSaveDue(2, 1, AutoSavePolicy.DEFAULT_INTERVAL_MOVES))
    }

    @Test fun regularCheckpointFiresEveryIntervalMoves() {
        var anchor = 0
        val savedAt = mutableListOf<Int>()
        for (moves in 1..16) {
            if (AutoSavePolicy.isAutoSaveDue(moves, anchor, intervalMoves = 4)) {
                savedAt += moves
                anchor = moves
            }
        }
        assertEquals(listOf(4, 8, 12, 16), savedAt)
    }

    @Test fun checkpointWaitsForTheWholeInterval() {
        assertFalse(AutoSavePolicy.isAutoSaveDue(9, 5, intervalMoves = 5))
        assertTrue(AutoSavePolicy.isAutoSaveDue(10, 5, intervalMoves = 5))
        assertFalse(AutoSavePolicy.isAutoSaveDue(11, 10, intervalMoves = 5))
    }

    @Test fun loadedGameStartsANewIntervalFromItsCurrentMoveCount() {
        val loadedMoves = 37
        assertFalse(AutoSavePolicy.isAutoSaveDue(38, loadedMoves, intervalMoves = 5))
        assertFalse(AutoSavePolicy.isAutoSaveDue(41, loadedMoves, intervalMoves = 5))
        assertTrue(AutoSavePolicy.isAutoSaveDue(42, loadedMoves, intervalMoves = 5))
    }

    @Test fun undoingPastTheLastCheckpointSavesTheCurrentBranchImmediately() {
        assertTrue(AutoSavePolicy.isAutoSaveDue(8, 10, intervalMoves = 5))
        assertFalse(AutoSavePolicy.isAutoSaveDue(10, 10, intervalMoves = 5))
        assertFalse(AutoSavePolicy.isAutoSaveDue(6, 5, intervalMoves = 5))
        // After the undo checkpoint at move 8, the next regular one is five new moves later.
        assertFalse(AutoSavePolicy.isAutoSaveDue(12, 8, intervalMoves = 5))
        assertTrue(AutoSavePolicy.isAutoSaveDue(13, 8, intervalMoves = 5))
    }

    @Test fun intervalInputIsClampedToSupportedRange() {
        assertEquals(1, AutoSavePolicy.normalizeInterval(-3))
        assertEquals(1, AutoSavePolicy.normalizeInterval(0))
        assertEquals(1, AutoSavePolicy.normalizeInterval(1))
        assertEquals(7, AutoSavePolicy.normalizeInterval(7))
        assertEquals(20, AutoSavePolicy.normalizeInterval(20))
        assertEquals(20, AutoSavePolicy.normalizeInterval(99))
    }

    @Test fun intervalBelowRangeStillCountsAsEveryMove() {
        assertTrue(AutoSavePolicy.isAutoSaveDue(1, 0, intervalMoves = 0))
        assertFalse(AutoSavePolicy.isAutoSaveDue(1, 1, intervalMoves = 0))
    }
}
