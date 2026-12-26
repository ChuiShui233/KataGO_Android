package com.chuishui.katago

/** Position 0 is the opening; position n follows move n (including passes). */
object WinrateHistory {
    data class Analysis(val blackWinrate: Float?, val pv: List<String>)
    data class RootEval(val blackWinrate: Float?, val scoreLead: Float?)

    private val candidate = Regex("""(?<!\S)info\s+move\s+""")
    private val token = Regex("""\S+""")
    private val vertex = Regex("""pass|[A-HJ-Z][1-9][0-9]?""", RegexOption.IGNORE_CASE)

    /** KataGo is configured with reportAnalysisWinratesAs = BLACK, regardless of turn. */
    fun parse(line: String): Analysis? {
        val start = candidate.find(line)?.range?.last ?: return null
        val fields = token.findAll(line, start + 1).map { it.value }
            .takeWhile { it != "info" && it != "rootInfo" }.iterator()
        if (!fields.hasNext() || !vertex.matches(fields.next())) return null
        var rate: Float? = null
        val pv = mutableListOf<String>()
        while (fields.hasNext()) {
            when (fields.next()) {
                "winrate" -> if (fields.hasNext()) {
                    rate = fields.next().toFloatOrNull()?.takeIf { it in 0f..1f }
                }
                "pv" -> {
                    while (fields.hasNext()) {
                        val move = fields.next()
                        if (!vertex.matches(move)) break
                        pv.add(move)
                    }
                    break
                }
            }
        }
        return Analysis(rate, pv)
    }

    /** Root values are the search's overall estimate for the position, in BLACK perspective. */
    fun parseRoot(line: String): RootEval? {
        val marker = line.indexOf("rootInfo")
        if (marker < 0 || (marker > 0 && !line[marker - 1].isWhitespace())) return null
        val fields = token.findAll(line, marker + 8).map { it.value }.iterator()
        var rate: Float? = null
        var lead: Float? = null
        while (fields.hasNext()) {
            when (fields.next()) {
                "winrate" -> if (fields.hasNext()) rate = fields.next().toFloatOrNull()?.takeIf { it in 0f..1f }
                "scoreLead" -> if (fields.hasNext()) lead = fields.next().toFloatOrNull()?.takeIf { it.isFinite() }
            }
        }
        return RootEval(rate, lead)
    }

    /** Pad missing positions with null, or discard the undone branch. */
    fun resize(history: List<Float?>, moveCount: Int): List<Float?> {
        require(moveCount >= 0)
        return List(moveCount + 1) { i -> history.getOrNull(i)?.takeIf { it in 0f..1f } }
    }

    /** Repeated search updates replace one sample without changing other positions. */
    fun record(history: List<Float?>, moveNumber: Int, blackWinrate: Float): List<Float?> {
        require(moveNumber >= 0)
        if (blackWinrate !in 0f..1f) return history
        return List(maxOf(history.size, moveNumber + 1)) { i ->
            if (i == moveNumber) blackWinrate else history.getOrNull(i)
        }
    }
}
