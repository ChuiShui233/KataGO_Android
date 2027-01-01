package com.chuishui.katago

import android.content.Context
import com.chuishui.katago.ai.AiContainer
import com.chuishui.katago.ai.log.NoopAiLogger
import com.chuishui.katago.ai.model.AiRequest
import com.chuishui.katago.ai.router.AiRouter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

// Do not import network consent through the app's portable game configuration.
internal fun Context.reviewCoachPrefs() = getSharedPreferences("review_coach", Context.MODE_PRIVATE)
internal fun Context.reviewCoachLanguage(): String = resources.configuration.locales[0].toLanguageTag()
internal fun Context.reviewCoachEnabled() = getSharedPreferences("katago", Context.MODE_PRIVATE)
    .getBoolean("ai_assistant_enabled", false)

internal fun reviewCoachKey(id: String, request: AiRequest): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(
        "$id\u0000${request.systemPrompt}\u0000${request.userPrompt}".toByteArray())
    return bytes.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
}

/** Only reusable explanations/summaries are written. Questions and chat are memory-only. */
internal object ReviewCoachStore {
    val revision = MutableStateFlow(0L)
    private val mutex = Mutex()
    private fun file(context: Context, key: String) = File(File(context.noBackupFilesDir, "review-coach"), key)

    suspend fun read(context: Context, key: String): String? = withContext(Dispatchers.IO) {
        runCatching { file(context, key).takeIf { it.isFile }?.readText() }.getOrNull()
    }

    suspend fun answer(
        context: Context,
        container: AiContainer,
        request: AiRequest,
        key: String?,
        auto: Boolean = false,
        force: Boolean = false,
        accept: ((String) -> Boolean)? = null,
    ): String =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (!force) key?.let { read(context, it) }?.let { return@withLock it }
                check(context.reviewCoachEnabled() && container.hasConfiguredProvider())
                if (auto) check(context.reviewCoachPrefs().getBoolean("auto", false))
                val settings = container.globalSettings()
                val preferred = settings.preferredProviderId.takeUnless { it == "auto" || it.isBlank() }
                // Avoid the live-game coach's tool loop, chat history, logging and cancellation queue.
                val router = AiRouter(container.registry, container.configStore, container.usage, NoopAiLogger)
                currentCoroutineContext().ensureActive()
                val response = router.chat(request, AiRouter.RouteOptions(
                    preferredProviderId = preferred, allowFallback = settings.allowFallback))
                currentCoroutineContext().ensureActive()
                val text = response.content.trim().take(16000)
                check(text.isNotEmpty() && response.toolCalls.isEmpty())
                if (key != null && (accept == null || accept(text))) {
                    runCatching {
                        val target = file(context, key)
                        val dir = requireNotNull(target.parentFile)
                        dir.mkdirs()
                        val temp = File.createTempFile("answer", ".tmp", dir)
                        try {
                            temp.writeText(text)
                            check(temp.renameTo(target))
                        } finally {
                            temp.delete()
                        }
                        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(256)?.forEach { it.delete() }
                        revision.value++
                    }
                }
                text
            }
        }
}

/** A failed optional cloud request must not fail a successful local review job. */
internal suspend fun autoReviewSummary(context: Context, container: AiContainer, record: ReviewRecord, points: Map<Int, ReviewPoint>) {
    try {
        withContext(Dispatchers.IO) {
            val prefs = context.reviewCoachPrefs()
            if (!prefs.getBoolean("auto", false) || !context.reviewCoachEnabled() || !container.hasConfiguredProvider()) return@withContext
            val request = reviewCoachRequest(
                record, points, null, prefs.getInt("level", 0), context.reviewCoachLanguage(),
                container.globalSettings().effectiveCustomPrompt(),
            )
                ?: return@withContext
            ReviewCoachStore.answer(context, container, request, reviewCoachKey(reviewId(record), request), auto = true)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Allow a manual retry, without logging the request or provider response.
    }
}
