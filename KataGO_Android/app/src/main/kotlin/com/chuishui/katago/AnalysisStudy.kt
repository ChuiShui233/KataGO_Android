package com.chuishui.katago

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure helpers for KataGo's GTP `focus <moves> <probability>` option.
 *
 * A focused playout is an extra, weightless visit to the selected child: it
 * does not count toward the root's visits or the normal visit/playout budget,
 * but it still takes real thinking time and obeys the max-time limit.
 */
object FocusStudy {
    /** Balanced default: most extra playouts deepen the chosen move while normal root search still progresses. */
    const val DEFAULT_PROBABILITY = 0.75f

    /** Range offered by the setup dialog. GTP itself accepts 0..1 (effective focus is capped at 0.99). */
    const val MIN_UI_PROBABILITY = 0.5f
    const val MAX_UI_PROBABILITY = 0.9f

    private const val COLUMNS = "ABCDEFGHJKLMNOPQRSTUVWXYZ"

    /** Keeps probabilities finite, in a safe non-zero range and rounded to whole percent for display/GTP. */
    fun normalizeProbability(value: Float): Float {
        if (!value.isFinite()) return DEFAULT_PROBABILITY
        val clamped = value.coerceIn(0.1f, 0.99f)
        return (clamped * 100f).roundToInt() / 100f
    }

    /**
     * Builds the GTP clause for one empty-point candidate, or null when no legal
     * on-board vertex is selected. Vertices are top-left-origin row-major, matching
     * [SearchCandidate.vertex]; pass (-1) is intentionally not a focus target here.
     */
    fun gtpClause(vertex: Int?, boardSize: Int, probability: Float = DEFAULT_PROBABILITY): String? {
        if (vertex == null || boardSize !in 1..COLUMNS.length) return null
        if (vertex !in 0 until boardSize * boardSize) return null
        val col = vertex % boardSize
        val rowFromTop = vertex / boardSize
        val coordinate = COLUMNS[col].toString() + (boardSize - rowFromTop)
        val p = normalizeProbability(probability)
        return "focus $coordinate ${String.format(Locale.ROOT, "%.2f", p)}"
    }

    fun formatVisits(visits: Long): String = String.format(Locale.ROOT, "%,d", visits)

    /** Candidate winrate is reported from Black's perspective because the app configures reportAnalysisWinratesAs = BLACK. */
    fun formatWinrate(winrate: Float?): String? {
        val value = winrate?.takeIf { it.isFinite() && it in 0f..1f } ?: return null
        return String.format(Locale.ROOT, "%.1f%%", value * 100f)
    }
}

/**
 * Experimental KataGo teaching/analysis model backed by `visitCapContempt`.
 *
 * With only `visitCapContempt` set, KataGo models the opponent of the side doing
 * the search as searching with that many visits per position (see upstream
 * gtp_example.cfg). It affects both play and reported analysis values.
 */
object OpponentVisitCap {
    const val PREF_KEY = "visit_cap_contempt"
    const val DISABLED = 0
    const val MIN_ENABLED = 2
    const val SLIDER_MAX = 128
    const val MAX_VALUE = 1024

    /** Normalizes user input/persisted values to the values accepted by KataGo: 0 (off) or 2..MAX_VALUE. */
    fun normalize(value: Int): Int {
        if (value < MIN_ENABLED) return DISABLED
        return value.coerceAtMost(MAX_VALUE)
    }

    /**
     * Extra GTP config lines for the selected cap. Upstream recommends turning
     * off noise pruning and the value-weight exponent so those heuristics do not
     * keep improving the modeled opponent beyond its capped visits.
     */
    fun configOverrides(value: Int): List<String> {
        val cap = normalize(value)
        if (cap == DISABLED) return emptyList()
        return listOf(
            "visitCapContempt = $cap",
            "useNoisePruning = false",
            "valueWeightExponent = 0",
        )
    }

    /** Upstream warns that the cap must be sufficiently larger than the number of search threads. */
    fun isTooCloseToThreads(value: Int, searchThreads: Int): Boolean {
        val cap = normalize(value)
        return cap != DISABLED && searchThreads > 0 && cap <= searchThreads * 2
    }
}
