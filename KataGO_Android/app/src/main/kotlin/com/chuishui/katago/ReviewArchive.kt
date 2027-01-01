package com.chuishui.katago

import android.content.Context
import android.os.Environment
import com.chuishui.katago.go.BoardState
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

private fun ReviewRecord.normalized() = copy(
    komi = komi ?: if (boardSize <= 13) 7.0 else 7.5,
    rules = rules?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: "chinese",
    nextPlayer = nextPlayer ?: moves.firstOrNull()?.color ?: if (setup.count { it.color == 'B' } >= 2) 'W' else 'B',
)

/** Key for the position history, not for the file, title, annotations or search budget. */
internal fun reviewId(record: ReviewRecord): String {
    val r = record.normalized()
    val canonical = buildString {
        fun stone(m: BoardState.Move) { append(m.color).append(if (m.pass) -1 else m.vertex).append(';') }
        append(r.boardSize).append('|').append(r.rules).append('|').append(r.komi).append('|').append(r.nextPlayer).append('|')
        r.setup.sortedBy { it.vertex }.forEach(::stone)
        append('|')
        r.moves.forEach(::stone)
    }
    val hash = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray())
    return buildString(64) {
        for (byte in hash) {
            append(((byte.toInt() shr 4) and 15).digitToChar(16).lowercaseChar())
            append((byte.toInt() and 15).digitToChar(16).lowercaseChar())
        }
    }
}

private fun archiveKey(record: ReviewRecord): String {
    val instance = record.instanceId ?: return reviewId(record)
    require(instance.matches(Regex("[a-zA-Z0-9_-]{1,100}")))
    return reviewId(record) + "-" + instance
}

internal data class ReviewArchiveEntry(
    val record: ReviewRecord,
    val created: Long,
    val favorite: Boolean = false,
    val id: String = archiveKey(record),
)

/** All methods do file I/O and must be invoked away from the UI thread. */
internal class ReviewArchive(private val directory: File) {
    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : this(
        File(Environment.getExternalStorageDirectory(), "Download/KataGO-AOS/reviews")
    )

    private companion object {
        val lock = Any()
        val filePattern = Regex("[0-9a-f]{64}(?:-[a-zA-Z0-9_-]{1,100})?\\.json")
    }

    private fun ensureDirectory() {
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) throw IOException("Cannot create $directory")
    }

    private fun read(file: File): ReviewArchiveEntry {
        require(file.length() in 1L..4_194_304L)
        val json = JSONObject(file.readText())
        val game = parseReviewSgf(json.getString("sgf").toByteArray())
        val rates = json.optJSONArray("blackWinrates")
        val player = json.optString("player").singleOrNull()?.takeIf { it in "BW" }
        val record = game.copy(
            player = player,
            instanceId = json.optString("instanceId").takeIf { it.isNotBlank() },
            blackWinrates = if (rates == null) emptyList() else List(minOf(rates.length(), game.moves.size + 1)) {
                (rates.opt(it) as? Number)?.toFloat()?.takeIf { rate -> rate in 0f..1f }
            },
        )
        val entry = ReviewArchiveEntry(record, json.getLong("created"), json.optBoolean("favorite"))
        require(entry.id == file.nameWithoutExtension) { "Mismatched record: ${file.name}" }
        return entry
    }

    private fun write(entry: ReviewArchiveEntry) {
        val game = entry.record
        val sgf = exportReviewSgf(game)
        // Verify setup, moves and rule mapping before replacing an existing record.
        require(reviewId(parseReviewSgf(sgf.toByteArray())) == reviewId(game))
        val rates = JSONArray()
        game.blackWinrates.take(game.moves.size + 1).forEach { rates.put(it?.takeIf { f -> f in 0f..1f } ?: JSONObject.NULL) }
        val data = JSONObject().put("sgf", sgf).put("created", entry.created).put("favorite", entry.favorite)
            .put("instanceId", game.instanceId).put("player", game.player?.toString()).put("blackWinrates", rates)
        val temp = File.createTempFile("archive-", ".tmp", directory)
        try {
            temp.writeText(data.toString())
            val dest = File(directory, "${entry.id}.json")
            Files.move(temp.toPath(), dest.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    fun save(record: ReviewRecord): ReviewRecord = synchronized(lock) {
        ensureDirectory()
        val game = record.normalized()
        val id = archiveKey(game)
        val target = File(directory, "$id.json")
        val old = if (target.exists()) read(target) else null
        val previous = old?.record
        val merged = if (previous == null) game else game.copy(
            title = previous.title,
            result = game.result ?: previous.result,
            player = previous.player ?: game.player,
            branches = (previous.branches + game.branches).distinct(),
            blackWinrates = List(maxOf(previous.blackWinrates.size, game.blackWinrates.size)) { i ->
                game.blackWinrates.getOrNull(i) ?: previous.blackWinrates.getOrNull(i)
            },
        )
        if (merged != previous) write(ReviewArchiveEntry(merged, old?.created ?: System.currentTimeMillis(), old?.favorite ?: false))
        merged
    }

    fun edit(entry: ReviewArchiveEntry) = synchronized(lock) {
        require(archiveKey(entry.record) == entry.id)
        val current = read(File(directory, "${entry.id}.json"))
        val title = entry.record.title.trim()
        require(title.length in 1..160)
        write(current.copy(record = current.record.copy(title = title, player = entry.record.player), favorite = entry.favorite))
    }

    fun entries(onDamaged: (File) -> Unit): List<ReviewArchiveEntry> = synchronized(lock) {
        ensureDirectory()
        val files = directory.listFiles() ?: throw IOException("Cannot read $directory")
        files.filter { filePattern.matches(it.name) }.mapNotNull { file ->
            try { read(file) } catch (e: Exception) {
                if (e is SecurityException || e is IOException) throw e
                onDamaged(file)
                null
            }
        }.sortedByDescending { it.created }
    }

    /**
     * Removes archive records only. The original game saves, notes and cached
     * analysis are never touched, so a deleted game can be re-reviewed later.
     */
    fun delete(ids: Collection<String>): Int = synchronized(lock) {
        var removed = 0
        for (id in ids) {
            if (!filePattern.matches("$id.json")) continue
            val file = File(directory, "$id.json")
            if (file.isFile && file.delete()) removed++
        }
        removed
    }

    /**
     * Games for training and statistics: every archived record with a player.
     * A recovery snapshot (a game opened from a save) counts as the same game as an
     * archived record with identical moves, but still enters training when it is the
     * only archived copy — otherwise saves would never produce training exercises.
     */
    fun history(): List<ReviewRecord> {
        val all = entries { /* The library reports damaged files separately. */ }.map { it.record }.filter { it.player != null }
        val archived = all.filter { it.instanceId?.startsWith("checkpoint-") != true }
        val ids = archived.mapTo(mutableSetOf()) { reviewId(it) }
        return archived + all.filter { it.instanceId?.startsWith("checkpoint-") == true && reviewId(it) !in ids }
    }

    fun list(): List<ReviewRecord> = entries { throw IOException("Invalid archive: ${it.name}") }.map { it.record }
}
