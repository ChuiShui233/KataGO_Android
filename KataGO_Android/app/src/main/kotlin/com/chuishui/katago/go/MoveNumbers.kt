package com.chuishui.katago.go

/**
 * Move number (1-based, passes included) currently visible on each occupied intersection, or 0 when
 * no recorded move owns that stone. If a captured point is played again, the latest placement wins;
 * after undo the remaining move list naturally restores the earlier owner's number.
 *
 * Pure so the renderer and unit tests share exactly the same numbering rules.
 */
fun moveNumbersForBoard(board: BoardState): List<Int> {
    val cellCount = board.size * board.size
    val numbers = IntArray(cellCount)
    board.moves.forEachIndexed { index, move ->
        if (!move.pass && move.vertex in 0 until cellCount) {
            numbers[move.vertex] = index + 1
        }
    }
    for (vertex in 0 until cellCount) {
        val stone = board.grid.getOrNull(vertex)
        if (stone != 'B' && stone != 'W') numbers[vertex] = 0
    }
    return numbers.toList()
}
