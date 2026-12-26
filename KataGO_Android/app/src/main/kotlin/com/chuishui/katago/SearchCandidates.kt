package com.chuishui.katago

data class SearchCandidate(
    val vertex: Int,
    val visits: Long,
    val probability: Float,
    val order: Int,
    /** Candidate winrate as reported by KataGo; with this app's BLACK reporting preference it is Black's winrate. */
    val winrate: Float? = null,
)

/** Parses one complete KataGo GTP analysis batch, without Android dependencies. */
object SearchCandidates {
    private const val COLUMNS = "ABCDEFGHJKLMNOPQRSTUVWXYZ"
    private val whitespace = Regex("\\s+")

    /**
     * Vertices use top-left-origin row-major indices, with -1 denoting pass.
     * The first valid entry for a vertex wins. Missing/invalid orders fall back
     * to the entry's position in the input; ties retain input order.
     */
    fun parse(line: String, boardSize: Int): List<SearchCandidate> {
        if (boardSize !in 1..COLUMNS.length || line.isBlank()) return emptyList()
        val tokens = line.trim().split(whitespace)
        val candidates = linkedMapOf<Int, SearchCandidate>()
        var index = 0
        var inputOrder = 0
        while (index < tokens.size) {
            if (tokens[index] == "rootInfo") break
            if (tokens[index] != "info") {
                index++
                continue
            }
            val start = ++index
            while (index < tokens.size && tokens[index] != "info" && tokens[index] != "rootInfo") {
                index++
            }
            val fallbackOrder = inputOrder++
            if (start + 1 >= index || tokens[start] != "move") continue
            val vertex = parseVertex(tokens[start + 1], boardSize) ?: continue
            var visits: Long? = null
            var order = fallbackOrder
            var winrate: Float? = null
            var field = start + 2
            while (field < index && tokens[field] != "pv") {
                when (tokens[field]) {
                    "visits" -> {
                        val value = tokens.getOrNull(field + 1)
                        visits = value?.takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' } }
                            ?.toLongOrNull()
                    }
                    "order" -> {
                        order = tokens.getOrNull(field + 1)?.toIntOrNull()
                            ?.takeIf { it >= 0 } ?: fallbackOrder
                    }
                    "winrate" -> {
                        val token = tokens.getOrNull(field + 1).orEmpty()
                        val raw = token.toFloatOrNull()
                        // kata-* commands report a fraction in [0,1]; lz-* report 10000ths as a bare integer.
                        val normalized = when {
                            raw == null || !raw.isFinite() -> null
                            raw in 0f..1f -> raw
                            raw > 1f && raw <= 10000f && token.all { it in '0'..'9' } -> raw / 10000f
                            else -> null
                        }
                        if (normalized != null) winrate = normalized
                    }
                }
                field++
            }
            val validVisits = visits ?: continue
            if (vertex !in candidates) {
                candidates[vertex] = SearchCandidate(vertex, validVisits, 0f, order, winrate)
            }
        }
        // Double accumulation avoids overflowing Long for large visit counts.
        val total = candidates.values.sumOf { it.visits.toDouble() }
        return candidates.values.sortedBy { it.order }.map {
            it.copy(probability = if (total > 0.0) (it.visits / total).toFloat() else 0f)
        }
    }

    private fun parseVertex(move: String, boardSize: Int): Int? {
        if (move.equals("pass", ignoreCase = true)) return -1
        if (move.length < 2) return null
        val column = COLUMNS.indexOf(move[0].uppercaseChar())
        if (column !in 0 until boardSize) return null
        val digits = move.substring(1)
        if (digits.any { it !in '0'..'9' }) return null
        val row = digits.toIntOrNull() ?: return null
        if (row !in 1..boardSize) return null
        return (boardSize - row) * boardSize + column
    }
}
