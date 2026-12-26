package com.chuishui.katago.ai.tools

import com.chuishui.katago.ai.model.AiToolDefinition
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.pow
import kotlin.math.round

/** One analysed candidate move parsed from a KataGo `info move ...` entry. */
data class KataGoCandidate(
    val move: String,
    val visits: Long? = null,
    val winrate: Float? = null,
    val scoreLead: Float? = null,
    val prior: Float? = null,
    val utility: Float? = null,
    val order: Int? = null,
    val pv: List<String> = emptyList(),
    internal val inputOrder: Int = 0,
)

/** Root evaluation plus candidate moves parsed from the latest `info` batch. */
data class KataGoParsedAnalysis(
    val rootWinrate: Float? = null,
    val rootScoreLead: Float? = null,
    val rootVisits: Long? = null,
    val rootUtility: Float? = null,
    val candidates: List<KataGoCandidate> = emptyList(),
)

/**
 * Parses the rich fields of KataGo's analysis output. Unlike [SearchCandidates]
 * this keeps per-candidate winrate / scoreLead / prior / utility / PV and the
 * trailing `rootInfo` evaluation. Pure Kotlin; safe to unit test on the JVM.
 */
object KataGoAnalysisParser {
    private const val COLUMNS = "ABCDEFGHJKLMNOPQRSTUVWXYZ"
    private val whitespace = Regex("\\s+")

    fun parse(line: String, boardSize: Int): KataGoParsedAnalysis? {
        if (line.isBlank()) return null
        val tokens = line.trim().split(whitespace)
        val candidates = mutableListOf<KataGoCandidate>()
        var rootWinrate: Float? = null
        var rootScoreLead: Float? = null
        var rootVisits: Long? = null
        var rootUtility: Float? = null
        var i = 0
        while (i < tokens.size) {
            when (tokens[i]) {
                "info" -> {
                    if (i + 1 < tokens.size && tokens[i + 1] == "move") {
                        val start = i + 2
                        var end = start
                        while (end < tokens.size && tokens[end] != "info" && tokens[end] != "rootInfo") end++
                        parseCandidate(tokens, start, end, boardSize, candidates.size)?.let(candidates::add)
                        i = end
                    } else {
                        i++
                    }
                }
                "rootInfo" -> {
                    var end = i + 1
                    while (end < tokens.size && tokens[end] != "info" && tokens[end] != "rootInfo") end++
                    var idx = i + 1
                    while (idx < end) {
                        val field = tokens[idx++]
                        if (idx >= end) break
                        val raw = tokens[idx]
                        when (field) {
                            "winrate" -> parseWinrate(raw)?.let { rootWinrate = it }
                            "scoreLead" -> parseFinite(raw)?.let { rootScoreLead = it }
                            "visits" -> parseVisits(raw)?.let { rootVisits = it }
                            "utility" -> parseFinite(raw)?.let { rootUtility = it }
                            "pv" -> {
                                while (idx < end && isMoveToken(tokens[idx], boardSize)) idx++
                                continue
                            }
                            else -> Unit
                        }
                        idx++
                    }
                    i = end
                }
                else -> i++
            }
        }
        val sorted = candidates.sortedBy { it.order ?: it.inputOrder }
        if (sorted.isEmpty() && rootWinrate == null && rootScoreLead == null &&
            rootVisits == null && rootUtility == null
        ) return null
        return KataGoParsedAnalysis(rootWinrate, rootScoreLead, rootVisits, rootUtility, sorted)
    }

    private fun parseCandidate(
        tokens: List<String>,
        start: Int,
        end: Int,
        boardSize: Int,
        inputOrder: Int,
    ): KataGoCandidate? {
        if (start >= end) return null
        val rawMove = tokens[start]
        if (!isMoveToken(rawMove, boardSize)) return null
        val move = canonicalMove(rawMove)
        var visits: Long? = null
        var winrate: Float? = null
        var scoreLead: Float? = null
        var prior: Float? = null
        var utility: Float? = null
        var order: Int? = null
        val pv = mutableListOf<String>()
        var idx = start + 1
        while (idx < end) {
            val field = tokens[idx++]
            when (field) {
                "pv" -> {
                    while (idx < end && isMoveToken(tokens[idx], boardSize)) {
                        pv += canonicalMove(tokens[idx])
                        idx++
                    }
                    continue
                }
            }
            if (idx >= end) break
            val raw = tokens[idx]
            when (field) {
                "visits" -> parseVisits(raw)?.let { visits = it }
                "winrate" -> parseWinrate(raw)?.let { winrate = it }
                "scoreLead" -> parseFinite(raw)?.let { scoreLead = it }
                "prior" -> parseFinite(raw)?.let { prior = it }
                "utility" -> parseFinite(raw)?.let { utility = it }
                "order" -> raw.toIntOrNull()?.takeIf { it >= 0 }?.let { order = it }
                else -> Unit
            }
            idx++
        }
        return KataGoCandidate(move, visits, winrate, scoreLead, prior, utility, order, pv, inputOrder)
    }

    private fun parseWinrate(raw: String): Float? =
        parseFinite(raw)?.takeIf { it in 0f..1f }

    private fun parseFinite(raw: String): Float? =
        raw.toFloatOrNull()?.takeIf { it.isFinite() }

    private fun parseVisits(raw: String): Long? =
        raw.takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' } }?.toLongOrNull()

    private fun canonicalMove(raw: String): String =
        if (raw.equals("pass", ignoreCase = true)) "pass" else raw.uppercase()

    private fun isMoveToken(token: String, boardSize: Int): Boolean {
        if (token.equals("pass", ignoreCase = true)) return true
        if (boardSize !in 1..COLUMNS.length || token.length < 2) return false
        val column = COLUMNS.indexOf(token[0].uppercaseChar())
        if (column !in 0 until boardSize) return false
        val digits = token.substring(1)
        if (digits.any { it !in '0'..'9' }) return false
        val row = digits.toIntOrNull() ?: return false
        return row in 1..boardSize
    }
}

/** Snapshot of live game + engine-analysis data captured when a tool is invoked. */
data class KataGoToolSnapshot(
    val boardSize: Int,
    val moveNumber: Int,
    val sideToMove: Char,
    val humanColor: Char,
    val komi: Float,
    val capturedBlack: Int,
    val capturedWhite: Int,
    val boardText: String,
    val moves: List<KataGoMoveRecord>,
    val latestInfoLine: String,
    /** Board move count for which [latestInfoLine] was produced; -1 when none. */
    val analysisMoveNumber: Int,
    val winrateBlack: Float? = null,
    val scoreLeadBlack: Float? = null,
)

data class KataGoMoveRecord(
    val number: Int,
    val color: Char,
    val coord: String,
    val winrateBlack: Float? = null,
)

/**
 * Builds the local tool box. [snapshot] is evaluated inside every call so the
 * model sees the newest KataGo analysis even during a multi-round tool loop.
 */
fun buildKataGoTools(snapshot: () -> KataGoToolSnapshot): List<AiTool> = listOf(
    katagoAnalysisTool(snapshot),
    katagoCandidatesTool(snapshot),
    katagoPvTool(snapshot),
    boardStateTool(snapshot),
    gameInfoTool(snapshot),
    moveHistoryTool(snapshot),
)

private fun katagoAnalysisTool(snapshot: () -> KataGoToolSnapshot) = object : AiTool {
    override val definition = AiToolDefinition(
        name = "get_katago_analysis",
        description = "获取当前局面最新的 KataGo 总体分析：黑方胜率、目差、总访问量、最佳着手及其变化图。" +
            "凡涉及当前胜率、形势判断、谁领先、推荐落点或复盘评价，必须先调用此工具，不要自行估算。" +
            "返回 available=false 表示引擎尚未给出当前局面的新分析，应如实告知用户稍后再问。",
        parameters = objectSchema(),
    )

    override suspend fun execute(arguments: JSONObject): String {
        val snap = snapshot()
        val parsed = freshAnalysis(snap)
        val rootWin = parsed?.rootWinrate ?: snap.winrateBlack.takeIf { freshAnalysis(snap) != null }
        val lead = parsed?.rootScoreLead ?: snap.scoreLeadBlack.takeIf { parsed != null }
        if (parsed == null && rootWin == null && lead == null) {
            return unavailable(snap, "KataGo 尚未分析完当前局面，暂时没有最新数据。")
        }
        val best = parsed?.candidates?.firstOrNull()
        val analysis = JSONObject()
        putDouble(analysis, "rootWinrateBlack", rootWin?.toDouble())
        putDouble(analysis, "rootWinrateBlackPct", rootWin?.let { it * 100.0 })
        putDouble(analysis, "rootWinrateWhitePct", rootWin?.let { (1f - it) * 100.0 })
        putDouble(analysis, "rootScoreLeadBlack", lead?.toDouble())
        parsed?.rootVisits?.let { analysis.put("rootVisits", it) }
        putDouble(analysis, "rootUtilityBlack", parsed?.rootUtility?.toDouble())
        best?.let {
            analysis.put("bestMove", it.move)
            analysis.put("bestMovePv", jsonArray(it.pv))
        }
        analysis.put("candidateCount", parsed?.candidates?.size ?: 0)
        return JSONObject()
            .put("available", true)
            .put("position", positionJson(snap))
            .put("analysis", analysis)
            .put("note", "胜率与目差均以黑方为参照；rootInfo 为根节点估计，candidates 为引擎给出的候选着。")
            .toString()
    }
}

private fun katagoCandidatesTool(snapshot: () -> KataGoToolSnapshot) = object : AiTool {
    override val definition = AiToolDefinition(
        name = "get_katago_candidates",
        description = "获取当前局面 KataGo 搜索出的候选落点排行：每个点的访问量/占比、黑方胜率、目差、先验、utility 与变化图。" +
            "适合回答“有哪些好点/备选着法/各点胜率多少”等问题。",
        parameters = objectSchema(
            "limit" to JSONObject()
                .put("type", "integer")
                .put("description", "返回前多少个候选点，1-10，默认 5。"),
        ),
    )

    override suspend fun execute(arguments: JSONObject): String {
        val snap = snapshot()
        val candidates = freshAnalysis(snap)?.candidates.orEmpty()
        if (candidates.isEmpty()) {
            return unavailable(snap, "KataGo 当前没有可用的候选点数据，请稍后再试。")
        }
        val limit = arguments.optInt("limit", 5).coerceIn(1, 10)
        val total = candidates.sumOf { it.visits ?: 0L }.toDouble()
        val array = JSONArray()
        candidates.take(limit).forEachIndexed { index, c ->
            val obj = JSONObject()
                .put("rank", index + 1)
                .put("move", c.move)
            c.visits?.let { visits ->
                obj.put("visits", visits)
                if (total > 0.0) putDouble(obj, "visitSharePct", visits / total * 100.0)
            }
            putDouble(obj, "winrateBlackPct", c.winrate?.let { it * 100.0 })
            putDouble(obj, "winrateWhitePct", c.winrate?.let { (1f - it) * 100.0 })
            putDouble(obj, "scoreLeadBlack", c.scoreLead?.toDouble())
            putDouble(obj, "prior", c.prior?.toDouble())
            putDouble(obj, "utilityBlack", c.utility?.toDouble())
            c.order?.let { obj.put("order", it) }
            if (c.pv.isNotEmpty()) obj.put("pv", jsonArray(c.pv))
            array.put(obj)
        }
        return JSONObject()
            .put("available", true)
            .put("position", positionJson(snap))
            .put("candidates", array)
            .toString()
    }
}

private fun katagoPvTool(snapshot: () -> KataGoToolSnapshot) = object : AiTool {
    override val definition = AiToolDefinition(
        name = "get_katago_pv",
        description = "获取指定候选着（按排名或坐标）的 KataGo 主变化图 PV，即双方最佳应对的后续落子顺序。" +
            "适合解释“接下来怎么走/后续变化/为什么这手好”。",
        parameters = objectSchema(
            "rank" to JSONObject()
                .put("type", "integer")
                .put("description", "候选排名（从 1 开始，默认 1 即首选）。"),
            "move" to JSONObject()
                .put("type", "string")
                .put("description", "可选坐标（如 Q16 或 pass）；提供时优先按坐标查找，忽略 rank。"),
        ),
    )

    override suspend fun execute(arguments: JSONObject): String {
        val snap = snapshot()
        val candidates = freshAnalysis(snap)?.candidates.orEmpty()
        if (candidates.isEmpty()) {
            return unavailable(snap, "KataGo 当前没有可用的变化图数据，请稍后再试。")
        }
        val requestedMove = arguments.optString("move", "").trim()
        val candidate = if (requestedMove.isNotEmpty()) {
            val target = if (requestedMove.equals("pass", ignoreCase = true)) "pass" else requestedMove.uppercase()
            candidates.firstOrNull { it.move == target }
        } else {
            val rank = arguments.optInt("rank", 1).coerceIn(1, 10)
            candidates.getOrNull(rank - 1)
        }
        if (candidate == null) {
            return JSONObject()
                .put("available", false)
                .put("reason", "未找到该候选着；请先调用 get_katago_candidates 查看可用的点和排名。")
                .put("position", positionJson(snap))
                .toString()
        }
        val obj = JSONObject()
            .put("available", true)
            .put("position", positionJson(snap))
            .put("move", candidate.move)
            .put("pv", jsonArray(candidate.pv))
        putDouble(obj, "winrateBlackPct", candidate.winrate?.let { it * 100.0 })
        putDouble(obj, "scoreLeadBlack", candidate.scoreLead?.toDouble())
        if (candidate.pv.isEmpty()) {
            obj.put("note", "KataGo 该批输出未包含此候选着的变化图。")
        }
        return obj.toString()
    }
}

private fun boardStateTool(snapshot: () -> KataGoToolSnapshot) = object : AiTool {
    override val definition = AiToolDefinition(
        name = "get_board_state",
        description = "获取当前完整棋盘状态：逐行棋子布局（X=黑，O=白，. =空）以及全部落子记录。" +
            "需要查看具体棋子位置、气、联络或局部形状时调用。",
        parameters = objectSchema(),
    )

    override suspend fun execute(arguments: JSONObject): String {
        val snap = snapshot()
        return JSONObject()
            .put("boardSize", snap.boardSize)
            .put("sideToMove", snap.sideToMove.toString())
            .put("boardText", snap.boardText)
            .toString()
    }
}

private fun gameInfoTool(snapshot: () -> KataGoToolSnapshot) = object : AiTool {
    override val definition = AiToolDefinition(
        name = "get_game_info",
        description = "获取当前对局基本信息：棋盘路数、手数、轮到谁走、玩家执子、贴目、双方提子数，以及 KataGo 最新分析对应的手数。",
        parameters = objectSchema(),
    )

    override suspend fun execute(arguments: JSONObject): String {
        val snap = snapshot()
        val fresh = freshAnalysis(snap) != null
        return JSONObject()
            .put("boardSize", snap.boardSize)
            .put("moveNumber", snap.moveNumber)
            .put("sideToMove", snap.sideToMove.toString())
            .put("humanColor", snap.humanColor.toString())
            .put("komi", snap.komi.toDouble())
            .put("capturedBlack", snap.capturedBlack)
            .put("capturedWhite", snap.capturedWhite)
            .put("katagoAnalysisMoveNumber", snap.analysisMoveNumber)
            .put("katagoAnalysisFresh", fresh)
            .toString()
    }
}

private fun moveHistoryTool(snapshot: () -> KataGoToolSnapshot) = object : AiTool {
    override val definition = AiToolDefinition(
        name = "get_move_history",
        description = "获取已下棋谱列表及每一步之后记录到的黑方胜率（若有）。适合回顾布局顺序、某手前后的胜率变化。",
        parameters = objectSchema(
            "last" to JSONObject()
                .put("type", "integer")
                .put("description", "只返回最近 N 手，1-100，默认 30。"),
        ),
    )

    override suspend fun execute(arguments: JSONObject): String {
        val snap = snapshot()
        val last = arguments.optInt("last", 30).coerceIn(1, 100)
        val array = JSONArray()
        snap.moves.takeLast(last).forEach { m ->
            val obj = JSONObject()
                .put("number", m.number)
                .put("color", m.color.toString())
                .put("coord", m.coord)
            putDouble(obj, "winrateBlackPct", m.winrateBlack?.let { it * 100.0 })
            array.put(obj)
        }
        return JSONObject()
            .put("totalMoves", snap.moves.size)
            .put("returnedMoves", array.length())
            .put("moves", array)
            .toString()
    }
}

private fun freshAnalysis(snap: KataGoToolSnapshot): KataGoParsedAnalysis? {
    if (snap.analysisMoveNumber != snap.moveNumber || snap.latestInfoLine.isBlank()) return null
    return KataGoAnalysisParser.parse(snap.latestInfoLine, snap.boardSize)
}

private fun unavailable(snap: KataGoToolSnapshot, reason: String): String =
    JSONObject()
        .put("available", false)
        .put("reason", reason)
        .put("position", positionJson(snap))
        .toString()

private fun positionJson(snap: KataGoToolSnapshot): JSONObject = JSONObject()
    .put("boardSize", snap.boardSize)
    .put("moveNumber", snap.moveNumber)
    .put("sideToMove", snap.sideToMove.toString())
    .put("humanColor", snap.humanColor.toString())
    .put("katagoAnalysisFresh", snap.analysisMoveNumber == snap.moveNumber && snap.latestInfoLine.isNotBlank())

private fun objectSchema(vararg properties: Pair<String, JSONObject>): JSONObject {
    val props = JSONObject()
    properties.forEach { (name, schema) -> props.put(name, schema) }
    return JSONObject().put("type", "object").put("properties", props)
}

private fun jsonArray(values: List<String>): JSONArray =
    JSONArray().also { arr -> values.forEach { arr.put(it) } }

private fun putDouble(obj: JSONObject, key: String, value: Double?) {
    if (value == null || !value.isFinite()) return
    val factor = 10.0.pow(4)
    obj.put(key, round(value * factor) / factor)
}
