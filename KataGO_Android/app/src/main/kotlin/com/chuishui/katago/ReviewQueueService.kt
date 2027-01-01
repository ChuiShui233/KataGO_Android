package com.chuishui.katago

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect

/** A user-started, local inference session, not a data transfer. Never restart an orphan engine. */
internal class ReviewQueueService : Service() {
    companion object {
        private const val CHANNEL = "local_review"
        private const val NOTIFICATION = 7319
        private const val PAUSE = "pause"
        private const val CANCEL = "cancel"
        @Volatile private var owner: ReviewQueue? = null

        @Synchronized fun begin(context: Context, queue: ReviewQueue) {
            if (owner === queue) return
            owner = queue
            try {
                checkNotNull(context.startForegroundService(Intent(context, ReviewQueueService::class.java)))
            } catch (e: Exception) {
                owner = null
                throw e
            }
        }

        @Synchronized fun finish(context: Context, queue: ReviewQueue) {
            if (owner !== queue) return
            owner = null
            context.stopService(Intent(context, ReviewQueueService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watch: Job? = null
    private var lease: PowerManager.WakeLock? = null
    private var session: ReviewQueue? = null
    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val queue = owner
        if (queue == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        session = queue
        val id = intent?.getStringExtra("task")
        if (id != null && queue.tasks.value.any { it.id == id && it.status == ReviewQueueStatus.RUNNING }) {
            when (intent?.action) {
                PAUSE -> queue.pause(id)
                CANCEL -> queue.cancel(id)
            }
        }
        try {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.rq_title), NotificationManager.IMPORTANCE_LOW))
            startForeground(NOTIFICATION, notification(queue.tasks.value.firstOrNull { it.status == ReviewQueueStatus.RUNNING }))
            if (lease == null) {
                val wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KataGO:Review")
                wake.setReferenceCounted(false)
                lease = wake
                scope.launch {
                    while (isActive) {
                        wake.acquire(15 * 60_000L)
                        delay(10 * 60_000L)
                    }
                }
            }
            watch?.cancel()
            watch = scope.launch {
                queue.tasks.collect { tasks ->
                    val item = tasks.firstOrNull { it.status == ReviewQueueStatus.RUNNING } ?: return@collect
                    if (owner === queue) manager.notify(NOTIFICATION, notification(item))
                    delay(500)
                }
            }
        } catch (e: Exception) {
            queue.foregroundDenied(e.message ?: e.javaClass.simpleName)
            finish(this, queue)
        }
        return START_NOT_STICKY
    }

    private fun notification(item: ReviewQueueItem?): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentIntent(PendingIntent.getActivity(this, 0, open, flags))
            .setContentTitle(getString(R.string.rq_title)).setOnlyAlertOnce(true).setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setCategory(Notification.CATEGORY_PROGRESS)
        if (item != null) {
            builder.setProgress(item.total, item.done, false)
                .setContentText("${item.title} · ${reviewQueueProgress(this, item)}")
            fun action(name: String, title: Int): Notification.Action {
                val i = Intent(this, ReviewQueueService::class.java).setAction(name).putExtra("task", item.id)
                return Notification.Action.Builder(null, getString(title), PendingIntent.getService(this, item.id.hashCode(), i, flags)).build()
            }
            builder.addAction(action(PAUSE, R.string.rq_pause))
            builder.addAction(action(CANCEL, R.string.cancel))
        }
        return builder.build()
    }

    override fun onDestroy() {
        scope.cancel()
        lease?.let { if (it.isHeld) it.release() }
        val queue = session
        if (queue != null && owner === queue) {
            queue.foregroundDenied(getString(R.string.rq_incomplete))
            finish(this, queue)
        }
        super.onDestroy()
    }
}
