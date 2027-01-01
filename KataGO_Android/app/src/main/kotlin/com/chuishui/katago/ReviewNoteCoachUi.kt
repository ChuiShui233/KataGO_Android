package com.chuishui.katago

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chuishui.katago.ai.AiContainer
import com.chuishui.katago.go.BoardState
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Button
import io.github.composefluent.component.CheckBox
import io.github.composefluent.component.PillButton
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.surface.Card
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewNoteCoachTool(
    container: AiContainer,
    record: ReviewRecord,
    points: Map<Int, ReviewPoint>,
    session: ReviewAiSession,
) {
    val context = LocalContext.current
    val state = session.notes
    val scope = session.scope
    val store = remember(record) { ReviewNotesStore.forRecord(context, record) }
    val revision by ReviewNotesRevision.revision.collectAsState()
    val keyTargets = remember(record, points) { reviewNoteTargets(record, points, ReviewNoteScope.KEY_MOVES) }
    val allTargets = remember(record, points) { reviewNoteTargets(record, points, ReviewNoteScope.ALL_MOVES) }
    val analyzed = allTargets.isNotEmpty()
    val defaultScope = if (keyTargets.isNotEmpty() || allTargets.isEmpty()) ReviewNoteScope.KEY_MOVES else ReviewNoteScope.ALL_MOVES
    val selectedScope = state.noteScope ?: defaultScope
    val targets = if (selectedScope == ReviewNoteScope.KEY_MOVES) keyTargets else allTargets
    var confirmSend by remember { mutableStateOf(false) }
    var forceNext by remember { mutableStateOf(false) }

    val board = remember(record) { BoardState(record.boardSize) }
    val blackLabel = stringResource(R.string.side_black)
    val whiteLabel = stringResource(R.string.side_white)
    val passLabel = stringResource(R.string.pass)
    fun moveLabel(step: Int): String {
        val move = record.moves.getOrNull(step - 1) ?: return "#$step"
        val side = if (move.color == 'B') blackLabel else whiteLabel
        val point = if (move.pass) passLabel else board.toGtpCoord(move.vertex)
        return "$side $point"
    }

    fun startGeneration(force: Boolean) {
        if (state.running || targets.isEmpty()) return
        val chosenScope = selectedScope
        val chosenTargets = targets.toList()
        val chosenPoints = points.toMap()
        val language = context.reviewCoachLanguage()
        val customPrompt = container.globalSettings().effectiveCustomPrompt()
        val appContext = context.applicationContext
        state.errorRes = null
        state.previewOpen = false
        state.requested = chosenTargets.size
        state.progress = null
        state.running = true
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val merged = mutableListOf<ReviewNoteSuggestion>()
                val batches = reviewNoteBatches(chosenTargets, reviewNoteBatchSize(chosenScope))
                for ((index, batch) in batches.withIndex()) {
                    state.progress = (index + 1) to batches.size
                    val request = reviewNoteRequest(record, chosenPoints, batch, chosenScope, language, customPrompt)
                    val key = reviewCoachKey(reviewId(record), request)
                    val raw = ReviewCoachStore.answer(
                        context = appContext,
                        container = container,
                        request = request,
                        key = key,
                        force = force,
                        accept = { text -> runCatching { parseReviewNoteSuggestions(text, batch).isNotEmpty() }.getOrDefault(false) },
                    )
                    merged += parseReviewNoteSuggestions(raw, batch)
                }
                val finalSuggestions = merged.distinctBy { it.step }.sortedBy { it.step }
                if (finalSuggestions.isEmpty()) {
                    state.errorRes = R.string.note_ai_invalid_response
                } else {
                    state.selected = finalSuggestions.map { it.step }.toSet()
                    state.suggestions = finalSuggestions
                    state.previewOpen = true
                    state.hasGenerated = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.errorRes = if (e is IllegalArgumentException) R.string.note_ai_invalid_response else R.string.rc_error
            } finally {
                if (state.job === coroutineContext[Job]) {
                    state.job = null
                    state.running = false
                    state.progress = null
                }
            }
        }
        state.job = job
        job.start()
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.note_ai_title), fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.note_ai_subtitle), style = FluentTheme.typography.caption,
            color = FluentTheme.colors.text.text.secondary)
        if (!analyzed) {
            Text(stringResource(R.string.note_ai_need_full), style = FluentTheme.typography.caption,
                color = FluentTheme.colors.text.text.secondary)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PillButton(selected = selectedScope == ReviewNoteScope.KEY_MOVES, onSelectedChanged = { state.noteScope = ReviewNoteScope.KEY_MOVES }) {
                    Text(stringResource(R.string.note_ai_scope_key, keyTargets.size))
                }
                PillButton(selected = selectedScope == ReviewNoteScope.ALL_MOVES, onSelectedChanged = { state.noteScope = ReviewNoteScope.ALL_MOVES }) {
                    Text(stringResource(R.string.note_ai_scope_all, allTargets.size))
                }
            }
            if (selectedScope == ReviewNoteScope.KEY_MOVES && keyTargets.isEmpty()) {
                Text(stringResource(R.string.note_ai_no_key), style = FluentTheme.typography.caption,
                    color = FluentTheme.colors.text.text.secondary)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { forceNext = false; confirmSend = true }, disabled = state.running || targets.isEmpty()) {
                    Text(stringResource(if (state.running) R.string.note_ai_generating else R.string.note_ai_generate))
                }
                if (!state.running && (state.hasGenerated || state.suggestions != null)) {
                    Button(onClick = { forceNext = true; confirmSend = true }, disabled = targets.isEmpty()) {
                        Text(stringResource(R.string.note_ai_regenerate))
                    }
                }
                val previous = state.suggestions
                if (!state.running && previous != null && !state.previewOpen) {
                    SubtleButton(onClick = { state.previewOpen = true }) {
                        Text(stringResource(R.string.note_ai_view, previous.size))
                    }
                }
                if (state.running) {
                    SubtleButton(onClick = { state.job?.cancel() }) { Text(stringResource(R.string.cancel)) }
                    state.progress?.let { (index, total) ->
                        Text(stringResource(R.string.note_ai_progress, index, total), style = FluentTheme.typography.caption)
                    }
                }
            }
        }
        state.errorRes?.let { error ->
            Text(stringResource(error), style = FluentTheme.typography.caption,
                color = FluentTheme.colors.text.text.secondary)
        }
    }

    if (confirmSend) {
        FluentModalDialog(onDismiss = { confirmSend = false }, title = stringResource(R.string.note_ai_title)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.note_ai_consent))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    Button(onClick = { confirmSend = false }) { Text(stringResource(R.string.cancel)) }
                    AccentButton(onClick = {
                        confirmSend = false
                        startGeneration(force = forceNext)
                    }) { Text(stringResource(R.string.confirm)) }
                }
            }
        }
    }

    val draft = state.suggestions
    if (state.previewOpen && draft != null) {
        val existing = remember(draft, revision) { store.snapshot() }
        FluentModalDialog(onDismiss = { state.previewOpen = false }, title = stringResource(R.string.note_ai_preview_title)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.note_ai_preview_hint), style = FluentTheme.typography.caption)
                if (draft.size < state.requested) {
                    Text(stringResource(R.string.note_ai_partial, draft.size, state.requested), style = FluentTheme.typography.caption,
                        color = FluentTheme.colors.text.text.secondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubtleButton(onClick = { state.selected = draft.map { it.step }.toSet() }) { Text(stringResource(R.string.note_ai_select_all)) }
                    SubtleButton(onClick = { state.selected = emptySet() }) { Text(stringResource(R.string.note_ai_clear_selection)) }
                    Text("${state.selected.size} / ${draft.size}", modifier = Modifier.weight(1f), style = FluentTheme.typography.caption)
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(draft, key = { it.step }) { suggestion ->
                        val checked = suggestion.step in state.selected
                        val hasExisting = !existing[suggestion.step].isNullOrBlank()
                        Card(
                            Modifier.fillMaxWidth().toggleable(
                                value = checked,
                                role = Role.Checkbox,
                                onValueChange = { on ->
                                    state.selected = if (on) state.selected + suggestion.step else state.selected - suggestion.step
                                },
                            ),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CheckBox(
                                        checked,
                                        null,
                                        onCheckStateChange = { on ->
                                            state.selected = if (on) state.selected + suggestion.step else state.selected - suggestion.step
                                        },
                                    )
                                    Text("#${suggestion.step} ${moveLabel(suggestion.step)}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    if (hasExisting) {
                                        Text(stringResource(R.string.note_ai_will_append), style = FluentTheme.typography.caption,
                                            color = FluentTheme.colors.text.text.secondary)
                                    }
                                }
                                ReviewNoteMarkdown(suggestion.markdown, style = FluentTheme.typography.caption, maxLines = 6)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { state.previewOpen = false }) { Text(stringResource(R.string.cancel)) }
                    AccentButton(
                        onClick = {
                            val chosen = draft.filter { it.step in state.selected }.associate { it.step to it.markdown }
                            val result = store.appendAiNotes(chosen, context.getString(R.string.note_ai_section))
                            state.previewOpen = false
                            state.suggestions = null
                            state.selected = emptySet()
                            val message = if (result.added > 0) context.getString(R.string.note_ai_added, result.added)
                            else context.getString(R.string.note_ai_nothing_added)
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        },
                        disabled = state.selected.isEmpty(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(
                            if (state.selected.size == draft.size) R.string.note_ai_add_all else R.string.note_ai_add_selected,
                            state.selected.size,
                        ))
                    }
                }
            }
        }
    }
}
