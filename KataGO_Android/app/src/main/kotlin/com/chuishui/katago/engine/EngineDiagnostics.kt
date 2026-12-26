package com.chuishui.katago.engine

/** Shared by the GTP writer, both pipe readers and the UI. No I/O or observer callbacks. */
internal class EngineDiagnostics(private val millis: () -> Long = { System.nanoTime() / 1_000_000 }) {
    data class Entry(val sequence: Long, val elapsedMs: Long, val text: String)
    data class Search(val active: Boolean, val elapsedMs: Long, val visits: Long?, val visitsPerSecond: Double?)

    private val epoch = millis()
    private val entries = ArrayDeque<Entry>()
    private var sequence = 0L
    private var lastInfoMs: Long? = null
    private var searchId: Int? = null
    private var startMs = 0L
    private var endMs: Long? = null
    private var firstSampleMs = 0L
    private var firstVisits = 0L
    private var sampleMs = 0L
    private var visits: Long? = null

    @Synchronized fun log(source: String, line: String): String {
        val safe = sanitize(line)
        if (entries.size == 300) entries.removeFirst()
        entries.addLast(Entry(++sequence, millis() - epoch, "$source $safe"))
        return safe
    }

    @Synchronized fun snapshot(limit: Int = 300): List<Entry> = entries.takeLast(limit)

    @Synchronized fun issued(id: Int, command: String) {
        log("→", "$id $command")
        if (command.substringBefore(' ') !in SEARCH_COMMANDS) return
        searchId = id
        startMs = millis()
        endMs = null
        visits = null
    }

    @Synchronized fun info(id: Int?, line: String) {
        val now = millis()
        val previous = lastInfoMs
        if (previous == null || now - previous >= 500) {
            lastInfoMs = now
            log("←", line)
        }
        if (id == null || id != searchId || endMs != null) return
        // The bundled engine prints this field near the end of each batch. Avoid
        // splitting the full PV/candidate list and counting reused visits as work.
        val index = line.lastIndexOf(ROOT)
        if (index < 0) return
        val from = index + ROOT.length
        val to = line.indexOf(' ', from).let { if (it < 0) line.length else it }
        if (to - from !in 1..19) return
        val count = line.substring(from, to).toLongOrNull()?.takeIf { it >= 0 } ?: return
        val previousVisits = visits
        if (previousVisits == null || count < previousVisits) {
            firstSampleMs = now
            firstVisits = count
        }
        sampleMs = now
        visits = count
    }

    @Synchronized fun finished(id: Int? = searchId) {
        if (id != null && id == searchId && endMs == null) endMs = millis()
    }

    @Synchronized fun search(): Search? {
        if (searchId == null) return null
        val span = sampleMs - firstSampleMs
        val rate = visits?.takeIf { span > 0 }?.let { (it - firstVisits) * 1000.0 / span }
        return Search(endMs == null, (endMs ?: millis()) - startMs, visits, rate)
    }

    companion object {
        private val SEARCH_COMMANDS = setOf("kata-genmove_analyze", "kata-search_analyze_cancellable")
        private const val ROOT = " rootInfo visits "
        private val privateData = Regex(
            """(?i)(?:\b[\w+.-]+://|[a-z]:\\|/\S|\\\\|\b(?:token|password|authorization|secret|api[_-]?key)\b|\b\S+@\S+)""",
        )
        private val controls = Regex("[\\p{Cntrl}]")

        // Redact through end of line so paths with spaces do not leak their tail.
        fun sanitize(line: String): String {
            val text = controls.replace(line.take(320), " ")
            val match = privateData.find(text)
            return if (match != null) text.take(match.range.first) + "[…]"
            else if (line.length > text.length) "$text…" else text
        }
    }
}
