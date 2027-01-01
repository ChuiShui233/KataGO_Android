package com.chuishui.katago

import com.chuishui.katago.go.BoardState
import java.util.WeakHashMap
import kotlin.math.abs

internal data class MoveDiagnosis(
    val step: Int,
    val color: Char,
    val rateLoss: Float,
    val pointLoss: Float?,
    val severity: Int,
    val good: Boolean,
    val match: Boolean,
    val phase: Int,
    val category: String,
)

// Only board facts, never analysis, are shared between budgets. A new immutable game/branch
// gets its own facts and a completed game is not kept alive by this cache.
private class BoardFacts(val tag: String?, val linked: IntArray)
private val factsByGame = WeakHashMap<ReviewRecord, List<BoardFacts?>>()

private fun boardFacts(record: ReviewRecord): List<BoardFacts?> = synchronized(factsByGame) {
    factsByGame.getOrPut(record) {
        val n = record.boardSize
        val b = BoardState(n)
        for (stone in record.setup) if (stone.vertex in b.grid.indices) b.grid[stone.vertex] = stone.color
        val neighbors = Array(n * n) { v ->
            listOfNotNull((v - n).takeIf { it >= 0 }, (v + n).takeIf { it < n * n },
                (v - 1).takeIf { v % n != 0 }, (v + 1).takeIf { v % n != n - 1 })
        }
        // Count distinct liberties. A shared liberty may border several stones of the same group.
        val seen = IntArray(n * n)
        val stack = IntArray(n * n)
        var mark = 0
        fun inAtari(start: Int): Boolean {
            mark++
            var liberty = -1
            var count = 1
            stack[0] = start
            seen[start] = mark
            while (count > 0) {
                for (v in neighbors[stack[--count]]) {
                    if (b.grid[v] == ' ') {
                        if (liberty != -1 && liberty != v) return false
                        liberty = v
                    } else if (b.grid[v] == b.grid[start] && seen[v] != mark) {
                        seen[v] = mark
                        stack[count++] = v
                    }
                }
            }
            return liberty != -1
        }
        val facts = MutableList<BoardFacts?>(record.moves.size) { null }
        record.moves.forEachIndexed { i, move ->
            if (move.pass || move.vertex < 0) {
                b.forcePlay(-1, move.color, pass = true)
                facts[i] = BoardFacts("pass", intArrayOf())
            } else {
                // Save pairs of adjacent friendly stones already present before the move.
                // A swing in control of empty territory alone is not evidence of a group at risk.
                val linked = buildList {
                    for (v in b.grid.indices) if (b.grid[v] == move.color) {
                        for (other in neighbors[v]) if (other > v && b.grid[other] == move.color) {
                            add(v * b.grid.size + other)
                        }
                    }
                }.toIntArray()
                b.forcePlay(move.vertex, move.color)
                if (b.moves.size != i + 1) return@getOrPut facts
                val captures = b.moves.last().removed
                if (i > 0 && record.moves[i - 1].vertex in captures) facts[i - 1] = BoardFacts("captured", intArrayOf())
                val tag = when {
                    captures.isNotEmpty() -> "capture"
                    inAtari(move.vertex) -> "self_atari"
                    neighbors[move.vertex].any { b.grid[it] != ' ' && b.grid[it] != move.color && inAtari(it) } -> "atari"
                    neighbors[move.vertex].count { b.grid[it] == move.color } >= 3 -> "dense_shape"
                    else -> null
                }
                facts[i] = BoardFacts(tag, linked)
            }
        }
        facts
    }
}

internal fun reviewBestMove(point: ReviewPoint): String? = point.candidates.firstOrNull()?.move ?: point.pv.firstOrNull()

internal fun reviewTurningPoint(before: ReviewPoint, after: ReviewPoint): Boolean =
    (before.blackRate - .5f) * (after.blackRate - .5f) < 0f && abs(before.blackRate - after.blackRate) >= .1f - 1e-6f

/** Root deltas are estimates, not a forced re-search of the played move. No estimates across gaps. */
internal fun reviewDiagnostics(record: ReviewRecord, points: Map<Int, ReviewPoint>): List<MoveDiagnosis> {
    if (points.size < 2) return emptyList()
    val facts = boardFacts(record)
    val n = record.boardSize
    val board = BoardState(n)
    return record.moves.mapIndexedNotNull { i, move ->
        val before = points[i] ?: return@mapIndexedNotNull null
        val after = points[i + 1] ?: return@mapIndexedNotNull null
        val rate = reviewLoss(before, after, move.color) ?: return@mapIndexedNotNull null
        val sign = if (move.color == 'B') 1f else -1f
        val loss = if (before.blackLead != null && after.blackLead != null)
            ((before.blackLead - after.blackLead) * sign).takeIf { it.isFinite() }?.coerceAtLeast(0f) else null
        val best = reviewBestMove(before)?.let(board::fromGtpCoord)
        val match = best != null && best == (if (move.pass) -1 else move.vertex)
        // A matching top choice followed by a search swing suggests evaluation instability, not a mistake.
        val severity = when {
            match -> 0
            rate >= .20f - 1e-6f || (loss ?: 0f) >= 10f -> 4
            rate >= .10f - 1e-6f || (loss ?: 0f) >= 5f -> 3
            rate >= .05f - 1e-6f || (loss ?: 0f) >= 2f -> 2
            rate >= .02f - 1e-6f || (loss ?: 0f) >= 1f -> 1
            else -> 0
        }
        val first = before.candidates.firstOrNull()
        val second = before.candidates.getOrNull(1)
        // Highlight only matches with a well-searched, substantially worse alternative.
        val good = match && !move.pass && rate < .02f && (loss ?: 0f) < 1f && first != null && second != null &&
            first.visits >= 16 && second.visits >= 8 && (first.blackRate - second.blackRate) * sign >= .05f
        val phase = when {
            i < n * n / 8 -> 0
            i < n * n / 2 -> 1
            else -> 2
        }
        val factsAtMove = facts[i]
        fun controlFlipped(v: Int) = before.ownership[v] * sign > .45f && after.ownership[v] * sign < -.45f
        val lifeRisk = severity >= 2 && before.ownership.size == n * n && after.ownership.size == n * n &&
            factsAtMove?.linked?.any { pair ->
                controlFlipped(pair / (n * n)) && controlFlipped(pair % (n * n))
            } == true
        val category = if (lifeRisk) "group_risk" else factsAtMove?.tag ?: when {
            severity >= 2 && best != null && best >= 0 &&
                maxOf(abs(best % n - move.vertex % n), abs(best / n - move.vertex / n)) * 2 >= n -> "direction"
            reviewTurningPoint(before, after) -> "lead_change"
            match -> "top_choice"
            loss != null && loss >= 1f && rate < .02f * loss -> "point_loss"
            rate >= .02f -> "rate_loss"
            else -> "other"
        }
        MoveDiagnosis(i + 1, move.color, rate, loss, severity, good, match, phase, category)
    }
}
