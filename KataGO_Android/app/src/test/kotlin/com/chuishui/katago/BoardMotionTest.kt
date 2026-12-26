package com.chuishui.katago

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardMotionTest {
    private val empty = List(9) { ' ' }
    private fun candidate(vertex: Int, probability: Float = 0.5f, order: Int = 0) =
        SearchCandidate(vertex, 100L, probability, order)

    @Test fun initialExistingPositionAndUninitializedFrameAreIdle() {
        val motion = BoardMotion()
        assertFalse(motion.frame(0).needsFrame)
        motion.update(listOf('B', 'W', ' '), 42, emptyList(), 'B', 100)
        assertTrue(motion.frame(100).placementProgress.isEmpty())
        assertFalse(motion.frame(200).needsFrame)
    }

    @Test fun singlePlacementRunsFor260msAndUnchangedUpdatesDoNotRestart() {
        val motion = BoardMotion()
        motion.update(empty, 0, emptyList(), 'B', 0)
        val played = empty.toMutableList().apply { this[4] = 'B' }
        motion.update(played, 1, emptyList(), 'W', 100)
        assertEquals(0f, motion.frame(100).placementProgress.getValue(4), 0f)
        motion.update(played, 1, emptyList(), 'W', 230)
        assertEquals(0.5f, motion.frame(230).placementProgress.getValue(4), 0.00001f)
        assertTrue(motion.frame(359).needsFrame)
        assertTrue(motion.frame(360).placementProgress.isEmpty())
        assertFalse(motion.frame(360).needsFrame)
    }

    @Test fun engineHandoffWaitsForTheWholePlacementAnimation() {
        assertEquals(260L, BoardMotion.PLACEMENT_DURATION_MS)
        assertEquals(260L, BoardMotion.moveHandoffDelayMs(animationsEnabled = true))
        assertEquals(0L, BoardMotion.moveHandoffDelayMs(animationsEnabled = false))
    }

    @Test fun passUndoBulkLoadAndSameCountReplacementDoNotAnimate() {
        val motion = BoardMotion()
        motion.update(empty, 0, emptyList(), 'B', 0)
        val played = empty.toMutableList().apply { this[4] = 'B' }
        motion.update(played, 1, emptyList(), 'W', 10)
        motion.update(played, 2, emptyList(), 'B', 20) // Pass clears prior placement.
        assertFalse(motion.frame(20).needsFrame)
        motion.update(empty, 0, emptyList(), 'B', 30)
        assertFalse(motion.frame(30).needsFrame)
        motion.update(played, 12, emptyList(), 'W', 40)
        assertFalse(motion.frame(40).needsFrame)
        motion.update(empty, 12, emptyList(), 'W', 50)
        motion.update(played, 12, emptyList(), 'W', 60)
        assertFalse(motion.frame(60).needsFrame)
    }

    @Test fun captureAndMutableGridInputDetectOnlyNewStone() {
        val motion = BoardMotion()
        val grid = empty.toMutableList().apply { this[0] = 'W' }
        motion.update(grid, 1, emptyList(), 'B', 0)
        grid[0] = ' '
        grid[1] = 'B'
        motion.update(grid, 2, emptyList(), 'W', 10)
        assertEquals(setOf(1), motion.frame(10).placementProgress.keys)
    }

    @Test fun multipleAddedStonesAreNotASinglePlacement() {
        val motion = BoardMotion()
        motion.update(empty, 0, emptyList(), 'B', 0)
        motion.update(listOf('B', 'W', ' ', ' ', ' ', ' ', ' ', ' ', ' '), 1, emptyList(), 'W', 10)
        assertTrue(motion.frame(10).placementProgress.isEmpty())
    }

    @Test fun frequentRefreshKeepsOriginalTweenAndExactLatestProbability() {
        val motion = BoardMotion()
        motion.update(empty, 0, listOf(candidate(2)), 'B', 0)
        assertEquals(0f, motion.frame(0).candidates.single().opacity, 0f)
        assertEquals(0.5f, motion.frame(80).candidates.single().opacity, 0.00001f)
        val latest = candidate(2, 0.812345f).copy(visits = 678L)
        motion.update(empty, 0, listOf(latest), 'B', 100)
        assertEquals(latest, motion.frame(100).candidates.single().candidate)
        assertEquals(1f, motion.frame(160).candidates.single().opacity, 0f)
        motion.update(empty, 0, listOf(latest.copy(probability = 0.123f)), 'B', 200)
        assertEquals(1f, motion.frame(200).candidates.single().opacity, 0f)
        assertEquals(0.123f, motion.frame(200).candidates.single().candidate.probability, 0f)
    }

    @Test fun rankingUsesFirstEntryAndReversalsStartAtCurrentEmphasis() {
        val motion = BoardMotion()
        val a = candidate(1, order = 9)
        val b = candidate(2, order = 0)
        motion.update(empty, 0, listOf(a, b), 'B', 0)
        assertEquals(1f, motion.frame(160).candidates[0].emphasis, 0f)
        assertEquals(0f, motion.frame(160).candidates[1].emphasis, 0f)
        motion.update(empty, 0, listOf(b, a), 'B', 200)
        val halfway = motion.frame(280).candidates
        assertEquals(listOf(2, 1), halfway.map { it.candidate.vertex })
        assertTrue(halfway.all { it.emphasis == 0.5f && it.opacity == 1f })
        motion.update(empty, 0, listOf(a, b), 'B', 280)
        assertTrue(motion.frame(280).candidates.all { it.emphasis == 0.5f })
        assertEquals(1f, motion.frame(440).candidates[0].emphasis, 0f)
        assertEquals(0f, motion.frame(440).candidates[1].emphasis, 0f)
    }

    @Test fun removedEntriesFadeAfterCurrentEntriesWithoutRefreshRestart() {
        val motion = BoardMotion()
        motion.update(empty, 0, listOf(candidate(1), candidate(2)), 'B', 0)
        motion.update(empty, 0, listOf(candidate(2), candidate(3)), 'B', 200)
        assertEquals(listOf(2, 3, 1), motion.frame(200).candidates.map { it.candidate.vertex })
        assertEquals(0.5f, motion.frame(280).candidates.last().opacity, 0.00001f)
        motion.update(empty, 0, listOf(candidate(2), candidate(3)), 'B', 300)
        assertEquals(listOf(2, 3), motion.frame(360).candidates.map { it.candidate.vertex })
        motion.update(empty, 0, listOf(candidate(2)), 'B', 400)
        assertEquals(listOf(2), motion.frame(560).candidates.map { it.candidate.vertex })
    }

    @Test fun ReinsertDuringFadePreservesOpacity() {
        val motion = BoardMotion()
        motion.update(empty, 0, listOf(candidate(1), candidate(2)), 'B', 0)
        motion.update(empty, 0, listOf(candidate(2)), 'B', 200)
        motion.update(empty, 0, listOf(candidate(1, 0.9f), candidate(2)), 'B', 280)
        assertEquals(0.5f, motion.frame(280).candidates.first().opacity, 0.00001f)
        assertEquals(0.9f, motion.frame(280).candidates.first().candidate.probability, 0f)
        assertEquals(1f, motion.frame(440).candidates.first().opacity, 0f)
    }

    @Test fun emptyClearsImmediatelyIncludingFadingEntriesAndNewSearchStartsFresh() {
        val motion = BoardMotion()
        motion.update(empty, 0, listOf(candidate(1), candidate(2)), 'B', 0)
        motion.update(empty, 0, listOf(candidate(2)), 'B', 200)
        motion.update(empty, 0, emptyList(), 'B', 220)
        assertTrue(motion.frame(220).candidates.isEmpty())
        assertFalse(motion.frame(220).needsFrame)
        assertEquals(0f, motion.frame(220).pulse, 0f)
        motion.update(empty, 0, listOf(candidate(1)), 'B', 230)
        assertEquals(0f, motion.frame(230).candidates.single().opacity, 0f)
        assertEquals(listOf(1), motion.frame(1000).candidates.map { it.candidate.vertex })
    }

    @Test fun gridOrPlayerChangesDropOldEntriesAndResetEvenSharedVertices() {
        for (changeGrid in listOf(false, true)) {
            val motion = BoardMotion()
            motion.update(empty, 0, listOf(candidate(1), candidate(2)), 'B', 0)
            motion.update(empty, 0, listOf(candidate(2)), 'B', 200)
            val grid = if (changeGrid) empty.toMutableList().apply { this[8] = 'B' } else empty
            motion.update(grid, 0, listOf(candidate(2)), if (changeGrid) 'B' else 'W', 240)
            val result = motion.frame(240)
            assertEquals(listOf(2), result.candidates.map { it.candidate.vertex })
            assertEquals(0f, result.candidates.single().opacity, 0f)
            assertTrue(result.placementProgress.isEmpty())
        }
    }

    @Test fun undoOfTwoPassesInvalidatesCandidatesEvenWhenGridAndPlayerMatch() {
        val motion = BoardMotion()
        motion.update(empty, 4, listOf(candidate(1)), 'B', 0)
        assertEquals(1f, motion.frame(160).candidates.single().opacity, 0f)
        motion.update(empty, 2, listOf(candidate(2)), 'B', 200)
        assertEquals(listOf(2), motion.frame(200).candidates.map { it.candidate.vertex })
        assertEquals(0f, motion.frame(200).candidates.single().opacity, 0f)
    }

    @Test fun pulseIsBoundedSmoothPeriodicAndContinuesAfterTweensFinish() {
        val motion = BoardMotion()
        motion.update(empty, 0, listOf(candidate(1)), 'B', 100)
        assertEquals(0f, motion.frame(100).pulse, 0f)
        assertEquals(0.5f, motion.frame(400).pulse, 0.00001f)
        assertEquals(1f, motion.frame(700).pulse, 0.00001f)
        motion.update(empty, 0, listOf(candidate(1)), 'B', 900)
        assertEquals(0.5f, motion.frame(1000).pulse, 0.00001f)
        assertEquals(0f, motion.frame(1300).pulse, 0.00001f)
        for (time in 100L..2500L step 11) {
            assertTrue(motion.frame(time).pulse in 0f..1f)
            assertTrue(motion.frame(time).needsFrame)
        }
    }

    @Test fun finishingSearchDoesNotCancelStonePlacementButEventuallyBecomesIdle() {
        val motion = BoardMotion()
        motion.update(empty, 0, listOf(candidate(1)), 'B', 0)
        val grid = empty.toMutableList().apply { this[1] = 'B' }
        motion.update(grid, 1, emptyList(), 'W', 200)
        assertTrue(motion.frame(200).candidates.isEmpty())
        assertTrue(motion.frame(200).needsFrame)
        assertFalse(motion.frame(460).needsFrame)
        assertTrue(motion.frame(10000).candidates.isEmpty())
    }
}
