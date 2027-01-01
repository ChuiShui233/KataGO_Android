package com.chuishui.katago

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** One native engine. Commands are ordered, but neither a search nor its teardown holds the DB lock. */
internal class ReviewQueue(
    context: Context,
    private val scope: CoroutineScope,
    private val analyze: suspend (File, ReviewRecord, Int, List<Int>, (Int, ReviewPoint) -> Unit) -> Unit,
    private val completed: suspend (ReviewRecord, Map<Int, ReviewPoint>) -> Unit,
) {
    private val app = context.applicationContext
    private val store = ReviewQueueStore.get(app)
    private val mutableTasks = MutableStateFlow<List<ReviewQueueItem>>(emptyList())
    val tasks = mutableTasks.asStateFlow()
    private val mutableFailure = MutableStateFlow<String?>(null)
    val failure = mutableFailure.asStateFlow()
    private val changes = MutableStateFlow(0L)
    private val commands = Mutex()
    private val lock = Any()
    private val jobs = mutableMapOf<String, ReviewQueueJob>()
    private var loaded = false
    private var enabled = false
    private var game = false
    private var current: Job? = null
    private var currentId: String? = null
    private var currentEta: Long? = null
    // Only keep one decoded map hot. A new result replaces the snapshot rather than mutating UI data.
    private var hotId: String? = null
    private var hot = emptyMap<Int, ReviewPoint>()

    private companion object {
        // Activity recreation can overlap teardown of the previous native engine.
        val engine = Mutex()
    }

    init {
        scope.coroutineContext[Job]?.invokeOnCompletion { ReviewQueueService.finish(app, this) }
    }

    private fun load() {
        if (loaded) return
        for (job in store.load()) jobs[job.id] = job.restored()
        loaded = true
        publish()
    }

    private fun publish() {
        mutableTasks.value = jobs.values.asSequence().filterNot { it.hidden }.sortedBy { it.order }
            .map { job ->
                val item = job.item(if (job.status == ReviewQueueStatus.RUNNING) currentEta else null)
                if (game && job.active) item.copy(status = ReviewQueueStatus.PAUSED) else item
            }.toList()
    }

    private fun save(job: ReviewQueueJob, discard: Set<Int> = emptySet()) {
        store.save(job, discard)
        jobs[job.id] = job
        if (discard.isNotEmpty()) {
            if (hotId == job.id) hot = hot - discard
            changes.value++
        }
    }

    private suspend fun <T> read(action: () -> T): T = withContext(Dispatchers.IO) {
        synchronized(lock) { load(); action() }
    }

    private fun dispatch(action: () -> Unit) {
        // Claim a FIFO command slot now, even when the caller immediately asks to start a game.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            commands.withLock {
                try {
                    read {
                        mutableFailure.value = null
                        action()
                        advance()
                        publish()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("ReviewQueue", "Queue update failed", e)
                    mutableFailure.value = e.message ?: e.javaClass.simpleName
                    withContext(Dispatchers.IO) {
                        synchronized(lock) {
                            if (current == null) ReviewQueueService.finish(app, this@ReviewQueue)
                            publish()
                        }
                    }
                }
            }
        }
    }

    fun restore() = dispatch { enabled = true }

    fun enqueue(record: ReviewRecord, model: File, visits: Int, steps: List<Int>, force: Boolean = false) {
        if (steps.isEmpty()) return
        val targets = steps.toSet()
        dispatch {
            require(visits in 32..10000 && targets.all { it in 0..record.moves.size })
            val recordId = reviewId(record)
            val id = reviewQueueKey(recordId, model, visits)
            val old = jobs[id] ?: ReviewQueueJob(id, recordId, record, model, visits, emptySet())
            val order = if (old.active && old.order != 0L) old.order else nextOrder()
            val job = old.copy(record = record.copy(branches = emptyList()), order = order).submitted(targets, force)
            save(job, if (force) targets else emptySet())
            if (force && id == currentId) current?.cancel()
            enabled = true
        }
    }

    private fun nextOrder() = (jobs.values.maxOfOrNull { it.order } ?: 0L) + 1

    private fun change(id: String, transform: (ReviewQueueJob) -> ReviewQueueJob) = dispatch {
        val old = jobs[id] ?: return@dispatch
        val job = transform(old)
        if (old != job) {
            save(job)
            if (id == currentId && !job.active) current?.cancel()
        }
    }

    fun pause(id: String) = change(id) { if (it.active) it.copy(status = ReviewQueueStatus.PAUSED) else it }
    fun cancel(id: String) = change(id) { it.copy(status = ReviewQueueStatus.CANCELLED, error = null) }
    fun remove(id: String) = change(id) { it.copy(status = ReviewQueueStatus.CANCELLED, hidden = true, error = null) }
    fun resume(id: String) = change(id) {
        if (it.active) it else it.copy(status = ReviewQueueStatus.QUEUED, hidden = false, error = null, order = nextOrder())
    }
    fun retry(id: String) = resume(id)
    fun restart(id: String) = dispatch {
        val old = jobs[id] ?: return@dispatch
        val job = old.submitted(old.requested, true).copy(order = nextOrder())
        save(job, job.requested)
        if (currentId == id) current?.cancel()
    }

    fun clear(record: ReviewRecord) = dispatch {
        val recordId = reviewId(record)
        for (job in jobs.values.filter { it.recordId == recordId }) {
            store.remove(job.id)
            jobs.remove(job.id)
            if (currentId == job.id) current?.cancel()
            if (hotId == job.id) { hotId = null; hot = emptyMap() }
            changes.value++
        }
    }

    /** Auto-suspension is separate from explicit user pauses. Joining includes the engine's finally block. */
    suspend fun yieldToGame() {
        commands.withLock {
            val worker = withContext(Dispatchers.IO) {
                synchronized(lock) {
                    game = true
                    currentId?.let { id -> jobs[id]?.takeIf { it.active }?.let { jobs[id] = it.restored() } }
                    publish()
                    current
                }
            }
            worker?.cancelAndJoin()
            ReviewQueueService.finish(app, this)
        }
    }

    fun resumeAfterGame() = dispatch { game = false }

    private fun preferred(record: ReviewRecord): ReviewQueueJob? {
        val id = reviewId(record)
        return jobs.values.asSequence().filter { it.recordId == id && it.cached.isNotEmpty() && it.validModel() }
            .maxWithOrNull(reviewCacheOrder)
    }

    private fun points(id: String) = if (hotId == id) hot else store.points(id)

    suspend fun latestConfig(record: ReviewRecord): Pair<File, Int>? = try {
        read { preferred(record)?.let { it.model to it.visits } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        mutableFailure.value = e.message ?: e.javaClass.simpleName
        null
    }
    suspend fun best(record: ReviewRecord): Map<Int, ReviewPoint> = read {
        preferred(record)?.let { points(it.id) }.orEmpty()
    }

    internal fun observe(record: ReviewRecord, model: File, visits: Int): Flow<Map<Int, ReviewPoint>> = flow {
        val recordId = reviewId(record)
        var previous: Pair<String, Set<Int>>? = null
        changes.collect {
            val id = reviewQueueKey(recordId, model, visits)
            val snapshot = read {
                val key = id to jobs[id]?.cached.orEmpty()
                if (key == previous) null else {
                    previous = key
                    if (key.second.isEmpty()) emptyMap() else points(id)
                }
            }
            if (snapshot != null) emit(snapshot)
        }
    }.catch { e -> mutableFailure.value = e.message ?: e.javaClass.simpleName }.flowOn(Dispatchers.IO)

    private fun advance() {
        if (current != null) return
        while (enabled && !game && scope.isActive) {
            val job = jobs.values.filter { it.active }.minByOrNull { it.order } ?: break
            val steps = job.missing
            if (steps.isEmpty()) {
                save(job.copy(status = ReviewQueueStatus.COMPLETED))
                continue
            }
            try {
                check(job.validModel()) { app.getString(R.string.rq_model_changed) }
                hot = points(job.id)
                hotId = job.id
                save(job.copy(status = ReviewQueueStatus.RUNNING))
                publish()
                ReviewQueueService.begin(app, this)
            } catch (e: Exception) {
                save(job.copy(status = ReviewQueueStatus.FAILED, error = e.message ?: e.javaClass.simpleName))
                continue
            }
            currentId = job.id
            val worker = scope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
                try {
                    engine.withLock {
                        ensureActive()
                        val started = SystemClock.elapsedRealtime()
                        var count = 0
                        analyze(job.model, job.record, job.visits, steps) { step, point ->
                            synchronized(lock) {
                                ensureActive()
                                val latest = jobs[job.id] ?: throw CancellationException()
                                if (game || latest.status != ReviewQueueStatus.RUNNING) throw CancellationException()
                                check(step in latest.requested)
                                val now = System.currentTimeMillis()
                                store.put(job.id, step, point, now)
                                hot = hot + (step to point)
                                val next = latest.copy(cached = latest.cached + step, updated = now)
                                jobs[job.id] = next
                                val elapsed = SystemClock.elapsedRealtime() - started
                                count++
                                currentEta = (elapsed * next.requested.count { it !in next.cached } / count + 999L) / 1000L
                                changes.value++
                                publish()
                            }
                        }
                        synchronized(lock) {
                            ensureActive()
                            check(jobs[job.id]?.cached?.containsAll(steps) == true) { app.getString(R.string.rq_incomplete) }
                        }
                    }
                } catch (e: Exception) {
                    ensureActive()
                    synchronized(lock) {
                        val latest = jobs[job.id]
                        if (latest?.status == ReviewQueueStatus.RUNNING) {
                            jobs[job.id] = latest.copy(status = ReviewQueueStatus.FAILED, error = e.message ?: e.javaClass.simpleName)
                        }
                    }
                }
            }
            current = worker
            worker.invokeOnCompletion { cause ->
                dispatch {
                    if (current !== worker) return@dispatch
                    current = null
                    currentId = null
                    currentEta = null
                    val latest = jobs[job.id] ?: return@dispatch
                    if (latest.status == ReviewQueueStatus.FAILED) save(latest)
                    if (latest.status != ReviewQueueStatus.RUNNING) return@dispatch
                    val next = if (cause == null) latest.restored() else latest.copy(status = ReviewQueueStatus.PAUSED)
                    save(next)
                    if (next.summaryEligible) {
                        val snapshot = hot
                        scope.launch(Dispatchers.IO) {
                            try { completed(next.record, snapshot) }
                            catch (e: CancellationException) { throw e }
                            catch (e: Exception) { Log.e("ReviewQueue", "Analysis saved; summary failed", e) }
                        }
                    }
                }
            }
            worker.start()
            return
        }
        ReviewQueueService.finish(app, this)
    }

    internal fun foregroundDenied(message: String) = dispatch {
        val id = currentId ?: return@dispatch
        val job = jobs[id] ?: return@dispatch
        if (job.status == ReviewQueueStatus.RUNNING) {
            save(job.copy(status = ReviewQueueStatus.FAILED, error = message))
            current?.cancel()
        }
    }
}
