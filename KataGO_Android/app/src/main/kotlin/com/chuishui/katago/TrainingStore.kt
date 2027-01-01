package com.chuishui.katago

import android.content.Context
import android.content.SharedPreferences
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Training favorites and answer history persisted for the review training library. */
internal data class TrainingData(
    val favorites: Set<String> = emptySet(),
    val attempts: List<TrainingAttempt> = emptyList(),
)

/**
 * Stores the mistake-training library (favorite questions + answer history) as
 * JSON on shared external storage, next to the review archive and saved games:
 * `Download/KataGO-AOS/training/training.json`. If that location cannot be
 * written (for example when the storage permission was revoked) the data falls
 * back to the app-private directory so progress is never lost silently.
 * All methods do file I/O and must be invoked away from the UI thread.
 */
internal class TrainingStore(
    private val directory: File,
    private val fallback: File? = null,
) {
    constructor(context: Context) : this(
        File(Environment.getExternalStorageDirectory(), "Download/KataGO-AOS/training"),
        File(context.filesDir, "training"),
    )

    private companion object {
        val lock = Any()
        const val FILE_NAME = "training.json"
    }

    private val file get() = File(directory, FILE_NAME)

    fun load(): TrainingData = synchronized(lock) {
        read(file) ?: fallback?.let { read(File(it, FILE_NAME)) } ?: TrainingData()
    }

    fun save(data: TrainingData) {
        synchronized(lock) {
            try {
                write(directory, data)
            } catch (primary: Exception) {
                val backup = fallback ?: throw primary
                write(backup, data)
            }
        }
    }

    private fun read(source: File): TrainingData? {
        if (!source.isFile) return null
        return runCatching {
            val json = JSONObject(source.readText())
            val favorites = json.optJSONArray("favorites")?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    array.optString(index).takeIf { it.isNotBlank() }
                }.toSet()
            }.orEmpty()
            TrainingData(favorites, decodeTrainingHistoryArray(json.optJSONArray("history")))
        }.getOrNull()
    }

    private fun write(target: File, data: TrainingData) {
        if (!target.isDirectory && !target.mkdirs() && !target.isDirectory) {
            throw IOException("Cannot create $target")
        }
        val json = JSONObject()
            .put("favorites", JSONArray(data.favorites.toList()))
            .put("history", trainingHistoryArray(data.attempts))
        val temp = File.createTempFile("training-", ".tmp", target)
        try {
            temp.writeText(json.toString())
            Files.move(temp.toPath(), File(target, FILE_NAME).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }
}

/**
 * Loads the training library from [store], migrating any legacy SharedPreferences
 * data (`review_training_v1`) once and clearing the old keys after a successful write.
 */
internal fun loadTrainingData(store: TrainingStore, legacy: SharedPreferences): TrainingData {
    val data = store.load()
    val legacyFavorites = legacy.getStringSet("favorites", null)
    val legacyHistory = legacy.getString("history", null)
    if (legacyFavorites == null && legacyHistory == null) return data
    val merged = TrainingData(
        favorites = if (data.favorites.isEmpty()) legacyFavorites.orEmpty().toSet() else data.favorites,
        attempts = if (data.attempts.isEmpty()) decodeTrainingHistory(legacyHistory) else data.attempts,
    )
    if (merged == data) {
        legacy.edit().remove("favorites").remove("history").apply()
        return data
    }
    return runCatching {
        store.save(merged)
        legacy.edit().remove("favorites").remove("history").apply()
        merged
    }.getOrDefault(data)
}
