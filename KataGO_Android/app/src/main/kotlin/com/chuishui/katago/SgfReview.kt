package com.chuishui.katago

import com.chuishui.katago.go.BoardState
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

private typealias SgfNode = Map<String, List<String>>

private fun SgfNode.singleValue(key: String): String? = get(key)?.let {
    require(it.size == 1) { "Multiple SGF $key values" }
    it.single().trim()
}

/** Import the first game, keeping complete paths in SGF order. Never mutate the live board during import. */
internal fun parseReviewSgf(bytes: ByteArray): ReviewRecord {
    require(bytes.size in 1..2 * 1024 * 1024) { "Invalid SGF size" }
    val source = decodeSgf(bytes)
    val root = SgfReader(source).root()
    require(root.singleValue("GM")?.let { it == "1" } != false) { "Not a Go game" }
    val size = (root.singleValue("SZ") ?: "19").toIntOrNull()
    require(size != null && size in listOf(9, 13, 19)) { "Unsupported SGF board size" }
    val board = BoardState(size)
    val handicap = (root.singleValue("HA") ?: "0").toIntOrNull()
    require(handicap != null && handicap in 0..size * size) { "Invalid handicap" }
    val komi = root.singleValue("KM")?.let {
        // Same range and granularity as KataGo's GTP komi command.
        val value = it.toDoubleOrNull()
        require(value != null && value in -400.0..400.0 && value % 0.5 == 0.0) { "Invalid komi" }
        value
    }
    var initialPlayer: Char? = null
    val setup = linkedMapOf<Int, BoardState.Move>()
    val lines = mutableListOf<List<BoardState.Move>>()
    var expanded = 0
    SgfReader(source).game(board, leaf = {
        expanded += board.moves.size
        require(lines.size < MAX_LINES && expanded <= MAX_EXPANDED_MOVES) { "Too many SGF variations" }
        lines += board.moves.toList()
    }) { node, depth ->
        val black = node.singleValue("B")
        val white = node.singleValue("W")
        require(black == null || white == null) { "Two moves in one SGF node" }
        val move = black ?: white
        if (node.keys.any { it == "AB" || it == "AW" || it == "AE" || it == "PL" }) {
            require(depth == 1 && board.moves.isEmpty() && move == null) { "Unsupported mid-game setup" }
            node.singleValue("PL")?.let {
                require(it == "B" || it == "W") { "Invalid PL" }
                initialPlayer = it.single()
            }
            // Setup is simultaneous: it neither captures stones nor consumes a turn.
            val changed = mutableSetOf<Int>()
            for (key in listOf("AB", "AW", "AE")) {
                for (points in node[key].orEmpty()) {
                    val start = vertex(points.substringBefore(':'), size)
                    val end = vertex(points.substringAfter(':'), size)
                    require(start % size <= end % size && start / size <= end / size)
                    for (y in start / size..end / size) for (x in start % size..end % size) {
                        val point = y * size + x
                        require(changed.add(point)) { "Conflicting setup points" }
                        if (key == "AE") setup.remove(point)
                        else setup[point] = BoardState.Move(point, key[1])
                        board.grid[point] = setup[point]?.color ?: ' '
                    }
                }
            }
        }
        if (move != null) {
            require(board.moves.size < 2000) { "Too many SGF moves" }
            val point = if (move.isEmpty() || move == "tt") -1 else vertex(move, size)
            require(board.play(point, if (black != null) 'B' else 'W', pass = point == -1)) {
                "Illegal SGF move ${board.moves.size + 1}"
            }
        }
    }
    require(handicap < 2 || setup.values.count { it.color == 'B' } == handicap) {
        "Handicap requires matching AB points"
    }
    val main = lines.first()
    require(main.isNotEmpty() || setup.isNotEmpty()) { "Empty SGF game" }
    fun text(key: String) = root.singleValue(key)?.takeIf { it.isNotBlank() }
        ?.take(160)?.replace(Regex("\\s+"), " ")
    val players = listOfNotNull(text("PB"), text("PW")).joinToString(" vs ")
    return ReviewRecord(
        title = text("GN") ?: players.ifEmpty { "SGF" },
        boardSize = size,
        moves = main,
        branches = lines.drop(1),
        setup = setup.values.toList(),
        komi = komi,
        rules = text("RU")?.let(::kataGoRules),
        result = text("RE"),
        nextPlayer = initialPlayer ?: main.firstOrNull()?.color
            ?: if (handicap >= 2) 'W' else 'B',
    )
}

private fun vertex(point: String, size: Int): Int {
    require(point.length == 2 && point.all { it - 'a' in 0 until size }) { "Invalid SGF point" }
    return (point[1] - 'a') * size + (point[0] - 'a')
}

// RU is arbitrary text, never pass it through to a GTP command.
private fun kataGoRules(value: String): String? = when (
    value.lowercase().replace(Regex("[ _-]"), "").removeSuffix("rules")
) {
    "chinese", "china", "cn", "中国规则", "中國規則" -> "chinese"
    "chineseogs", "chinesekgs" -> "chinese-ogs"
    "japanese", "japan", "jp", "日本规则", "日本規則" -> "japanese"
    "korean", "korea", "kr" -> "korean"
    "aga", "bga", "french" -> "aga"
    "agabutton" -> "aga-button"
    "nz", "newzealand" -> "nz"
    "tromptaylor" -> "tromp-taylor"
    "ancientarea", "stonescoring" -> "ancient-area"
    "ancientterritory" -> "ancient-territory"
    else -> null
}

private fun decodeSgf(bytes: ByteArray): String {
    // Read CA as a root property, not a regex hit inside a comment. Decode before
    // tokenizing for real: a multibyte character can contain a backslash byte.
    val probe = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
    val declared = SgfReader(probe).root(charsetOnly = true).singleValue("CA")
    fun decode(charset: Charset) = charset.newDecoder().decode(ByteBuffer.wrap(bytes))
        .toString().removePrefix("\uFEFF")
    try {
        if (declared != null) return decode(Charset.forName(declared))
        return if ('\uFFFD' !in probe) probe else try {
            decode(Charsets.UTF_8)
        } catch (_: CharacterCodingException) {
            decode(Charset.forName("GB18030"))
        }
    } catch (e: CharacterCodingException) {
        throw IllegalArgumentException("Invalid SGF encoding", e)
    }
}

private const val MAX_LINES = 128
private const val MAX_EXPANDED_MOVES = 40000

/** Traverse depth-first; restore the parent board before reading the next sibling. */
private class SgfReader(private val source: String) {
    private var pos = 0

    fun root(charsetOnly: Boolean = false): SgfNode {
        require(take('(') && take(';')) { "Missing SGF root" }
        return node(charsetOnly)
    }

    fun game(board: BoardState, leaf: () -> Unit, visit: (SgfNode, Int) -> Unit) {
        var nodes = 0
        fun tree(depth: Int, keep: Boolean) {
            require(depth <= 64 && take(';')) { "Invalid or deeply nested SGF tree" }
            val start = board.moves.size
            do {
                require(++nodes <= 20000) { "Too many SGF nodes" }
                val properties = node()
                if (keep) visit(properties, depth)
            } while (take(';'))
            if (take('(')) {
                do { tree(depth + 1, keep) } while (take('('))
            } else if (keep) leaf()
            require(take(')')) { "Unclosed SGF tree" }
            while (board.moves.size > start) board.popLast()
        }
        require(take('('))
        tree(1, true)
        while (take('(')) tree(1, false)
        require(pos == source.length) { "Trailing SGF data" }
    }

    private fun take(token: Char): Boolean {
        while (pos < source.length && source[pos].isWhitespace()) pos++
        if (source.getOrNull(pos) != token) return false
        pos++
        return true
    }

    private fun node(charsetOnly: Boolean = false): SgfNode {
        val properties = mutableMapOf<String, List<String>>()
        while (true) {
            while (pos < source.length && source[pos].isWhitespace()) pos++
            val start = pos
            while (pos < source.length && source[pos] in 'A'..'Z') pos++
            if (start == pos) return properties
            val key = source.substring(start, pos)
            require(properties.size < 256 && key !in properties && take('[')) { "Invalid SGF property" }
            val values = mutableListOf<String>()
            do {
                require(values.size < 4096) { "Too many SGF values" }
                values.add(value())
            } while (take('['))
            properties[key] = values
            if (charsetOnly && key == "CA") return properties
        }
    }

    private fun value(): String = buildString {
        while (pos < source.length) {
            when (val ch = source[pos++]) {
                ']' -> return@buildString
                '\\' -> {
                    require(pos < source.length)
                    val escaped = source[pos++]
                    if (escaped == '\r' || escaped == '\n') {
                        val pair = if (escaped == '\r') '\n' else '\r'
                        if (source.getOrNull(pos) == pair) pos++
                    } else append(escaped)
                }
                else -> append(ch)
            }
        }
        throw IllegalArgumentException("Unclosed SGF value")
    }
}

/** UTF-8 FF[4]. Only record metadata, setup and actual played moves are exported. */
internal fun exportReviewSgf(record: ReviewRecord): String = buildString {
    val size = record.boardSize
    require(size in listOf(9, 13, 19))
    fun value(text: String) {
        append('[').append(text.replace("\\", "\\\\").replace("]", "\\]")).append(']')
    }
    fun point(move: BoardState.Move) {
        require(move.color in "BW")
        if (move.pass) value("") else {
            require(move.vertex in 0 until size * size)
            value("${'a' + move.vertex % size}${'a' + move.vertex / size}")
        }
    }
    append("(;GM[1]FF[4]CA[UTF-8]SZ[$size]GN")
    value(record.title)
    record.komi?.let { append("KM[$it]") }
    record.rules?.let { append("RU"); value(it) }
    record.result?.let { append("RE"); value(it) }
    record.nextPlayer?.let { require(it in "BW"); append("PL[$it]") }
    for ((color, stones) in record.setup.groupBy { it.color }) {
        if (color == 'B' && stones.size > 1 && stones.size == record.setup.size) append("HA[${stones.size}]")
        append('A').append(color)
        for (stone in stones) { require(!stone.pass); point(stone) }
    }
    val lines = listOf(record.moves) + record.branches
    require(lines.size <= MAX_LINES && lines.all { it.size <= 2000 } && lines.sumOf { it.size } <= MAX_EXPANDED_MOVES)
    // Iterate the trunk rather than recursing once per move. An empty node represents a
    // terminal line which is itself a prefix of another line.
    fun emit(group: List<List<BoardState.Move>>, start: Int, depth: Int) {
        require(depth <= 64)
        var i = start
        while (true) {
            val first = group.first().getOrNull(i)
            if (first != null && group.all { it.getOrNull(i) == first }) {
                append(';').append(first.color)
                point(first)
                i++
                continue
            }
            if (group.size == 1) {
                if (i == start && depth > 1) append(';')
                return
            }
            var begin = 0
            while (begin < group.size) {
                val move = group[begin].getOrNull(i)
                var end = begin + 1
                while (move != null && end < group.size && group[end].getOrNull(i) == move) end++
                append('(')
                emit(group.subList(begin, end), i, depth + 1)
                append(')')
                begin = end
            }
            return
        }
    }
    emit(lines, 0, 1)
    append(')')
}
