package com.chuishui.katago

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.ProgressBar
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.surface.Card
import java.io.File
import java.util.Locale

internal fun reviewQueueProgress(context: Context, item: ReviewQueueItem): String {
    val progress = "${item.done} / ${item.total}"
    val seconds = item.etaSeconds?.takeIf { it > 0 } ?: return progress
    val eta = String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    return "$progress · ${context.getString(R.string.rq_eta, eta)}"
}

internal data class ReviewPointsState(val points: Map<Int, ReviewPoint>, val loaded: Boolean)

@Composable
internal fun rememberReviewPoints(queue: ReviewQueue, record: ReviewRecord, model: File?, visits: Int): ReviewPointsState {
    if (model == null) return ReviewPointsState(emptyMap(), loaded = true)
    return key(queue, record, model, visits) {
        val state by produceState<ReviewPointsState?>(initialValue = null, queue, record, model, visits) {
            queue.observe(record, model, visits).collect { snapshot ->
                value = ReviewPointsState(snapshot, loaded = true)
            }
        }
        state ?: ReviewPointsState(emptyMap(), loaded = false)
    }
}

private val ReviewQueueStatus.label get() = when (this) {
    ReviewQueueStatus.QUEUED -> R.string.rq_queued
    ReviewQueueStatus.RUNNING -> R.string.rq_running
    ReviewQueueStatus.PAUSED -> R.string.rq_paused
    ReviewQueueStatus.FAILED -> R.string.rq_failed
    ReviewQueueStatus.CANCELLED -> R.string.rq_cancelled
    ReviewQueueStatus.COMPLETED -> R.string.review_complete
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewQueuePanel(queue: ReviewQueue, record: ReviewRecord? = null) {
    val tasks by queue.tasks.collectAsState()
    val error by queue.failure.collectAsState()
    val recordId = remember(record) { record?.let(::reviewId) }
    val items = tasks.filter { recordId == null || it.recordId == recordId }
        .sortedWith(compareBy<ReviewQueueItem> { it.status != ReviewQueueStatus.RUNNING }
            .thenBy { it.status == ReviewQueueStatus.COMPLETED || it.status == ReviewQueueStatus.CANCELLED }
            .thenBy { it.status != ReviewQueueStatus.QUEUED })
    if (items.isEmpty() && error == null) return
    var expanded by remember(recordId) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${stringResource(R.string.rq_title)} (${items.size})", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                if (items.size > 1) SubtleButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.rq_less else R.string.rq_more))
                }
            }
            error?.let { Text(stringResource(R.string.ai_analysis_failed, it)) }
            for (task in if (expanded) items else items.take(1)) key(task.id) {
                Text("${task.title} · ${task.model.name} · ${stringResource(R.string.review_budget, task.visits)}",
                    maxLines = 2, overflow = TextOverflow.Ellipsis, style = FluentTheme.typography.caption)
                Text("${stringResource(task.status.label)} · ${reviewQueueProgress(LocalContext.current, task)}")
                ProgressBar(progress = task.done.toFloat() / task.total.coerceAtLeast(1), modifier = Modifier.fillMaxWidth())
                task.error?.let { Text(it, maxLines = 3, overflow = TextOverflow.Ellipsis, style = FluentTheme.typography.caption) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (task.status) {
                        ReviewQueueStatus.RUNNING, ReviewQueueStatus.QUEUED -> {
                            SubtleButton(onClick = { queue.pause(task.id) }) { Text(stringResource(R.string.rq_pause)) }
                            SubtleButton(onClick = { queue.cancel(task.id) }) { Text(stringResource(R.string.cancel)) }
                        }
                        else -> {
                            if (task.done < task.total) {
                                val failed = task.status == ReviewQueueStatus.FAILED
                                SubtleButton(onClick = { if (failed) queue.retry(task.id) else queue.resume(task.id) }) {
                                    Text(stringResource(if (failed) R.string.rq_retry else R.string.rq_resume))
                                }
                            }
                            SubtleButton(onClick = { queue.restart(task.id) }) { Text(stringResource(R.string.rq_restart)) }
                            SubtleButton(onClick = { queue.remove(task.id) }) { Text(stringResource(R.string.rq_remove)) }
                        }
                    }
                }
            }
        }
    }
}
