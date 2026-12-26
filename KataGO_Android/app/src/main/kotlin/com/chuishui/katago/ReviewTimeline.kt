package com.chuishui.katago

import com.chuishui.katago.go.BoardState
import kotlin.math.roundToInt

internal data class ReviewFrame(
    val grid: List<Char>,
    val numbers: List<Int>,
    val last: BoardState.Move?,
    val coordinate: String?,
    val nextPlayer: Char,
)

/** A private rules mirror supplies capture deltas once, not on every drag event. */
internal class ReviewTimeline(size: Int, moves: List<BoardState.Move>, pv: List<String>) {
    private val board = BoardState(size)
    val gameLength: Int
    val variationLength: Int get() = board.moves.size - gameLength

    init {
        for (move in moves) {
            val before = board.moves.size
            board.forcePlay(move.vertex, move.color, move.pass)
            if (board.moves.size == before) break
        }
        gameLength = board.moves.size
        for (token in pv) {
            if (gameLength != moves.size) break
            if (board.moves.size >= 2 && board.moves.last().pass && board.moves[board.moves.size - 2].pass) break
            val point = board.fromGtpCoord(token) ?: break
            // Skipping a bad move would assign the wrong colour to the rest of the PV.
            if (!board.play(point, board.currentPlayer)) break
        }
    }

    fun frame(variation: Boolean, step: Int): ReviewFrame {
        val base = if (variation) gameLength else 0
        val end = base + step.coerceIn(0, if (variation) variationLength else gameLength)
        val grid = MutableList(board.size * board.size) { ' ' }
        val numbers = MutableList(grid.size) { 0 }
        for (index in 0 until end) {
            val move = board.moves[index]
            if (move.pass) continue
            grid[move.vertex] = move.color
            if (index >= base) numbers[move.vertex] = index - base + 1
            for (removed in move.removed) {
                grid[removed] = ' '
                numbers[removed] = 0
            }
        }
        val last = board.moves.getOrNull(end - 1)
        val coordinate = last?.takeUnless { it.pass }?.let { board.toGtpCoord(it.vertex) }
        return ReviewFrame(grid, numbers, last, coordinate, if (end % 2 == 0) 'B' else 'W')
    }
}

internal fun reviewRates(rates: List<Float?>, gameLength: Int): List<Float?> =
    List(gameLength + 1) { i -> rates.getOrNull(i)?.takeIf { it in 0f..1f } }

internal fun reviewStep(fraction: Float, length: Int): Int =
    (fraction.coerceIn(0f, 1f) * length).roundToInt()
