package com.chuishui.katago

import com.chuishui.katago.go.BoardState.Move
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ReviewQueueTest {
    @get:Rule val temp = TemporaryFolder()
    private val record = ReviewRecord("A 棋局", 9,
        listOf(Move(9, 'W', captures = 1, removed = listOf(0)), Move(-1, 'B', pass = true)),
        blackWinrates = listOf(null, .625f, null), setup = listOf(Move(0, 'B'), Move(1, 'W')),
        komi = 6.5, rules = "japanese", result = "W+R", nextPlayer = 'W', player = 'B',
        branches = listOf(listOf(Move(30, 'W'))), instanceId = "instance-123")
    private val job = ReviewQueueJob("key", "record", record, File("model.bin").absoluteFile,
        64, setOf(2, 0, 1), setOf(1), ReviewQueueStatus.RUNNING, updated = 1234, order = 4)

    @Test fun snapshotRestoresSelectedLineWithoutKeepingUnrelatedBranches() {
        val restored = decodeReviewJob(job.id, job.encodeJob(), job.cached, job.updated)
        assertEquals(job.copy(record = record.copy(branches = emptyList())), restored)
        assertEquals(listOf(0, 2), restored.restored().missing)
        assertEquals(1, restored.item().done)
        assertEquals(3, restored.item().total)
    }

    @Test fun committedPointsOverrideStaleRunningSnapshotAfterPowerLoss() {
        val all = decodeReviewJob(job.id, job.encodeJob(), setOf(0, 1, 2), 1235L).restored()
        assertTrue(all.full)
        assertEquals(ReviewQueueStatus.COMPLETED, all.status)
        assertTrue(all.missing.isEmpty())
        assertEquals(ReviewQueueStatus.QUEUED, job.restored().status)
        for (status in listOf(ReviewQueueStatus.PAUSED, ReviewQueueStatus.CANCELLED, ReviewQueueStatus.FAILED)) {
            val paused = job.copy(status = status, error = "test failure")
            val decoded = decodeReviewJob(job.id, paused.encodeJob(), job.cached, job.updated)
            assertEquals(status, decoded.restored().status)
            assertEquals("test failure", decoded.error)
        }
    }

    @Test fun activeTargetMergeAndForcedInvalidationDoNotDiscardOtherCache() {
        val subset = job.copy(requested = setOf(1, 2))
        val merged = subset.submitted(setOf(2, 0), false)
        assertEquals(setOf(0, 1, 2), merged.requested)
        assertEquals(ReviewQueueStatus.RUNNING, merged.status)
        val done = job.copy(cached = setOf(0, 1, 2), status = ReviewQueueStatus.COMPLETED)
        assertTrue(done.submitted(setOf(1), false).missing.isEmpty())
        val force = done.submitted(setOf(1), true)
        assertEquals(listOf(1), force.missing)
        assertEquals(setOf(0, 2), force.cached)
        assertEquals(ReviewQueueStatus.QUEUED, force.status)
    }

    @Test fun pointRoundTripIncludesAlternativesAndOwnership() {
        val point = ReviewPoint(.875f, null, listOf("pass", "C8"), 256,
            candidates = listOf(ReviewCandidate("D4", .7f, -3.5f, 32), ReviewCandidate("pass", .3f, null, 5)),
            ownership = List(81) { (it - 40) / 40f })
        assertEquals(point, decodeReviewPoint(point.encodePoint()))
        val sparse = ReviewPoint(.375f, -5f, emptyList(), 32)
        assertEquals(sparse, decodeReviewPoint(sparse.encodePoint()))
    }

    @Test fun cacheKeysCanDetectModelReplacementAndDifferentBudgets() {
        val model = temp.newFile("test model.bin")
        val key = reviewQueueKey("game", model, 64)
        assertEquals(key, reviewQueueKey("game", model, 64))
        assertNotEquals(key, reviewQueueKey("game", model, 256))
        assertNotEquals(key, reviewQueueKey("other", model, 64))
        model.writeText("replaced")
        assertNotEquals(key, reviewQueueKey("game", model, 64))
    }

    @Test fun singlePositionRefreshDoesNotTriggerPaidSummary() {
        val full = job.copy(cached = setOf(0, 1, 2), status = ReviewQueueStatus.COMPLETED)
        assertTrue(full.summaryEligible)
        assertFalse(full.copy(requested = setOf(1, 2)).summaryEligible)
        assertFalse(full.copy(status = ReviewQueueStatus.CANCELLED).summaryEligible)
        assertFalse(full.copy(cached = setOf(0, 2)).summaryEligible)
    }

    @Test fun preferCoverageThenBudgetThenRecency() {
        val full = job.copy(cached = setOf(0, 1, 2))
        val best = full.copy(visits = 256, updated = 101L)
        val candidates = listOf(full, best, best.copy(updated = 100L), job.copy(visits = 10000))
        assertEquals(best, candidates.maxWithOrNull(reviewCacheOrder))
    }
}
