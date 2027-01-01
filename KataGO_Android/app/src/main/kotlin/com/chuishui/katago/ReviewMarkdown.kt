package com.chuishui.katago

import com.chuishui.katago.go.BoardState
import java.text.NumberFormat
import java.util.Locale

/** One immutable view of the selected line and model. Do not mix in historical estimates. */
internal class ReportSnapshot(
    val record: ReviewRecord,
    val points: Map<Int, ReviewPoint>,
    val meta: String,
    val progress: String,
    val levels: List<String>,
    val locale: Locale,
    val text: (Int) -> String,
) {
    val diagnostics = reviewDiagnostics(record, points)
    val sections = listOf(
        R.string.report_turn to diagnostics.filter { reviewTurningPoint(points.getValue(it.step - 1), points.getValue(it.step)) },
        R.string.report_good to diagnostics.filter { it.good },
        R.string.report_mistakes to diagnostics.filter { it.severity >= 2 }
            .sortedWith(compareByDescending<MoveDiagnosis> { it.severity }.thenByDescending { it.rateLoss }),
    )
    val phases = listOf(R.string.ai_phase_opening, R.string.ai_phase_middle, R.string.ai_phase_endgame).map(text)
    private val board = BoardState(record.boardSize)
    fun side(color: Char) = text(if (color == 'B') R.string.side_black else R.string.side_white)
    fun played(step: Int): String {
        val move = record.moves.getOrNull(step - 1) ?: return text(R.string.review_start)
        return side(move.color) + " " + if (move.pass) text(R.string.pass) else board.toGtpCoord(move.vertex)
    }
    fun best(step: Int) = points[step - 1]?.let(::reviewBestMove) ?: "—"
    fun label(d: MoveDiagnosis) = text(diagnosisLabelId(d))
    fun rates(d: MoveDiagnosis): String {
        val pct = percentFormat()
        fun rate(step: Int) = points.getValue(step).blackRate.let { pct.format(if (d.color == 'B') it else 1f - it) }
        return "${rate(d.step - 1)} → ${rate(d.step)}"
    }
    private fun percentFormat() = NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 }
    fun decimalFormat() = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2; isGroupingUsed = false }
    val sides = "BW".map { side(it) + if (it == record.player) " ★" else "" }
    private val byColor = diagnostics.groupBy { it.color }
    private fun row(label: String, value: (List<MoveDiagnosis>) -> String) = listOf(label) + "BW".map { value(byColor[it].orEmpty()) }
    val summary = buildList {
        val pct = percentFormat()
        val decimal = decimalFormat()
        add(row(text(R.string.report_samples)) { it.size.toString() })
        add(row(text(R.string.report_match_rate)) { group ->
            val known = group.filter { best(it.step) != "—" }
            if (known.isEmpty()) "—" else pct.format(known.count { it.match }.toDouble() / known.size)
        })
        add(row(text(R.string.report_avg_rate)) { group ->
            if (group.isEmpty()) "—" else pct.format(group.map { it.rateLoss }.average())
        })
        add(row(text(R.string.report_avg_points)) { group ->
            group.mapNotNull { it.pointLoss }.takeIf { it.isNotEmpty() }?.let { decimal.format(it.average()) } ?: "—"
        })
        for (level in 1..4) add(row(levels[level]) { group ->
            if (group.isEmpty()) "—" else group.count { it.severity == level }.toString()
        })
        add(row(text(R.string.report_good)) { group -> if (group.isEmpty()) "—" else group.count { it.good }.toString() })
    }
    val stages = phases.mapIndexed { index, phase ->
        row(phase) { group ->
            val sample = group.filter { it.phase == index }
            if (sample.isEmpty()) "—" else "${sample.count { it.severity >= 2 }} / ${sample.size}"
        }
    }

    fun markdown(): String = buildString {
        val pct = percentFormat()
        val decimal = decimalFormat()
        fun line(cells: List<String>) { appendLine(cells.joinToString(" | ", "| ", " | ") { markdownCell(it) }) }
        fun header(names: List<String>) {
            appendLine()
            line(names)
            appendLine(names.joinToString("|", "|", "|") { " --- " })
        }
        appendLine("# ${text(R.string.hub_report)} · ${markdownCell(record.title)}")
        appendLine()
        appendLine("- ${markdownCell(meta)}")
        appendLine("- ${markdownCell(progress)}")
        appendLine()
        if (diagnostics.isEmpty()) appendLine(text(R.string.review_missing)) else {
            header(listOf(text(R.string.hub_report)) + sides)
            summary.forEach(::line)
            header(listOf(text(R.string.report_phases)) + sides)
            stages.forEach(::line)
            appendLine()
            appendLine("> ${text(R.string.report_limits)}")
        }
        appendLine()
        appendLine(text(R.string.md_note))
        for ((title, moves) in sections) {
            if (moves.isEmpty()) continue
            appendLine("\n## ${text(title)} · ${moves.size}")
            header(listOf(R.string.md_move, R.string.md_played, R.string.md_best, R.string.review_history,
                R.string.report_rate, R.string.report_points, R.string.md_tags).map(text))
            for (d in moves) line(listOf(d.step.toString(), played(d.step), best(d.step), rates(d),
                pct.format(d.rateLoss), d.pointLoss?.let { decimal.format(it) } ?: "—",
                "${phases[d.phase]} · ${levels[d.severity]} · ${label(d)}"))
        }
        appendLine("\n## ${text(R.string.md_detail)}")
        header(listOf(R.string.md_move, R.string.md_played, R.string.md_best, R.string.review_black_rate,
            R.string.report_white, R.string.report_lead, R.string.md_visits).map(text))
        for (i in 0..record.moves.size) {
            val p = points[i]
            line(listOf(i.toString(), played(i), best(i), p?.let { pct.format(it.blackRate) } ?: "—",
                p?.let { pct.format(1f - it.blackRate) } ?: "—", p?.blackLead?.let { decimal.format(it) } ?: "—",
                p?.visits?.toString() ?: "—"))
        }
    }
}

// SGF titles can contain Markdown, HTML, pipes and line breaks.
private fun markdownCell(raw: String) = buildString {
    for (ch in raw) when (ch) {
        '\r', '\n', '\t' -> append(' ')
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '|', '\\', '*', '_', '`', '[', ']', '~' -> append('\\').append(ch)
        else -> if (!ch.isISOControl()) append(ch)
    }
}

internal fun reportFileName(title: String): String = title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "_")
    .trim(' ', '.').take(56).ifBlank { "KataGo" } + "-review.md"
