package com.chuishui.katago

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chuishui.katago.go.BoardState
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.CheckBox
import io.github.composefluent.component.PillButton
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.component.TextField
import io.github.composefluent.surface.Card

@Composable
internal fun ReviewNotes(record: ReviewRecord, step: Int, seek: (Int) -> Unit) {
    val context = LocalContext.current
    val store = remember(record) { ReviewNotesStore.forRecord(context, record) }
    val revision by ReviewNotesRevision.revision.collectAsState()
    val notes = remember(store, revision) {
        mutableStateMapOf<Int, String>().apply { putAll(store.snapshot()) }
    }
    var preview by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<Int>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val board = remember(record) { BoardState(record.boardSize) }
    val blackLabel = stringResource(R.string.side_black)
    val whiteLabel = stringResource(R.string.side_white)
    val passLabel = stringResource(R.string.pass)
    val startLabel = stringResource(R.string.review_start)
    fun moveLabel(number: Int): String {
        if (number == 0) return startLabel
        val move = record.moves.getOrNull(number - 1) ?: return "#$number"
        val side = if (move.color == 'B') blackLabel else whiteLabel
        val point = if (move.pass) passLabel else board.toGtpCoord(move.vertex)
        return "$side $point"
    }
    fun toggle(number: Int, on: Boolean) {
        selected = if (on) selected + number else selected - number
    }
    LaunchedEffect(notes.size) {
        if (notes.isEmpty()) confirmDelete = false
        if (notes.size <= 1) {
            selecting = false
            selected = emptySet()
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("#$step", fontWeight = FontWeight.SemiBold, color = FluentTheme.colors.text.accent.primary)
        Text(stringResource(R.string.hub_private), style = FluentTheme.typography.caption, modifier = Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PillButton(selected = !preview, onSelectedChanged = { preview = false }) { Text(stringResource(R.string.note_edit)) }
        PillButton(selected = preview, onSelectedChanged = { preview = true }) { Text(stringResource(R.string.note_preview)) }
    }
    ReviewSwitch(
        target = preview,
        modifier = Modifier.fillMaxWidth(),
        vertical = true,
        scale = 0.97f,
        durationMs = 200,
        direction = { _, to -> if (to) 1 else -1 },
    ) { isPreview ->
        if (isPreview) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                val text = notes[step].orEmpty()
                if (text.isBlank()) {
                    Text(stringResource(R.string.note_empty_preview), modifier = Modifier.padding(12.dp),
                        style = FluentTheme.typography.caption, color = FluentTheme.colors.text.text.secondary)
                } else {
                    ReviewNoteMarkdown(text, modifier = Modifier.padding(12.dp))
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextField(
                    value = notes[step].orEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    placeholder = { Text(stringResource(R.string.note_placeholder)) },
                    onValueChange = { text ->
                        if (text.length <= ReviewNotesStore.MAX_LENGTH) {
                            if (text.isEmpty()) notes.remove(step) else notes[step] = text
                            store.save(step, text)
                        }
                    },
                )
                Text(
                    stringResource(R.string.note_markdown_hint) + " · ${notes[step].orEmpty().length}/${ReviewNotesStore.MAX_LENGTH}",
                    style = FluentTheme.typography.caption,
                    color = FluentTheme.colors.text.text.secondary,
                )
            }
        }
    }
    if (notes.isNotEmpty()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.note_saved_count, notes.size),
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.SemiBold,
            )
            if (notes.size > 1) {
                PillButton(selected = selecting, onSelectedChanged = {
                    selecting = it
                    if (!it) selected = emptySet()
                }) {
                    Text(stringResource(if (selecting) R.string.cancel else R.string.archive_select))
                }
            }
        }
        if (selecting) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val allSelected = selected.size == notes.size
                SubtleButton(onClick = { selected = if (allSelected) emptySet() else notes.keys.toSet() }) {
                    Text(stringResource(if (allSelected) R.string.note_ai_clear_selection else R.string.note_ai_select_all))
                }
                AccentButton(onClick = { confirmDelete = true }, disabled = selected.isEmpty()) {
                    Text(stringResource(R.string.delete) + " (${selected.size})")
                }
            }
        }
        notes.keys.sorted().forEach { number ->
            val checked = selecting && number in selected
            Card(
                onClick = {
                    if (selecting) toggle(number, number !in selected) else seek(number)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (selecting) {
                        CheckBox(checked, null, onCheckStateChange = { on -> toggle(number, on) })
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("#$number", color = FluentTheme.colors.text.accent.primary, fontWeight = FontWeight.SemiBold)
                            Text(moveLabel(number), style = FluentTheme.typography.caption,
                                color = FluentTheme.colors.text.text.secondary)
                        }
                        ReviewNoteMarkdown(notes[number].orEmpty(), style = FluentTheme.typography.caption, maxLines = 4)
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        val targets = selected
        FluentModalDialog(onDismiss = { confirmDelete = false }, title = stringResource(R.string.delete)) {
            Text(stringResource(R.string.note_delete_confirm, targets.size))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SubtleButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
                AccentButton(onClick = {
                    confirmDelete = false
                    selecting = false
                    selected = emptySet()
                    targets.forEach { notes.remove(it) }
                    store.remove(targets)
                }) { Text(stringResource(R.string.delete)) }
            }
        }
    }
}
