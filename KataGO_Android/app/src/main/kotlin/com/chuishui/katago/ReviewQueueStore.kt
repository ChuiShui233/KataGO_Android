package com.chuishui.katago

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.chuishui.katago.go.BoardState.Move
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

internal enum class ReviewQueueStatus { QUEUED, RUNNING, PAUSED, FAILED, COMPLETED, CANCELLED }

internal data class ReviewQueueItem(
    val id: String, val recordId: String, val title: String, val model: File, val visits: Int,
    val status: ReviewQueueStatus, val done: Int, val total: Int, val etaSeconds: Long?, val error: String?,
)

/** Invalidate replaced networks and incompatible engine results, without hashing a large model on each move. */
internal fun reviewQueueKey(recordId: String, model: File, visits: Int): String {
    val identity = listOf("1", BuildConfig.VERSION_CODE, recordId, model.absolutePath,
        model.length(), model.lastModified(), visits).joinToString("\u0000")
    return MessageDigest.getInstance("SHA-256").digest(identity.toByteArray()).joinToString("") { "%02x".format(it) }
}

internal data class ReviewQueueJob(
    val id: String, val recordId: String, val record: ReviewRecord, val model: File,
    val visits: Int, val requested: Set<Int>, val cached: Set<Int> = emptySet(),
    val status: ReviewQueueStatus = ReviewQueueStatus.QUEUED, val error: String? = null,
    val hidden: Boolean = false, val updated: Long = 0, val order: Long = 0,
) {
    val missing get() = requested.filterNot(cached::contains).sorted()
    val active get() = status == ReviewQueueStatus.RUNNING || status == ReviewQueueStatus.QUEUED
    val full get() = cached.size == record.moves.size + 1
    // Refreshing a single position in an already cached game must not trigger a paid summary.
    val summaryEligible get() = full && requested.size == record.moves.size + 1 && status == ReviewQueueStatus.COMPLETED
    fun validModel() = model.isFile && id == reviewQueueKey(recordId, model, visits)

    fun submitted(steps: Set<Int>, force: Boolean): ReviewQueueJob {
        val targets = if (active || status == ReviewQueueStatus.PAUSED) requested + steps else steps
        val retained = if (force) cached - steps else cached
        return copy(requested = targets, cached = retained, hidden = false, error = null, status = when {
            retained.containsAll(targets) -> ReviewQueueStatus.COMPLETED
            status == ReviewQueueStatus.RUNNING && !force -> status
            else -> ReviewQueueStatus.QUEUED
        })
    }

    fun restored() = if (!active) this else copy(status =
        if (cached.containsAll(requested)) ReviewQueueStatus.COMPLETED else ReviewQueueStatus.QUEUED)

    fun item(eta: Long? = null) = ReviewQueueItem(id, recordId, record.title, model, visits, status,
        requested.count(cached::contains), requested.size, eta, error)
}

internal val reviewCacheOrder = compareBy<ReviewQueueJob> { it.cached.size }.thenBy { it.visits }.thenBy { it.updated }

private fun JSONArray.indicesList() = 0 until length()
private fun JSONObject.stringOrNull(name: String) = if (isNull(name)) null else getString(name)
private fun JSONObject.floatOrNull(name: String) = if (isNull(name)) null else getDouble(name).toFloat()
private fun movesJson(moves: List<Move>) = JSONArray().apply {
    for (m in moves) put(JSONArray().put(m.vertex).put(m.color.toString()).put(m.pass).put(m.captures).put(JSONArray(m.removed)))
}
private fun JSONArray.moves() = indicesList().map { index ->
    val m = getJSONArray(index)
    val removed = m.getJSONArray(4)
    Move(m.getInt(0), m.getString(1).single(), m.getBoolean(2), m.getInt(3), removed.indicesList().map(removed::getInt))
}

internal fun ReviewQueueJob.encodeJob(): String = JSONObject().apply {
    put("recordId", recordId); put("title", record.title); put("size", record.boardSize)
    put("moves", movesJson(record.moves)); put("setup", movesJson(record.setup))
    // Branches can exceed Android CursorWindow; the chosen line is already in moves.
    put("instance", record.instanceId)
    put("rates", JSONArray(record.blackWinrates)); put("komi", record.komi); put("rules", record.rules)
    put("result", record.result); put("next", record.nextPlayer?.toString()); put("player", record.player?.toString())
    put("model", model.absolutePath); put("visits", visits); put("steps", JSONArray(requested))
    put("status", status.name); put("error", error); put("hidden", hidden); put("order", order)
}.toString()

internal fun decodeReviewJob(id: String, text: String, cached: Set<Int>, updated: Long): ReviewQueueJob {
    val j = JSONObject(text)
    val rates = j.getJSONArray("rates")
    val steps = j.getJSONArray("steps")
    val record = ReviewRecord(title = j.getString("title"), boardSize = j.getInt("size"),
        moves = j.getJSONArray("moves").moves(), setup = j.getJSONArray("setup").moves(),
        blackWinrates = rates.indicesList().map { if (rates.isNull(it)) null else rates.getDouble(it).toFloat() },
        komi = if (j.isNull("komi")) null else j.getDouble("komi"), rules = j.stringOrNull("rules"),
        result = j.stringOrNull("result"), nextPlayer = j.stringOrNull("next")?.single(), player = j.stringOrNull("player")?.single(),
        instanceId = j.stringOrNull("instance"))
    return ReviewQueueJob(id, j.getString("recordId"), record, File(j.getString("model")), j.getInt("visits"),
        steps.indicesList().map(steps::getInt).toSet(), cached, ReviewQueueStatus.valueOf(j.getString("status")),
        j.stringOrNull("error"), j.getBoolean("hidden"), updated, j.getLong("order"))
}

internal fun ReviewPoint.encodePoint(): String = JSONObject().apply {
    put("rate", blackRate); put("lead", blackLead); put("visits", visits); put("pv", JSONArray(pv))
    put("ownership", JSONArray(ownership))
    put("candidates", JSONArray().apply {
        candidates.forEach { c -> put(JSONObject().put("move", c.move).put("rate", c.blackRate)
            .put("lead", c.blackLead).put("visits", c.visits)) }
    })
}.toString()

internal fun decodeReviewPoint(text: String): ReviewPoint {
    val j = JSONObject(text)
    val pv = j.getJSONArray("pv")
    val territory = j.getJSONArray("ownership")
    val candidates = j.getJSONArray("candidates")
    return ReviewPoint(blackRate = j.getDouble("rate").toFloat(), blackLead = j.floatOrNull("lead"),
        visits = j.getInt("visits"), pv = pv.indicesList().map(pv::getString),
        ownership = territory.indicesList().map { territory.getDouble(it).toFloat() },
        candidates = candidates.indicesList().map { i ->
            val c = candidates.getJSONObject(i)
            ReviewCandidate(c.getString("move"), c.getDouble("rate").toFloat(), c.floatOrNull("lead"), c.getInt("visits"))
        })
}

/** App-private database. A committed position is its own checkpoint; no counter can get ahead of the data. */
internal class ReviewQueueStore private constructor(context: Context) : SQLiteOpenHelper(context, "review-queue.db", null, 1) {
    companion object {
        private var instance: ReviewQueueStore? = null
        @Synchronized fun get(context: Context) = instance ?: ReviewQueueStore(context.applicationContext).also { instance = it }
    }
    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
        // Assignment (no result row). Apply it to every connection when WAL is enabled by the OS.
        if (android.os.Build.VERSION.SDK_INT >= 30) db.execPerConnectionSQL("PRAGMA synchronous=FULL", emptyArray())
        else db.execSQL("PRAGMA synchronous=FULL")
    }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE jobs(id TEXT PRIMARY KEY, snapshot TEXT NOT NULL)")
        db.execSQL("CREATE TABLE points(job TEXT NOT NULL REFERENCES jobs(id) ON DELETE CASCADE, step INTEGER NOT NULL, " +
            "payload TEXT NOT NULL, updated INTEGER NOT NULL, PRIMARY KEY(job,step))")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = error("Unsupported queue schema")

    fun load(): List<ReviewQueueJob> {
        val cached = mutableMapOf<String, MutableSet<Int>>()
        val latest = mutableMapOf<String, Long>()
        readableDatabase.rawQuery("SELECT job,step,updated FROM points", null).use { rows ->
            while (rows.moveToNext()) {
                val id = rows.getString(0)
                cached.getOrPut(id) { mutableSetOf() }.add(rows.getInt(1))
                latest[id] = maxOf(latest[id] ?: 0L, rows.getLong(2))
            }
        }
        val jobs = mutableListOf<ReviewQueueJob>()
        readableDatabase.rawQuery("SELECT id,snapshot FROM jobs", null).use { rows ->
            while (rows.moveToNext()) {
                val id = rows.getString(0)
                try {
                    jobs.add(decodeReviewJob(id, rows.getString(1), cached[id].orEmpty(), latest[id] ?: 0L))
                } catch (e: Exception) {
                    android.util.Log.e("ReviewQueue", "Unreadable review snapshot $id", e)
                }
            }
        }
        return jobs.sortedBy { it.order }
    }

    fun save(job: ReviewQueueJob, invalidate: Set<Int> = emptySet()) {
        val db = writableDatabase
        val snapshot = job.encodeJob()
        db.beginTransaction()
        try {
            // REPLACE would delete the previous row and cascade-delete its cached points.
            db.execSQL("INSERT OR IGNORE INTO jobs VALUES(?,?)", arrayOf(job.id, snapshot))
            db.execSQL("UPDATE jobs SET snapshot=? WHERE id=?", arrayOf(snapshot, job.id))
            for (step in invalidate) db.delete("points", "job=? AND step=?", arrayOf(job.id, step.toString()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun remove(id: String) { writableDatabase.delete("jobs", "id=?", arrayOf(id)) }

    fun put(id: String, step: Int, point: ReviewPoint, time: Long) {
        writableDatabase.execSQL("INSERT OR REPLACE INTO points VALUES(?,?,?,?)", arrayOf<Any>(id, step, point.encodePoint(), time))
    }

    fun points(id: String): Map<Int, ReviewPoint> = buildMap {
        readableDatabase.rawQuery("SELECT step,payload FROM points WHERE job=? ORDER BY step", arrayOf(id)).use { rows ->
            while (rows.moveToNext()) put(rows.getInt(0), decodeReviewPoint(rows.getString(1)))
        }
    }
}
