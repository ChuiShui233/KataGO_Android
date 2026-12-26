package com.chuishui.katago.go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveNumbersTest {

    @Test
    fun numbersIncludePassesAndOwnerOfEachCurrentStone() {
        val board = BoardState(9)
        board.forcePlay(40, 'B')       // move 1
        board.forcePlay(-1, 'W', true) // move 2 pass
        board.forcePlay(41, 'W')       // move 3

        val numbers = moveNumbersForBoard(board)
        assertEquals(1, numbers[40])
        assertEquals(3, numbers[41])
        assertEquals(0, numbers[0])
    }

    @Test
    fun capturedPointIsClearedAndUndoRestoresItsEarlierNumber() {
        val board = BoardState(5)
        board.forcePlay(7, 'B')        // 1  (2,1)
        board.forcePlay(8, 'W')        // 2  (3,1) target
        board.forcePlay(9, 'B')        // 3  (4,1)
        board.forcePlay(-1, 'W', true) // 4 pass
        board.forcePlay(3, 'B')        // 5  (3,0) above target
        board.forcePlay(-1, 'W', true) // 6 pass
        board.forcePlay(13, 'B')       // 7  (3,2) below target, captures white at 8
        assertEquals(' ', board.grid[8])

        var numbers = moveNumbersForBoard(board)
        assertEquals(0, numbers[8])
        assertEquals(7, numbers[13])
        assertEquals(5, numbers[3])

        board.popLast()
        assertEquals('W', board.grid[8])
        numbers = moveNumbersForBoard(board)
        assertEquals(2, numbers[8])
        assertEquals(0, numbers[13])
    }

    @Test
    fun emptyAndSetupStonesWithoutRecordedMovesHaveNoNumber() {
        val board = BoardState(9)
        board.grid[4] = 'B'
        assertTrue(board.moves.isEmpty())
        assertEquals(0, moveNumbersForBoard(board)[4])
    }
}
