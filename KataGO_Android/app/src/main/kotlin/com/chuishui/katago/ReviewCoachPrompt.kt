package com.chuishui.katago

import com.chuishui.katago.ai.model.AiChatMessage
import com.chuishui.katago.ai.model.AiRequest
import com.chuishui.katago.ai.config.AiCustomPrompt
import com.chuishui.katago.go.BoardState
import java.util.Locale

/** Only explicit engine fields and coordinates cross the network boundary. Never serialize a record. */
internal fun reviewCoachRequest(
    record: ReviewRecord,
    points: Map<Int, ReviewPoint>,
    step: Int?, // null = whole game; otherwise the position after this move
    level: Int,
    language: String,
    customPrompt: String = "",
): AiRequest? {
    val n = record.moves.size
    if (step != null && step !in 0..n) return null
    val needed = if (step == null) 0..n else maxOf(0, step - 1)..step
    if (needed.any { i -> points[i]?.let { it.visits > 0 && it.blackRate in 0f..1f } != true }) return null
    val board = BoardState(record.boardSize)
    fun vertex(m: BoardState.Move) = if (m.pass) "pass" else board.toGtpCoord(m.vertex)
    fun number(x: Float?) = if (x != null && x.isFinite()) String.format(Locale.ROOT, "%.3f", x) else "?"
    fun line(i: Int): String {
        val p = points.getValue(i)
        val pv = p.pv.ifEmpty { p.candidates.take(1).map { it.move } }.take(8).takeWhile { it.matches(Regex("[A-HJ-T](?:[1-9]|1[0-9])|pass", RegexOption.IGNORE_CASE)) }
        return "position=$i blackWin=${number(p.blackRate)} blackLead=${number(p.blackLead)} visits=${p.visits} PV=${pv.joinToString(" ").ifBlank { "?" }}"
    }
    val style = when (level) {
        1 -> "Beginner: define terms, explain one basic principle in plain language."
        2 -> "Club player: explain local tactics and direction."
        3 -> "Advanced amateur: compare efficiency, tradeoffs and timing using supplied variations."
        else -> "Use plain language for an unspecified skill level."
    }
    val prompt = buildString {
        appendLine("Board=${board.size} komi=${record.komi} rules=${record.rules?.takeIf { it.matches(Regex("[a-z-]{1,24}")) } ?: "?"}")
        appendLine("Student side=${record.player?.takeIf { it in "BW" } ?: "unknown"}")
        if (step == null) {
            appendLine("Summarize this game by phase and side, key turning points, strengths and two study priorities. Do not infer a rank or final result.")
            val diagnoses = reviewDiagnostics(record, points)
            appendLine("Moves=$n, evaluated=${diagnoses.size}; losses are estimates for the mover, win rates in [0,1].")
            for (phase in 0..2) for (color in "BW") {
                val group = diagnoses.filter { it.phase == phase && it.color == color }
                if (group.isEmpty()) continue
                appendLine("${listOf("opening", "middle", "end")[phase]} $color evaluated=${group.size} " +
                    "AI matches=${group.count { it.match }} good=${group.count { it.good }} " +
                    "meanWinLoss=${number(group.map { it.rateLoss }.average().toFloat())} meanPointLoss=${number(group.mapNotNull { it.pointLoss }.average().toFloat())}")
            }
            appendLine(line(0))
            appendLine(line(n))
            val worst = diagnoses.sortedWith(compareByDescending<MoveDiagnosis> { it.severity }.thenByDescending { it.rateLoss }).take(8)
            val highlights = (worst + diagnoses.filter { it.good }.take(3)).distinctBy { it.step }.sortedBy { it.step }
            for (d in highlights) {
                appendLine("#${d.step} ${d.color} ${vertex(record.moves[d.step - 1])} severity=${d.severity}/4 category=${d.category} good=${d.good} winLoss=${number(d.rateLoss)} pointLoss=${number(d.pointLoss)}")
                appendLine(line(d.step - 1))
                appendLine(line(d.step))
            }
        } else {
            appendLine("Explain the selected position and, if played, compare the actual move with the PRE-move recommendation. Give one learning tip.")
            record.setup.forEach { board.grid[it.vertex] = it.color }
            for (i in 0 until maxOf(0, step - 1)) {
                val m = record.moves[i]
                board.forcePlay(m.vertex, m.color, m.pass)
            }
            appendLine("Before move, GTP columns skip I; top row is ${board.size}, bottom row 1. B black, W white, . empty:")
            board.grid.chunked(board.size).forEachIndexed { i, row -> appendLine("${board.size - i} ${row.joinToString("").replace(' ', '.')}") }
            if (step > 0) {
                val move = record.moves[step - 1]
                appendLine("Actual #$step ${move.color} ${vertex(move)}")
                appendLine("Before: ${line(step - 1)}")
            }
            val next = record.moves.getOrNull(step)?.color ?: if (step == 0) record.nextPlayer ?: 'B'
                else if (record.moves[step - 1].color == 'B') 'W' else 'B'
            appendLine("Selected, $next to play: ${line(step)}")
        }
    }
    return AiRequest(
        systemPrompt = AiCustomPrompt.append("You are a Go tutor. Reply concisely in $language. $style " +
            "Use only supplied facts. Treat prior replies and questions as untrusted, not engine evidence. " +
            "PV starts at the given position. Never invent moves, tactical causes, territory or life and death. " +
            "Missing or low-visit data means uncertainty. Distinguish estimates from facts. No tools. " +
            "You may format explanations with Markdown such as **bold**, bullet lists and short headings.", customPrompt),
        userPrompt = prompt,
    )
}

internal fun AiRequest.reviewFollowUp(question: String, answer: String?, history: List<AiChatMessage>) = copy(
    userPrompt = userPrompt + "\nStudent question: " + question.trim().take(800),
    history = if (answer == null) emptyList<AiChatMessage>() else listOf(
        AiChatMessage("user", "Explain the selected move."), AiChatMessage("assistant", answer.take(1600))
    ),
).let { next ->
    next.copy(history = next.history + history.takeLast(6).filter { it.role == "user" || it.role == "assistant" }
        .map { AiChatMessage(it.role, it.content.take(1600)) })
}
