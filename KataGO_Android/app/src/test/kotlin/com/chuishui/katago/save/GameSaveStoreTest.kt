package com.chuishui.katago.save

import com.chuishui.katago.go.BoardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GameSaveStoreTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun roundTripKeepsGapsAndPassButDropsFuture() {
        val store = GameSaveStore(temp.newFolder())
        val moves = listOf(BoardState.Move(1, 'B'), BoardState.Move(-1, 'W', pass = true))
        store.save(9, 'W', moves, 0, 0, 0, emptyList(), listOf(0f, null, 1f, 0.9f)).getOrThrow()
        val saved = store.list().single()
        assertEquals(moves, saved.moves)
        assertEquals(listOf(0f, null, 1f), saved.blackWinrates)
        assertFalse(saved.isAuto)
    }

    @Test fun legacyAndMalformedRatesDoNotLoseTheGame() {
        val dir = temp.newFolder()
        val store = GameSaveStore(dir)
        val file = dir.resolve("game_1.json")
        file.writeText("""{"moves":[{"vertex":1}]}""")
        assertEquals(emptyList<Float?>(), store.list().single().blackWinrates)
        file.writeText("""{"moves":[{},{},{}],"blackWinrates":[1.2,0.25,"bad"]}""")
        assertEquals(listOf(null, 0.25f, null, null), store.list().single().blackWinrates)
    }

    @Test fun automaticCheckpointsStaySeparateAndManualSavesAreNeverEvicted() {
        val store = GameSaveStore(temp.newFolder())
        repeat(GameSaveStore.MAX_AUTO_SAVES + 3) { i ->
            store.save(9, 'W', listOf(BoardState.Move(i + 1, 'B')), 0, 0, 0, emptyList(), auto = true)
                .getOrThrow()
        }
        val automatic = store.list()
        assertEquals(GameSaveStore.MAX_AUTO_SAVES, automatic.size)
        assertTrue(automatic.all { it.isAuto })
        assertTrue(automatic.none { it.file.name.startsWith("game_") })

        store.save(9, 'W', listOf(BoardState.Move(40, 'B')), 0, 0, 0, emptyList()).getOrThrow()
        val all = store.list()
        assertEquals(1, all.count { !it.isAuto })
        assertEquals(GameSaveStore.MAX_AUTO_SAVES, all.count { it.isAuto })
        assertEquals(40, all.first { !it.isAuto }.moves.single().vertex)
    }
}
