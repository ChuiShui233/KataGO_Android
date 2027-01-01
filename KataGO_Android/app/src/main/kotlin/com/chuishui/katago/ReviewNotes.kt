package com.chuishui.katago

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class ReviewNoteMerge(
    val updated: Map<Int, String>,
    val added: Int,
    val skippedDuplicate: Int,
    val skippedLimit: Int,
)

/**
 * Appends AI suggestions after an existing note. The original text is never
 * rewritten, trimmed, or reordered; a note that would exceed the size cap is skipped.
 */
internal fun mergeAiNotes(
    existing: Map<Int, String>,
    suggestions: Map<Int, String>,
    sectionTitle: String,
    maxLength: Int = ReviewNotesStore.MAX_LENGTH,
): ReviewNoteMerge {
    val result = existing.toMutableMap()
    var added = 0
    var duplicate = 0
    var limit = 0
    for ((step, raw) in suggestions.toSortedMap()) {
        if (step < 0) continue
        val markdown = raw.trim()
        if (markdown.isEmpty()) continue
        val block = "#### ${sectionTitle.trim()}\n\n$markdown"
        val old = existing[step].orEmpty()
        if (old.contains(block)) {
            duplicate++
            continue
        }
        val merged = if (old.isEmpty()) block else "$old\n\n---\n\n$block"
        if (merged.length > maxLength) {
            limit++
            continue
        }
        result[step] = merged
        added++
    }
    return ReviewNoteMerge(result, added, duplicate, limit)
}

internal object ReviewNotesRevision {
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    fun bump() {
        _revision.value = _revision.value + 1
    }
}

/** Markdown notes are private to this device. Each game/instance has its own preference file. */
internal class ReviewNotesStore private constructor(private val prefs: SharedPreferences) {
    fun snapshot(): Map<Int, String> = synchronized(lock) {
        buildMap {
            prefs.all.forEach { (key, value) ->
                if (value is String) key.toIntOrNull()?.takeIf { it >= 0 }?.let { put(it, value) }
            }
        }
    }

    fun save(step: Int, text: String) {
        var cleared = false
        synchronized(lock) {
            cleared = text.isEmpty() && prefs.contains(step.toString())
            prefs.edit().apply {
                if (text.isEmpty()) remove(step.toString()) else putString(step.toString(), text.take(MAX_LENGTH))
            }.apply()
        }
        if (cleared) ReviewNotesRevision.bump()
    }

    /** Removes several notes at once; observers refresh through [ReviewNotesRevision]. */
    fun remove(steps: Set<Int>) {
        if (steps.isEmpty()) return
        var changed = false
        synchronized(lock) {
            val existing = steps.filter { prefs.contains(it.toString()) }
            if (existing.isNotEmpty()) {
                changed = true
                prefs.edit().apply {
                    for (step in existing) remove(step.toString())
                }.apply()
            }
        }
        if (changed) ReviewNotesRevision.bump()
    }

    fun appendAiNotes(suggestions: Map<Int, String>, sectionTitle: String): ReviewNoteMerge {
        val merge = synchronized(lock) {
            val merged = mergeAiNotes(snapshot(), suggestions, sectionTitle)
            if (merged.added > 0) {
                prefs.edit().apply {
                    for ((step, text) in merged.updated) putString(step.toString(), text)
                }.apply()
            }
            merged
        }
        if (merge.added > 0) ReviewNotesRevision.bump()
        return merge
    }

    companion object {
        const val MAX_LENGTH = 16000
        private val lock = Any()

        fun forRecord(context: Context, record: ReviewRecord): ReviewNotesStore {
            val key = reviewId(record) + record.instanceId?.let { "_$it" }.orEmpty()
            return ReviewNotesStore(context.applicationContext.getSharedPreferences("review_notes_$key", Context.MODE_PRIVATE))
        }
    }
}
