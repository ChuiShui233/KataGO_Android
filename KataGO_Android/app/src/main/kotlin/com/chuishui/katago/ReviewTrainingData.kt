package com.chuishui.katago

import com.chuishui.katago.go.BoardState
import org.json.JSONArray
import org.json.JSONObject

/** Games are supplied newest first. Keep the original archive order, not the order of drills. */
internal class TrainingGame(
    val id: String,
    val record: ReviewRecord,
    val points: Map<Int, ReviewPoint>,
    val moves: List<MoveDiagnosis>,
)

internal class TrainingQuestion(val game: TrainingGame, val mistake: MoveDiagnosis) {
    val cursor = mistake.step - 1
    val key = "${game.id}:${mistake.color}:$cursor"
    val before = game.points.getValue(cursor)
    val best = reviewBestMove(before)

    fun position(): BoardState {
        val board = BoardState(game.record.boardSize)
        for (stone in game.record.setup) board.grid[stone.vertex] = stone.color
        for (index in 0 until cursor) {
            val move = game.record.moves[index]
            board.forcePlay(move.vertex, move.color, move.pass)
        }
        return board
    }
}

internal fun trainingGames(records: List<Pair<ReviewRecord, Map<Int, ReviewPoint>>>): List<TrainingGame> =
    records.mapNotNull { (record, points) ->
        val player = record.player?.takeIf { it == 'B' || it == 'W' } ?: return@mapNotNull null
        val moves = reviewDiagnostics(record, points).filter {
            it.color == player && record.moves.getOrNull(it.step - 1)?.color == player &&
                points.containsKey(it.step - 1) && points.containsKey(it.step)
        }
        if (moves.isEmpty()) null else TrainingGame(reviewId(record), record, points, moves)
    }.distinctBy { it.id to it.record.instanceId }

internal fun trainingQuestions(games: List<TrainingGame>) = games.flatMap { game ->
    game.moves.filter { it.severity >= 2 }.map { TrainingQuestion(game, it) }
}.distinctBy { it.key }.sortedWith(compareByDescending<TrainingQuestion> { it.mistake.severity }.thenByDescending { it.mistake.rateLoss })

internal data class TrainingResult(val correct: Boolean, val rateLoss: Float, val pointLoss: Float?)

/** Re-search is required even for a matching coordinate; inconclusive searches never affect accuracy. */
internal fun trainingResult(before: ReviewPoint, after: ReviewPoint?, player: Char, matchesBest: Boolean): TrainingResult? {
    if (after == null) return null
    val loss = reviewLoss(before, after, player) ?: return null
    val sign = if (player == 'B') 1f else -1f
    val points = before.blackLead?.let { a -> after.blackLead?.let { b ->
        ((a - b) * sign).takeIf { it.isFinite() }?.coerceAtLeast(0f)
    } }
    val correct = matchesBest || (loss <= .020001f && (points == null || points <= 1f))
    return TrainingResult(correct, loss, points)
}

internal data class TrainingAttempt(val key: String, val time: Long, val move: String, val result: TrainingResult)

internal fun trainingHistoryArray(attempts: List<TrainingAttempt>): JSONArray = JSONArray().apply {
    attempts.forEach { a ->
        put(JSONObject().put("id", a.key).put("time", a.time).put("move", a.move)
            .put("correct", a.result.correct).put("rate", a.result.rateLoss).put("lead", a.result.pointLoss))
    }
}

internal fun encodeTrainingHistory(attempts: List<TrainingAttempt>): String = trainingHistoryArray(attempts).toString()

internal fun decodeTrainingHistory(raw: String?): List<TrainingAttempt> =
    decodeTrainingHistoryArray(runCatching { JSONArray(raw ?: "[]") }.getOrNull())

internal fun decodeTrainingHistoryArray(array: JSONArray?): List<TrainingAttempt> {
    if (array == null) return emptyList()
    return (0 until array.length()).mapNotNull { index ->
        runCatching {
            val a = array.getJSONObject(index)
            val rate = a.getDouble("rate").toFloat()
            require(rate in 0f..1f)
            TrainingAttempt(a.getString("id"), a.getLong("time"), a.getString("move"),
                TrainingResult(a.getBoolean("correct"), rate, a.optDouble("lead").toFloat().takeIf { it.isFinite() }))
        }.getOrNull()
    }
}
