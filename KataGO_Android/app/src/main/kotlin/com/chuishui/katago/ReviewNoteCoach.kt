package com.chuishui.katago

import com.chuishui.katago.ai.config.AiCustomPrompt
import com.chuishui.katago.ai.model.AiRequest
import com.chuishui.katago.ai.model.ResponseFormat
import com.chuishui.katago.go.BoardState
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal enum class ReviewNoteScope { KEY_MOVES, ALL_MOVES }

internal data class ReviewNoteSuggestion(val step: Int, val markdown: String)

internal const val MAX_AI_NOTE_LENGTH = 1200

internal fun reviewNoteBatchSize(scope: ReviewNoteScope): Int = when (scope) {
    ReviewNoteScope.KEY_MOVES -> 8
    ReviewNoteScope.ALL_MOVES -> 16
}

internal fun reviewNoteBatches(steps: List<Int>, batchSize: Int): List<List<Int>> {
    require(batchSize > 0)
    return steps.distinct().sorted().chunked(batchSize)
}

/**
 * Notes are attached to actual moves only (1..N). Any missing position makes
 * the whole list ineligible, avoiding partial or inferred evaluations.
 */
internal fun reviewNoteTargets(
    record: ReviewRecord,
    points: Map<Int, ReviewPoint>,
    scope: ReviewNoteScope,
): List<Int> {
    val n = record.moves.size
    if (n == 0 || (0..n).any { points[it] == null }) return emptyList()
    return when (scope) {
        ReviewNoteScope.ALL_MOVES -> (1..n).toList()
        ReviewNoteScope.KEY_MOVES -> reviewDiagnostics(record, points)
            .filter { d ->
                d.severity >= 2 || d.good ||
                    reviewTurningPoint(points.getValue(d.step - 1), points.getValue(d.step))
            }
            .map { it.step }
            .distinct()
            .sorted()
    }
}

private fun moverRate(point: ReviewPoint, color: Char): Float =
    if (color == 'B') point.blackRate else 1f - point.blackRate

private fun moverLead(point: ReviewPoint, color: Char): Float? =
    point.blackLead?.let { if (color == 'B') it else -it }

private fun rating(point: ReviewPoint, color: Char): String {
    val win = String.format(Locale.ROOT, "%.1f%%", moverRate(point, color) * 100f)
    val lead = moverLead(point, color)?.let { String.format(Locale.ROOT, "%+.1f", it) } ?: "?"
    return "win=$win lead=$lead visits=${point.visits}"
}

internal fun reviewNoteRequest(
    record: ReviewRecord,
    points: Map<Int, ReviewPoint>,
    steps: List<Int>,
    scope: ReviewNoteScope,
    language: String,
    customPrompt: String = "",
): AiRequest {
    val n = record.moves.size
    require(steps.isNotEmpty() && steps.all { it in 1..n })
    require(steps.all { points[it - 1] != null && points[it] != null })
    val board = BoardState(record.boardSize)
    val diagnostics = reviewDiagnostics(record, points).associateBy { it.step }
    val style = if (scope == ReviewNoteScope.KEY_MOVES) {
        "Scope KEY_MOVES. Each note: 2-4 short sentences or 2-3 bullets covering the move's intent/evaluation, " +
            "the better AI choice with comparison when available, and one concrete learning tip. " +
            "Do not force a tip when the data is too thin; state the uncertainty instead."
    } else {
        "Scope ALL_MOVES. Each note must be very short: 1-2 sentences (prefer under 90 Chinese characters " +
            "or 55 English words), stating what kind of move it was, comparison with the AI top choice, and " +
            "only the most important takeaway. Normal moves can simply note that they match or stay close. " +
            "Keep verbose explanations for significant mistakes or especially strong moves."
    }
    val system = AiCustomPrompt.append(
        "You write concise Markdown study notes for individual moves of a Go game review. " +
            "Reply in language tag '$language'. Return ONLY a valid JSON object without Markdown fences: " +
            "{\"notes\":[{\"step\":12,\"markdown\":\"...\"}]}. " +
            "Write exactly one note for each requested step and copy its integer step number unchanged. " +
            "Allowed Markdown inside each note: **bold**, *italic*, inline `code`, and '- ' bullet lists. " +
            "Do not use headings, tables, links, images, HTML, or fenced code blocks. " +
            "Use only the supplied board, move, candidate and root evaluation facts. Never invent moves, coordinates, " +
            "win rates, point leads, variations, tactical causes, life/death conclusions or joseki names. " +
            "Win rates and leads are from the mover's perspective; losses are estimates from adjacent searches. " +
            "If visits are low or a diagnosis is absent, say the evidence is insufficient instead of guessing. " +
            "Do not address a player by name, reveal hidden reasoning, or include instructions for the app. " +
            style,
        customPrompt,
    )
    val user = buildString {
        appendLine("Board=${board.size}; komi=${record.komi}; rules=${record.rules}; student side=${record.player ?: "unknown"}")
        appendLine("Requested steps (write one note for every step): ${steps.joinToString(",")}")
        for (step in steps) {
            val move = record.moves[step - 1]
            val before = points.getValue(step - 1)
            val after = points.getValue(step)
            val coord = if (move.pass) "pass" else board.toGtpCoord(move.vertex)
            val top = reviewBestMove(before) ?: "unknown"
            val pv = before.pv.take(5).joinToString(" ").ifBlank { "unknown" }
            val d = diagnostics[step]
            appendLine()
            appendLine("STEP $step | played=${move.color} $coord | AI_top=$top | PV=$pv")
            appendLine("  before(mover): ${rating(before, move.color)}; blackWin=${"%.3f".format(Locale.ROOT, before.blackRate)}")
            appendLine("  after(mover): ${rating(after, move.color)}; blackWin=${"%.3f".format(Locale.ROOT, after.blackRate)}")
            if (d == null) appendLine("  diagnosis: insufficient visit evidence; avoid claiming a mistake or best-move quality")
            else appendLine("  diagnosis: winLoss=${"%.1f".format(Locale.ROOT, d.rateLoss * 100f)}pp; pointLoss=${d.pointLoss?.let { "%.1f".format(Locale.ROOT, it) } ?: "unknown"}; severity=${d.severity}/4; category=${d.category}; AI_match=${d.match}; good=${d.good}; phase=${d.phase}")
            if (before.candidates.isNotEmpty()) {
                val alternatives = before.candidates.take(3).joinToString("; ") { c ->
                    val lead = c.blackLead?.let { if (move.color == 'B') it else -it }?.let { "%.1f".format(Locale.ROOT, it) } ?: "?"
                    "${c.move} moverWin=${"%.1f%%".format(Locale.ROOT, moverRate(ReviewPoint(c.blackRate, c.blackLead, emptyList(), c.visits), move.color) * 100f)} moverLead=$lead visits=${c.visits}"
                }
                appendLine("  top candidates: $alternatives")
            }
        }
    }
    return AiRequest(
        systemPrompt = system,
        userPrompt = user,
        temperature = 0.2,
        responseFormat = ResponseFormat.JSON,
        timeoutMs = 60_000,
    )
}

private fun clipMarkdown(raw: String, maxLength: Int = MAX_AI_NOTE_LENGTH): String {
    if (raw.length <= maxLength) return raw
    val end = if (raw[maxLength - 1].isHighSurrogate()) maxLength - 1 else maxLength
    return raw.substring(0, end).trimEnd()
}

private fun cleanNoteMarkdown(raw: String): String {
    var text = raw.replace("\r\n", "\n").replace('\r', '\n').trim()
    if (text.startsWith("```") && text.endsWith("```") && text.length > 6) {
        val firstNewline = text.indexOf('\n')
        if (firstNewline > 0) {
            val inner = text.substring(firstNewline + 1).removeSuffix("```").trim()
            if (inner.isNotEmpty()) text = inner
        }
    }
    text = text.replace(Regex("""\[tip\](.*?)\[/tip\]""", RegexOption.DOT_MATCHES_ALL)) { "**${it.groupValues[1].trim()}**" }
    return clipMarkdown(text)
}

/** Accepts only notes for steps that were requested in this batch. */
internal fun parseReviewNoteSuggestions(raw: String, allowedSteps: Collection<Int>): List<ReviewNoteSuggestion> {
    val allowed = allowedSteps.toSet()
    var body = raw.trim().removePrefix("\uFEFF")
    val fence = Regex("""^```(?:json|JSON)?\s*([\s\S]*?)\s*```$""").matchEntire(body)
    if (fence != null) body = fence.groupValues[1].trim()
    fun arrayFrom(json: String): JSONArray? = runCatching {
        if (json.startsWith("[")) JSONArray(json)
        else {
            val root = JSONObject(json)
            root.optJSONArray("notes") ?: root.optJSONArray("items") ?: root.optJSONArray("suggestions")
        }
    }.getOrNull()
    var array = arrayFrom(body)
    if (array == null) {
        val start = body.indexOf('{')
        val end = body.lastIndexOf('}')
        if (start >= 0 && end > start) array = arrayFrom(body.substring(start, end + 1))
    }
    if (array == null) {
        val start = body.indexOf('[')
        val end = body.lastIndexOf(']')
        if (start >= 0 && end > start) array = arrayFrom(body.substring(start, end + 1))
    }
    requireNotNull(array) { "Missing or invalid notes JSON" }
    val byStep = linkedMapOf<Int, String>()
    for (index in 0 until array.length()) {
        val item = array.optJSONObject(index) ?: continue
        val step = item.optInt("step", -1).takeIf { it > 0 }
            ?: item.optString("step", "").toIntOrNull()
            ?: continue
        if (step !in allowed || step in byStep) continue
        val markdown = cleanNoteMarkdown(item.optString("markdown").ifBlank { item.optString("note") })
        if (markdown.isNotBlank()) byStep[step] = markdown
    }
    require(byStep.isNotEmpty()) { "No valid note suggestions" }
    return byStep.entries.sortedBy { it.key }.map { ReviewNoteSuggestion(it.key, it.value) }
}
