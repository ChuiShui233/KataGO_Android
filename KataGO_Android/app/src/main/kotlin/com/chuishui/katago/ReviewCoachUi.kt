package com.chuishui.katago

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chuishui.katago.ai.AiContainer
import com.chuishui.katago.ai.model.AiChatMessage
import com.chuishui.katago.ai.model.AiRequest
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Button
import io.github.composefluent.component.ComboBox
import io.github.composefluent.component.PillButton
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Switcher
import io.github.composefluent.component.Text
import io.github.composefluent.component.TextField
import io.github.composefluent.surface.Card
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

@Composable
private fun ReviewConsent(auto: Boolean, dismiss: () -> Unit, accept: () -> Unit) {
    FluentModalDialog(onDismiss = dismiss, title = stringResource(R.string.rc_title)) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(if (auto) R.string.rc_auto_consent else R.string.rc_consent))
            Text(stringResource(R.string.rc_privacy))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                SubtleButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
                AccentButton(onClick = accept) { Text(stringResource(R.string.confirm)) }
            }
        }
    }
}

@Composable
internal fun ReviewCoachSettings() {
    val prefs = LocalContext.current.reviewCoachPrefs()
    var level by remember { mutableIntStateOf(prefs.getInt("level", 0).coerceIn(0, 3)) }
    var auto by remember { mutableStateOf(prefs.getBoolean("auto", false)) }
    var confirming by remember { mutableStateOf(false) }
    fun setAuto(value: Boolean) {
        auto = value
        prefs.edit().putBoolean("auto", value).apply()
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.rc_title), fontWeight = FontWeight.SemiBold)
        ComboBox(header = stringResource(R.string.rc_level), items = stringArrayResource(R.array.rc_levels).toList(),
            selected = level, onSelectionChange = { index, _ ->
                level = index
                prefs.edit().putInt("level", index).apply()
            })
        Switcher(checked = auto, text = stringResource(R.string.rc_auto), onCheckStateChange = {
            if (it) confirming = true else setAuto(false)
        })
        Text(stringResource(R.string.rc_privacy), style = FluentTheme.typography.caption)
        Text(stringResource(R.string.rc_custom_prompt_hint), style = FluentTheme.typography.caption)
    }
    if (confirming) ReviewConsent(true, { confirming = false }) { confirming = false; setAuto(true) }
}

@Composable
internal fun ReviewCoachPanel(
    container: AiContainer,
    record: ReviewRecord,
    points: Map<Int, ReviewPoint>,
    step: Int,
    session: ReviewAiSession,
    loading: Boolean = false,
) {
    val context = LocalContext.current
    val lang = context.reviewCoachLanguage()
    val level = context.reviewCoachPrefs().getInt("level", 0)
    val id = remember(record) { reviewId(record) }
    val customPrompt = container.globalSettings().effectiveCustomPrompt()
    val configured by produceState(false, container, id) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.reviewCoachEnabled() && container.hasConfiguredProvider() && container.providerIds().any {
                container.config(it).enabled && container.configStore.hasKey(it)
            } }.getOrDefault(false)
        }
    }
    var summary by remember(id) { mutableStateOf(false) }
    val cursor = if (summary) null else step
    // Don't send or recalculate an incomplete whole-game report during sequential analysis.
    val samples = if (summary) {
        if (points.size >= record.moves.size + 1) points.toMap() else emptyMap()
    } else listOf(step - 1, step).mapNotNull { i -> points[i]?.let { i to it } }.toMap()
    val request = remember(record, samples, cursor, level, lang, customPrompt) {
        reviewCoachRequest(record, samples, cursor, level, lang, customPrompt)
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.rc_title), fontWeight = FontWeight.SemiBold)
            if (!loading) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillButton(selected = !summary, onSelectedChanged = { summary = false }) { Text(stringResource(R.string.rc_move)) }
                    PillButton(selected = summary, onSelectedChanged = { summary = true }) { Text(stringResource(R.string.rc_summary)) }
                }
                if (!configured) Text(stringResource(R.string.rc_setup), style = FluentTheme.typography.caption)
                ReviewConversation(container, configured, request, id, summary, session)
                if (configured) {
                    Spacer(Modifier.height(4.dp))
                    ReviewNoteCoachTool(container, record, points, session)
                }
            }
        }
    }
}

@Composable
private fun ReviewConversation(
    container: AiContainer,
    configured: Boolean,
    request: AiRequest?,
    id: String,
    summary: Boolean,
    session: ReviewAiSession,
) {
    val context = LocalContext.current
    val state = session.conversation
    val scope = session.scope
    val cacheKey = remember(request) { request?.let { reviewCoachKey(id, it) } }
    val revision by ReviewCoachStore.revision.collectAsState()
    // The conversation state lives in the session, not in this composition, so leaving the
    // AI coach tab keeps running requests alive and restores answers, chat and questions.
    // Only a different request (step/summary change) resets it; reloading cached text on
    // revision changes never tears the card down.
    LaunchedEffect(cacheKey, revision) {
        if (cacheKey == null) {
            if (state.cacheKey != null) state.reset(null)
            state.loaded = true
            return@LaunchedEffect
        }
        if (state.cacheKey != cacheKey) state.reset(cacheKey)
        if (!state.loaded) {
            val loaded = ReviewCoachStore.read(context, cacheKey)
            if (loaded != null || state.answer == null) state.answer = loaded
            state.loaded = true
        } else if (!state.running) {
            val loaded = ReviewCoachStore.read(context, cacheKey)
            if (loaded != null && loaded != state.answer) state.answer = loaded
        }
    }
    if (request == null) {
        Text(stringResource(if (summary) R.string.rc_need_all else R.string.rc_need_move))
        return
    }
    state.answer?.let { ReviewNoteMarkdown(it) }
    state.history.forEach { message ->
        if (message.role == "user") Text(message.content, fontWeight = FontWeight.SemiBold)
        else ReviewNoteMarkdown(message.content)
    }
    if (state.failed) Text(stringResource(R.string.rc_error))
    if (state.running) {
        Text(stringResource(R.string.ai_analyzing))
        SubtleButton(onClick = { state.task?.cancel() }) { Text(stringResource(R.string.cancel)) }
    } else if (state.loaded && configured) {
        if (state.answer == null) Button(onClick = { state.pending = "" }) { Text(stringResource(R.string.rc_generate)) }
        if (!summary) {
            TextField(value = state.question, onValueChange = { state.question = it.take(800) }, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.ai_ask_placeholder)) })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { state.pending = state.question.trim() }, disabled = state.question.isBlank()) { Text(stringResource(R.string.send)) }
                if (state.history.isNotEmpty()) SubtleButton(onClick = { state.history = emptyList() }) { Text(stringResource(R.string.ai_clear_chat)) }
            }
        }
    }
    state.pending?.let { query ->
        ReviewConsent(false, { state.pending = null }) {
            state.pending = null
            state.failed = false
            state.running = true
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    val followUp = query.isNotEmpty()
                    val input = if (!followUp) request else request.reviewFollowUp(query, state.answer, state.history)
                    val text = ReviewCoachStore.answer(context.applicationContext, container, input, if (followUp) null else cacheKey)
                    if (!followUp) state.answer = text else {
                        state.history = (state.history + AiChatMessage("user", query) + AiChatMessage("assistant", text)).takeLast(12)
                        state.question = ""
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    state.failed = true
                } finally {
                    if (state.task === coroutineContext[Job]) {
                        state.task = null
                        state.running = false
                    }
                }
            }
            state.task = job
            job.start()
        }
    }
}
