package com.chuishui.katago

import com.chuishui.katago.engine.GtpEngine
import com.chuishui.katago.go.BoardState
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.atomic.AtomicReference

internal data class ReviewCandidate(
    val move: String,
    val blackRate: Float,
    val blackLead: Float?,
    val visits: Int,
)

/** Root values are always from Black's perspective, including when White is to play. */
internal data class ReviewPoint(
    val blackRate: Float,
    val blackLead: Float?,
    val pv: List<String>,
    val visits: Int,
    val candidates: List<ReviewCandidate> = emptyList(),
    /** Row-major from the top left. KataGo already applies the BLACK perspective. */
    val ownership: List<Float> = emptyList(),
)

// A time-limited search can end well below the requested budget. Do not flag
// mistakes from a handful of visits, or from unverified saved history.
private const val MIN_LOSS_VISITS = 32

internal fun reviewLoss(before: ReviewPoint, after: ReviewPoint, color: Char): Float? {
    if (minOf(before.visits, after.visits) < MIN_LOSS_VISITS ||
        before.blackRate !in 0f..1f || after.blackRate !in 0f..1f) return null
    return when (color) {
        'B' -> before.blackRate - after.blackRate
        'W' -> after.blackRate - before.blackRate
        else -> return null
    }.coerceAtLeast(0f)
}

private val rootVisits = Regex("""\brootInfo\s+visits\s+(\d+)(?=\s|$)""")
private val candidateStart = Regex("""\binfo\s+move\s+""")
private val whitespace = Regex("""\s+""")
private val coordinate = Regex("""[A-HJ-T](?:[1-9]|1[0-9])|pass""", RegexOption.IGNORE_CASE)

private fun parseCandidate(text: String, size: Int?): ReviewCandidate? {
    val fields = text.trim().split(whitespace)
    fun field(name: String) = fields.indexOf(name).takeIf { it >= 0 }?.let { fields.getOrNull(it + 1) }
    val move = fields.first()
    if (!coordinate.matches(move)) return null
    if (size != null && !move.equals("pass", true) &&
        ("ABCDEFGHJKLMNOPQRST".indexOf(move.first().uppercaseChar()) !in 0 until size || move.drop(1).toInt() > size)) return null
    val rate = field("winrate")?.toFloatOrNull()?.takeIf { it in 0f..1f } ?: return null
    val lead = field("scoreLead")?.toFloatOrNull()?.takeIf { it.isFinite() }
    val visits = field("visits")?.toIntOrNull()?.takeIf { it > 0 } ?: return null
    return ReviewCandidate(move, rate, lead, visits)
}

private fun parseOwnership(text: String, size: Int?): List<Float> {
    if (text.isBlank()) return emptyList()
    val values = text.trim().split(whitespace, limit = 362)
    if (size != null && values.size != size * size) return emptyList()
    if (size == null && values.size !in setOf(81, 169, 361)) return emptyList()
    return values.map { it.toFloatOrNull()?.takeIf { value -> value in -1f..1f } ?: return emptyList() }
}

internal fun parseReviewPoint(line: String, size: Int? = null): ReviewPoint? {
    val header = rootVisits.find(line) ?: return null
    val visits = header.groupValues[1].toIntOrNull() ?: return null
    if (visits <= 0) return null
    val rootText = line.substring(header.range.first)
    val root = WinrateHistory.parseRoot(rootText.substringBefore("ownership")) ?: return null
    val rate = root.blackWinrate ?: return null
    val moves = line.substring(0, header.range.first)
    val candidates = moves.split(candidateStart, limit = 7).drop(1).take(5).mapNotNull { parseCandidate(it, size) }
    val ownership = parseOwnership(rootText.substringAfter("ownership", ""), size)
    return ReviewPoint(rate, root.scoreLead, WinrateHistory.parse(moves)?.pv.orEmpty(), visits, candidates, ownership)
}

/** Requires exclusive use of a running engine configured with reportAnalysisWinratesAs = BLACK. */
internal suspend fun analyzeReview(
    engine: GtpEngine,
    record: ReviewRecord,
    visits: Int,
    steps: List<Int>,
    onPoint: (Int, ReviewPoint) -> Unit,
) {
    val previous = engine.onAnalysis
    try {
        runReview(record, visits, steps, onPoint) { command, receive ->
            engine.send(command) { issued ->
                engine.onAnalysis = { id, line -> if (id == issued) receive?.invoke(line) }
            }
        }
    } finally {
        engine.onAnalysis = previous
    }
}

/** Replay once in chronological order. Only recorded moves, never search suggestions, change the board. */
internal suspend fun runReview(
    record: ReviewRecord,
    visits: Int,
    steps: List<Int>,
    onPoint: (Int, ReviewPoint) -> Unit,
    send: suspend (String, ((String) -> Unit)?) -> String,
) {
    if (steps.isEmpty()) return
    require(visits > 0 && steps.all { it in 0..record.moves.size })
    require(record.boardSize in 2..19)
    val board = BoardState(record.boardSize)
    val rules = record.rules ?: "chinese"
    require(rules.matches(Regex("[a-zA-Z0-9_-]+")))
    val komi = record.komi ?: if (board.size <= 13) 7.0 else 7.5
    require(komi.isFinite())

    fun stone(move: BoardState.Move): String {
        require(move.color == 'B' || move.color == 'W')
        require(move.pass || move.vertex in board.grid.indices)
        val vertex = if (move.pass) "pass" else board.toGtpCoord(move.vertex)
        return "${move.color} $vertex"
    }

    suspend fun command(text: String) {
        currentCoroutineContext().ensureActive()
        val reply = send(text, null).trim()
        // GtpEngine delivers empty successes as either "" or "=", and local
        // transport failures as "= ERR ..." or "= timeout", not GTP errors.
        check(reply.isEmpty() || reply == "=") { "${text.substringBefore(' ')}: $reply" }
    }

    command("boardsize ${board.size}")
    command("clear_board")
    command("kata-set-rules $rules")
    command("komi $komi")
    command("kata-set-param maxVisits $visits")
    if (record.setup.isNotEmpty()) {
        require(record.setup.none { it.pass })
        command(record.setup.joinToString(" ", prefix = "set_position ", transform = ::stone))
    }

    var played = 0
    for (step in steps.toSortedSet()) {
        while (played < step) {
            command("play ${stone(record.moves[played])}")
            played++
        }
        val player = if (step == 0) {
            record.nextPlayer ?: record.moves.firstOrNull()?.color ?: 'B'
        } else {
            record.moves.getOrNull(step)?.color ?: if (record.moves[step - 1].color == 'B') 'W' else 'B'
        }
        require(player == 'B' || player == 'W')
        currentCoroutineContext().ensureActive()
        // KataGo emits a final snapshot before the play reply, even for fast searches.
        val last = AtomicReference<String>()
        val reply = send("kata-search_analyze_cancellable $player 50 rootInfo true maxmoves 5 ownership true", last::set).trim()
        currentCoroutineContext().ensureActive()
        check(reply.startsWith("play ") && reply != "play cancelled") { "Search at $step: $reply" }
        val point = checkNotNull(last.get()?.let { parseReviewPoint(it, board.size) }) { "Missing rootInfo at $step" }
        onPoint(step, point)
    }
}
