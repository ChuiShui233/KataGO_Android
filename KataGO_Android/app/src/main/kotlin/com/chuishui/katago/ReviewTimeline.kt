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
internal class ReviewTimeline(
    size: Int, moves: List<BoardState.Move>, pv: List<String>,
    private val setup: List<BoardState.Move> = emptyList(),
    private val initialPlayer: Char? = null,
    private val pvPlayer: Char? = null,
) {
    private val board = BoardState(size)
    val gameLength: Int
    val variationLength: Int get() = board.moves.size - gameLength

    init {
        for (stone in setup) board.grid[stone.vertex] = stone.color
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
            if (!board.play(point, next(board.moves.size))) break
        }
    }

    private fun next(end: Int): Char {
        if (end == gameLength && pvPlayer != null) return pvPlayer
        if (end == 0) return initialPlayer ?: board.moves.firstOrNull()?.color ?: 'B'
        return board.moves.getOrNull(end)?.color ?: if (board.moves[end - 1].color == 'B') 'W' else 'B'
    }

    /** Replay the prefix rather than copying a grid: the last move's ko ban must survive. */
    fun trialAt(step: Int): ReviewTrial {
        require(step in 0..gameLength)
        val copy = BoardState(board.size)
        for (stone in setup) copy.grid[stone.vertex] = stone.color
        for (index in 0 until step) {
            val move = board.moves[index]
            copy.forcePlay(move.vertex, move.color, move.pass)
        }
        return ReviewTrial(copy, next(step))
    }

    fun frame(variation: Boolean, step: Int): ReviewFrame {
        val base = if (variation) gameLength else 0
        val end = base + step.coerceIn(0, if (variation) variationLength else gameLength)
        val grid = MutableList(board.size * board.size) { ' ' }
        for (stone in setup) grid[stone.vertex] = stone.color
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
        return ReviewFrame(grid, numbers, last, coordinate, next(end))
    }
}

internal fun reviewRates(rates: List<Float?>, gameLength: Int): List<Float?> =
    List(gameLength + 1) { i -> rates.getOrNull(i)?.takeIf { it in 0f..1f } }

internal fun reviewStep(fraction: Float, length: Int): Int =
    (fraction.coerceIn(0f, 1f) * length).roundToInt()

/** A disposable sandbox. Undo never crosses the branch point; only trial stones get numbers. */
internal class ReviewTrial(private val board: BoardState, private val first: Char) {
    private val base = board.moves.size
    val count get() = board.moves.size - base
    private val next get() = if (count % 2 == 0) first else if (first == 'B') 'W' else 'B'

    fun play(vertex: Int): Boolean = vertex in -1 until board.grid.size &&
        board.play(vertex, next, pass = vertex == -1)

    fun undo() {
        if (count > 0) board.popLast()
    }

    fun frame(): ReviewFrame {
        val numbers = MutableList(board.grid.size) { 0 }
        for (i in base until board.moves.size) {
            val move = board.moves[i]
            if (!move.pass) numbers[move.vertex] = i - base + 1
            for (v in move.removed) numbers[v] = 0
        }
        val last = board.moves.lastOrNull()
        return ReviewFrame(board.grid.toList(), numbers, last,
            last?.takeUnless { it.pass }?.let { board.toGtpCoord(it.vertex) }, next)
    }
}

internal fun adjacentCritical(critical: Set<Int>, step: Int, length: Int, forward: Boolean): Int? =
    if (forward) critical.filter { it > step && it <= length }.minOrNull()
    else critical.filter { it in 1 until step }.maxOrNull()
