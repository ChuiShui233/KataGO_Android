package com.chuishui.katago.config

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.chuishui.katago.OpponentVisitCap
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale

/**
 * Keeps the last assignment of every `key = value` line, so values appended later
 * override earlier ones while comments and unknown lines are preserved.
 */
internal fun deduplicateConfig(text: String): String {
    val lines = text.lines()
    val seen = HashSet<String>()
    val kept = ArrayList<String>()
    for (i in lines.indices.reversed()) {
        val line = lines[i]
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) {
            kept.add(line)
            continue
        }
        val eq = trimmed.indexOf('=')
        if (eq < 0) {
            kept.add(line)
            continue
        }
        val key = trimmed.substring(0, eq).trim()
        if (seen.add(key)) kept.add(line)
    }
    return kept.asReversed().joinToString("\n")
}

/** Writes [text] to [target] via a sibling temp file, falling back to a plain replace. */
internal fun writeTextAtomically(target: File, text: String) {
    target.parentFile?.mkdirs()
    val tmp = File(target.parentFile, target.name + ".tmp")
    tmp.writeText(text)
    try {
        Files.move(
            tmp.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    } catch (_: Exception) {
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

/**
 * Experimental external parameter files stored under `Download/KataGO-AOS/params/`:
 *  - `analysis.cfg`: full KataGo GTP config used instead of the Analysis settings sliders.
 *  - `tuning.txt`: OpenCL tuning file passed to KataGo via `openclTunerFile`.
 */
object CustomParamsStore {
    const val PREF_CUSTOM_ANALYSIS = "custom_analysis_params"
    const val PREF_CUSTOM_TUNING = "custom_tuning_params"
    const val DIR_NAME = "Download/KataGO-AOS/params"
    const val ANALYSIS_FILE = "analysis.cfg"
    const val TUNING_FILE = "tuning.txt"

    val directory: File
        get() = File(Environment.getExternalStorageDirectory(), DIR_NAME)

    val analysisFile: File
        get() = File(directory, ANALYSIS_FILE)

    val tuningFile: File
        get() = File(directory, TUNING_FILE)

    fun ensureDir(): Boolean = directory.mkdirs() || directory.isDirectory

    /**
     * Builds the default `analysis.cfg`: the bundled KataGo config plus a trailing block
     * holding the current Analysis settings as plain editable values.
     */
    fun defaultAnalysisConfig(
        assetConfig: String,
        maxVisits: Int,
        maxTimeSec: Float,
        numThreads: Int,
        analysisPVLen: Int,
        nnMaxBatchSize: Int,
        visitCap: Int,
    ): String {
        val block = buildString {
            appendLine()
            appendLine("# ===========================================================================")
            appendLine("# KataGO Android custom analysis parameters (experimental)")
            appendLine("# These values replace the Analysis settings sliders while")
            appendLine("# \"Use custom parameter file\" is enabled.")
            appendLine("# ===========================================================================")
            appendLine("maxVisits = $maxVisits")
            appendLine("maxTime = ${String.format(Locale.US, "%.1f", maxTimeSec)}")
            appendLine("numSearchThreads = $numThreads")
            if (analysisPVLen > 0) appendLine("analysisPVLen = $analysisPVLen")
            else appendLine("# analysisPVLen = 0 (off)")
            if (nnMaxBatchSize > 0) appendLine("nnMaxBatchSize = $nnMaxBatchSize")
            else appendLine("# nnMaxBatchSize = 0 (auto)")
            OpponentVisitCap.configOverrides(visitCap).forEach { appendLine(it) }
        }
        return deduplicateConfig(assetConfig.trimEnd() + "\n" + block)
    }

    /** Creates `analysis.cfg` with [content] when it does not exist yet; never overwrites user edits. */
    fun ensureAnalysisFile(content: String): File {
        if (!ensureDir()) throw IOException("cannot create directory: ${directory.absolutePath}")
        val target = analysisFile
        if (target.isFile && target.length() > 0L) return target
        writeTextAtomically(target, content)
        return target
    }

    /**
     * Copies the newest OpenCL tuning file from `cacheDir/opencltuning` to `tuning.txt`
     * when the target is still missing. Returns the target file, or null when no usable
     * tuning file could be found.
     */
    fun copyTuningFromCache(cacheDir: File): File? {
        val target = tuningFile
        if (target.isFile && target.length() > 0L) return target
        if (!ensureDir()) return null
        val tuneDir = File(cacheDir, "opencltuning")
        return if (copyNewestTuneFile(tuneDir, target)) target else null
    }

    /** Validates and copies a user-picked OpenCL tuning file to `tuning.txt`. */
    fun importTuning(context: Context, uri: Uri): File {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            ?: throw IOException("cannot open input stream")
        if (!isValidTuningText(text)) throw IOException("not a KataGo OpenCL tuning file")
        if (!ensureDir()) throw IOException("cannot create directory: ${directory.absolutePath}")
        writeTextAtomically(tuningFile, text)
        return tuningFile
    }
}

/** KataGo OpenCL tuning files start with a `VERSION=...` line. */
internal fun isValidTuningText(text: String): Boolean {
    val first = text.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") }
        ?: return false
    return first.startsWith("VERSION=")
}

/** Copies the newest `tune*.txt` from [tuneDir] to [target] if it is a valid tuning file. */
internal fun copyNewestTuneFile(tuneDir: File, target: File): Boolean {
    val newest = runCatching {
        tuneDir.listFiles { f -> f.isFile && f.name.startsWith("tune") && f.name.endsWith(".txt") }
            ?.filter { it.length() > 0L }
            ?.maxByOrNull { it.lastModified() }
    }.getOrNull() ?: return false
    val text = runCatching { newest.readText() }.getOrNull() ?: return false
    if (!isValidTuningText(text)) return false
    return runCatching {
        writeTextAtomically(target, text)
        true
    }.getOrDefault(false)
}
