package com.chuishui.katago

import com.chuishui.katago.go.BoardState.Move
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReviewArchiveTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun idUsesOnlyNormalizedPositionHistory() {
        val base = ReviewRecord("Game", 9, listOf(Move(5, 'W')), setup = listOf(Move(1, 'B'), Move(2, 'B')))
        val same = base.copy(title = "new", instanceId = "other", rules = "chinese", komi = 7.0, player = 'B',
            nextPlayer = 'W', setup = base.setup.reversed(), result = "B+R", branches = listOf(listOf(Move(6, 'W'))))
        assertTrue(reviewId(base).matches(Regex("[0-9a-f]{64}")))
        assertEquals(reviewId(base), reviewId(same))
        for (different in listOf(base.copy(komi = 7.5), base.copy(boardSize = 19), base.copy(rules = "aga"),
            base.copy(nextPlayer = 'B'), base.copy(setup = emptyList()), base.copy(moves = listOf(Move(4, 'W'))))) {
            assertNotEquals(reviewId(base), reviewId(different))
        }
    }

    @Test fun sgfBranchesAfterCapturesAreRestoredAndExportable() {
        val game = parseReviewSgf("(;SZ[9]AB[aa][ii]HA[2]AW[ba]PL[W]GN[对局\\]一]KM[0.5]RU[Japanese]RE[W+R](;W[ab](;B[])(;B[ee]))(;W[dd];B[ab]))".toByteArray())
        assertEquals(2, game.branches.size)
        assertEquals(listOf(0), game.moves.first().removed)
        assertTrue(game.moves.last().pass)
        assertEquals(40, game.branches[0].last().vertex)
        assertTrue(game.branches[1].last().removed.isEmpty())
        assertEquals(game, parseReviewSgf(exportReviewSgf(game).toByteArray()))
    }

    @Test fun rejectExcessiveBranchesAndInvalidVariations() {
        for (source in listOf("(;SZ[9];B[aa](;W[bb])(;W[aa]))", "(;SZ[9]" + "(;B[aa])".repeat(129) + ")")) {
            assertThrows(IllegalArgumentException::class.java) { parseReviewSgf(source.toByteArray()) }
        }
    }

    @Test fun storedAnnotationsAreIndependentFromCheckpointsAndRepeatedGames() {
        val directory = folder.newFolder()
        val archive = ReviewArchive(directory)
        val record = ReviewRecord("初始", 9, listOf(Move(5, 'B')), listOf(null, .4f), player = 'B')
        archive.save(record)
        val entry = archive.entries { fail() }.single()
        archive.edit(entry.copy(record = entry.record.copy(title = "新标题", player = 'W'), favorite = true))
        archive.save(record.copy(blackWinrates = emptyList()))
        val restored = ReviewArchive(directory).entries { fail() }.single()
        assertEquals("新标题", restored.record.title)
        assertEquals('W', restored.record.player)
        assertEquals(listOf(null, .4f), restored.record.blackWinrates)
        assertTrue(restored.favorite)
        for (id in listOf("checkpoint-auto_1", "checkpoint-game_2", "game1", "game2")) archive.save(record.copy(instanceId = id))
        archive.save(record.copy(instanceId = "spectator", player = null))
        assertEquals(6, archive.list().size)
        assertEquals(setOf(null, "game1", "game2"), archive.history().map { it.instanceId }.toSet())
        assertTrue(archive.entries { fail() }.zipWithNext().all { (a,b) -> a.created >= b.created })
    }

    @Test fun checkpointSavesEnterTrainingWhenTheyAreTheOnlyCopy() {
        val directory = folder.newFolder()
        val archive = ReviewArchive(directory)
        val game = ReviewRecord("Saved", 9, listOf(Move(5, 'B')), player = 'B', instanceId = "checkpoint-auto_1")
        archive.save(game)
        assertEquals(listOf("checkpoint-auto_1"), archive.history().map { it.instanceId })
        // An archived copy of the same moves wins over the recovery snapshot.
        archive.save(game.copy(instanceId = "live-1"))
        assertEquals(listOf("live-1"), archive.history().map { it.instanceId })
        // Snapshots without a player never enter training.
        archive.save(game.copy(instanceId = "checkpoint-auto_2", player = null))
        assertTrue(archive.history().none { it.instanceId == "checkpoint-auto_2" })
    }

    @Test fun corruptFilesDoNotGetOverwrittenOrHideGoodRecords() {
        val directory = folder.newFolder()
        val archive = ReviewArchive(directory)
        val game = ReviewRecord("Valid", 9, listOf(Move(5, 'B')))
        archive.save(game)
        val invalid = game.copy(moves = listOf(Move(7, 'B')))
        val bad = directory.resolve("${reviewId(invalid)}.json").apply { writeText("?") }
        val damaged = mutableListOf<String>()
        assertEquals(1, archive.entries { damaged += it.name }.size)
        assertEquals(listOf(bad.name), damaged)
        assertTrue(runCatching { archive.save(invalid) }.isFailure)
        assertEquals("?", bad.readText())
    }

    @Test fun deleteRemovesArchiveRecordsOnly() {
        val directory = folder.newFolder()
        val archive = ReviewArchive(directory)
        val game = ReviewRecord("Game", 9, listOf(Move(5, 'B')), player = 'B')
        val second = game.copy(moves = listOf(Move(6, 'B')))
        val entry = ReviewArchiveEntry(archive.save(game), System.currentTimeMillis())
        archive.save(second)
        // Foreign files (like a game save) in the same directory are never touched.
        val save = directory.resolve("auto_1.sgf").apply { writeText("(;SZ[9];B[aa])") }
        assertEquals(1, archive.delete(listOf(entry.id)))
        val remaining = archive.entries { fail() }.single()
        assertEquals(reviewId(second), remaining.id)
        assertEquals(6, remaining.record.moves.single().vertex)
        assertTrue(save.exists())
        // Unknown or malformed ids are ignored instead of throwing or deleting anything else.
        assertEquals(0, archive.delete(listOf(entry.id, "../../escape", "auto_1")))
        assertEquals(1, archive.list().size)
        assertEquals(2, directory.listFiles()!!.size)
    }
}
