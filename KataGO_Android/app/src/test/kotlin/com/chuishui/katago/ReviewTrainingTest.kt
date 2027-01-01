package com.chuishui.katago

import com.chuishui.katago.go.BoardState.Move
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReviewTrainingTest {
    @get:Rule val folder = TemporaryFolder()

    private val before = ReviewPoint(.5f, 0f, listOf("D4"), 64)
    private val record = ReviewRecord("A", 9, listOf(Move(1, 'B'), Move(2, 'W')), player = 'B')
    private val points = mapOf(0 to before, 1 to before.copy(blackRate = .3f), 2 to before)

    @Test fun onlySelfAndCompleteSearchPairsCount() {
        val records = listOf(record.copy(player = null) to points, record to points,
            record.copy(title = "other", moves = record.moves.take(1)) to mapOf(0 to before))
        val games = trainingGames(records)
        assertEquals(1, games.size)
        val q = trainingQuestions(games).single()
        assertEquals(0, q.cursor)
        assertTrue(q.position().grid.all { it == ' ' })
        assertEquals("D4", q.best)
    }

    @Test fun sameTranscriptCountsDistinctGamesButOnlyOneExercise() {
        val records = listOf(record.copy(instanceId = "a") to points, record.copy(instanceId = "b") to points)
        val games = trainingGames(records + records)
        assertEquals(2, games.size)
        assertEquals(1, trainingQuestions(games).size)
    }

    @Test fun whiteReplaysSetupAndPrefixWithoutRevealingAnswer() {
        val game = record.copy(player = 'W', setup = listOf(Move(80, 'B')))
        val q = trainingQuestions(trainingGames(listOf(game to points))).single()
        assertEquals(1, q.cursor)
        val board = q.position()
        assertEquals('B', board.grid[80])
        assertEquals('B', board.grid[1])
        assertEquals(' ', board.grid[2])
        assertTrue(board.play(7, 'W'))
        assertEquals(' ', q.position().grid[7])
    }

    @Test fun requireVerificationAndCheckBothScoreAndColor() {
        assertNull(trainingResult(before, null, 'B', true))
        assertNull(trainingResult(before, before.copy(visits = 3), 'B', false))
        val whiteLoss = before.copy(blackLead = 2f, blackRate = .51f)
        assertFalse(trainingResult(before, whiteLoss, 'W', false)!!.correct)
        assertTrue(trainingResult(before, whiteLoss, 'W', true)!!.correct)
        assertTrue(trainingResult(before, whiteLoss, 'B', false)!!.correct)
        assertFalse(trainingResult(before, before.copy(blackRate = .45f), 'B', false)!!.correct)
        assertTrue(trainingResult(before, before.copy(blackRate = .48f, blackLead = -1f), 'B', false)!!.correct)
    }

    @Test fun historyRoundTripAndInvalidRows() {
        val attempts = listOf(TrainingAttempt("a", 10, "D4", TrainingResult(true, 0f, null)),
            TrainingAttempt("b", 20, "pass", TrainingResult(false, .1f, 3.1f)))
        val json = encodeTrainingHistory(attempts)
        assertEquals(attempts, decodeTrainingHistory(json))
        assertEquals(attempts, decodeTrainingHistory("[{}," + json.drop(1)))
        assertTrue(decodeTrainingHistory("broken").isEmpty())
    }

    @Test fun trainingStorePersistsFavoritesAndHistoryOnDisk() {
        val directory = folder.newFolder()
        val store = TrainingStore(directory)
        assertEquals(TrainingData(), store.load())
        val data = TrainingData(
            favorites = setOf("game:W:3", "game2:B:0"),
            attempts = listOf(
                TrainingAttempt("a", 10, "D4", TrainingResult(true, 0f, null)),
                TrainingAttempt("b", 20, "pass", TrainingResult(false, .1f, 3.1f)),
            ),
        )
        store.save(data)
        assertEquals(data, TrainingStore(directory).load())
        // A damaged file never crashes the training library.
        java.io.File(directory, "training.json").writeText("not json")
        assertEquals(TrainingData(), store.load())
    }

    @Test fun trainingStoreFallsBackWhenPrimaryDirectoryCannotBeCreated() {
        val blocked = folder.newFile("blocked")
        val backup = folder.newFolder()
        val store = TrainingStore(blocked, backup)
        val data = TrainingData(favorites = setOf("game:W:3"))
        store.save(data)
        assertTrue(java.io.File(backup, "training.json").isFile)
        assertEquals(data, TrainingStore(blocked, backup).load())
    }
}
