package com.chuishui.katago

import android.widget.Toast
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import io.github.composefluent.component.Button
import io.github.composefluent.component.PillButton
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.TextField
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chuishui.katago.go.BoardState
import com.chuishui.katago.save.GameSaveStore
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.CheckBox
import io.github.composefluent.component.ProgressRingSize
import io.github.composefluent.component.Text
import io.github.composefluent.surface.Card
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.DateFormat
import java.util.Date

internal data class ReviewRecord(
    val title: String,
    val boardSize: Int,
    val moves: List<BoardState.Move>,
    val blackWinrates: List<Float?> = emptyList(),
    val setup: List<BoardState.Move> = emptyList(),
    val komi: Double? = null,
    val rules: String? = null,
    val result: String? = null,
    val nextPlayer: Char? = null,
    val player: Char? = null,
    val branches: List<List<BoardState.Move>> = emptyList(),
    val instanceId: String? = null,
)

private fun InputStream.readSgf(): ReviewRecord {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        require(bytes.size() + n <= 2 * 1024 * 1024)
        bytes.write(buffer, 0, n)
    }
    return parseReviewSgf(bytes.toByteArray())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewLibrary(
    store: GameSaveStore, active: Boolean, archive: ReviewArchive, revision: Int,
    extras: @Composable () -> Unit, open: (ReviewRecord) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val currentActive by rememberUpdatedState(active)
    var busy by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var failure by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<ReviewArchiveEntry>?>(null) }
    var saves by remember { mutableStateOf<List<ReviewArchiveEntry>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var favorites by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ReviewArchiveEntry?>(null) }
    var imported by remember { mutableStateOf<ReviewRecord?>(null) }
    var exporting by remember { mutableStateOf<ReviewRecord?>(null) }
    val related = entries.orEmpty().filter { it.id in selected }
    fun runTask(message: Int = R.string.archive_error, block: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            try { block() } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = context.getString(message) + "\n" + (e.message ?: e.javaClass.simpleName)
                Toast.makeText(context, error, Toast.LENGTH_LONG).show()
            } finally { busy = false }
        }
    }
    fun archiveAndOpen(record: ReviewRecord) = runTask {
        val saved = withContext(Dispatchers.IO) { archive.save(record) }
        refresh++
        imported = null
        if (currentActive) open(saved)
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-go-sgf")) { uri ->
        val game = exporting
        exporting = null
        if (uri != null && game != null) runTask {
            withContext(Dispatchers.IO) {
                val bytes = exportReviewSgf(game).toByteArray()
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
            }
            Toast.makeText(context, R.string.archive_exported, Toast.LENGTH_SHORT).show()
        }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runTask(R.string.review_import_error) {
            imported = withContext(Dispatchers.IO) {
                requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readSgf() }
            }
        }
    }
    LaunchedEffect(active, revision, refresh) {
        if (!active) return@LaunchedEffect
        failure = null
        try {
            var damaged = 0
            saves = withContext(Dispatchers.IO) {
                val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                store.list().mapNotNull { game ->
                    val n = game.boardSize
                    if (n !in listOf(9, 13, 19) || game.moves.size > 2000 || game.moves.any {
                            it.color !in "BW" || (!it.pass && it.vertex !in 0 until n * n)
                        } || ReviewTimeline(n, game.moves, emptyList()).gameLength != game.moves.size) {
                        damaged++
                        return@mapNotNull null
                    }
                    val timestamp = game.file.lastModified()
                    val record = ReviewRecord(date.format(Date(timestamp)), n, game.moves, game.blackWinrates,
                        instanceId = "checkpoint-${game.file.nameWithoutExtension}",
                        player = when (game.engineColor) { 'B' -> 'W'; 'W' -> 'B'; else -> null })
                    ReviewArchiveEntry(record, timestamp, id = game.file.name)
                }
            }
            entries = withContext(Dispatchers.IO) { archive.entries { damaged++ } }
            if (damaged > 0) failure = context.getString(R.string.review_bad_save) + " ($damaged)"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = context.getString(R.string.archive_error) + "\n" + (e.message ?: e.javaClass.simpleName)
        }
    }
    fun matches(entry: ReviewArchiveEntry) = entry.record.title.contains(query.trim(), ignoreCase = true)
    val visible = entries.orEmpty().filter { (!favorites || it.favorite) && matches(it) }
    val sections = if (selecting || favorites) emptyList() else listOf(false, true).map { auto ->
        auto to saves.filter { it.id.startsWith("auto_") == auto && matches(it) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 16.dp + LocalBottomBarHeight.current),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tab_review), style = FluentTheme.typography.title, modifier = Modifier.weight(1f))
                AccentButton(onClick = { importPicker.launch(arrayOf("*/*")) }, disabled = busy) {
                    Text(stringResource(R.string.review_import))
                }
            }
        }
        item { extras() }
        item {
            TextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.archive_search)) })
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PillButton(selected = favorites, onSelectedChanged = { favorites = !favorites }) { Text(stringResource(R.string.archive_favorites)) }
                PillButton(selected = selecting, onSelectedChanged = { selecting = !selecting; selected = emptySet() }) {
                    Text(stringResource(if (selecting) R.string.cancel else R.string.archive_select))
                }
                if (selecting) AccentButton(onClick = {
                    confirmDelete = true
                }, disabled = busy || related.isEmpty()) { Text(stringResource(R.string.archive_delete, related.size)) }
            }
        }
        item { Text(stringResource(R.string.archive_title, visible.size), fontWeight = FontWeight.SemiBold) }
        failure?.let { message -> item { Text(message); Button(onClick = { refresh++ }) { Text(stringResource(R.string.action_refresh)) } } }
        if (entries == null && failure == null) item {
            Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                FluentLoadingIndicator(
                    message = stringResource(R.string.review_loading),
                    size = ProgressRingSize.Large,
                    vertical = true,
                )
            }
        }
        if (entries != null && visible.isEmpty() && sections.all { it.second.isEmpty() }) item { Text(stringResource(R.string.no_saved_game)) }
        items(visible, key = { it.id }) { entry ->
            ArchiveTile(entry, busy, if (selecting) entry.id in selected else null, if (selecting) null else ({ editing = entry })) {
                if (!selecting) open(entry.record)
                else selected = if (entry.id in selected) selected - entry.id else selected + entry.id
            }
        }
        for ((auto, group) in sections) {
            if (group.isEmpty()) continue
            item { Text(stringResource(if (auto) R.string.auto_saves_count else R.string.manual_saves_count,
                group.size), Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold) }
            items(group, key = { it.id }) { entry -> ArchiveTile(entry, busy, null, null) { archiveAndOpen(entry.record) } }
        }
    }
    if (!active) return
    imported?.let { game ->
        FluentModalDialog(onDismiss = { imported = null }, title = stringResource(R.string.review_import)) {
            Text(game.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            var side by remember(game) { mutableStateOf<Char?>(null) }
            PlayerSide(side) { side = it }
            AccentButton(onClick = { archiveAndOpen(game.copy(player = side)) }, disabled = busy) { Text(stringResource(R.string.archive_open)) }
        }
    }
    editing?.let { entry ->
        FluentModalDialog(onDismiss = { editing = null }, title = stringResource(R.string.archive_edit)) {
            var title by remember(entry) { mutableStateOf(entry.record.title) }
            var side by remember(entry) { mutableStateOf(entry.record.player) }
            var favorite by remember(entry) { mutableStateOf(entry.favorite) }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(value = title, onValueChange = { title = it.take(160) }, modifier = Modifier.fillMaxWidth())
                PlayerSide(side) { side = it }
                PillButton(selected = favorite, onSelectedChanged = { favorite = !favorite }) { Text(stringResource(R.string.archive_favorites)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        exporting = entry.record.copy(title = title.trim())
                        exportPicker.launch(title.trim().replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").take(64) + ".sgf")
                    }, disabled = busy || title.isBlank()) { Text(stringResource(R.string.archive_export)) }
                    AccentButton(onClick = {
                        val updated = entry.copy(record = entry.record.copy(title = title.trim(), player = side), favorite = favorite)
                        runTask {
                            withContext(Dispatchers.IO) { archive.edit(updated) }
                            refresh++
                            editing = null
                        }
                    }, disabled = busy || title.isBlank()) { Text(stringResource(R.string.save_game)) }
                }
            }
        }
    }
    if (confirmDelete) FluentModalDialog(onDismiss = { confirmDelete = false }, title = stringResource(R.string.delete)) {
        Text(stringResource(R.string.archive_delete_confirm, related.size))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            SubtleButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            AccentButton(onClick = {
                confirmDelete = false
                runTask {
                    val ids = related.map { it.id }
                    val removed = withContext(Dispatchers.IO) { archive.delete(ids) }
                    refresh++
                    selecting = false
                    selected = emptySet()
                    Toast.makeText(context, context.getString(R.string.archive_deleted, removed), Toast.LENGTH_SHORT).show()
                }
            }) { Text(stringResource(R.string.delete)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerSide(selected: Char?, change: (Char?) -> Unit) {
    Text(stringResource(R.string.archive_player), modifier = Modifier.padding(vertical = 8.dp))
    FlowRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((side, label) in listOf('B' to R.string.side_black, 'W' to R.string.side_white, null to R.string.archive_neither)) {
            PillButton(selected = side == selected, onSelectedChanged = { change(side) }) { Text(stringResource(label)) }
        }
    }
}

@Composable
private fun ArchiveTile(entry: ReviewArchiveEntry, busy: Boolean, checked: Boolean?, edit: (() -> Unit)?, click: () -> Unit) {
    val game = entry.record
    val size = game.boardSize
    Card(Modifier.fillMaxWidth().clickable(enabled = !busy, onClick = click)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (checked != null) CheckBox(checked, null, onCheckStateChange = { _ -> click() })
            BoardThumbnail(size, game.moves, setup = game.setup)
            Column(Modifier.weight(1f)) {
                Text((if (entry.favorite) "★ " else "") + game.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val side = when (game.player) { 'B' -> R.string.side_black; 'W' -> R.string.side_white; else -> R.string.archive_neither }
                Text(stringResource(R.string.save_item, "$size × $size", game.moves.size, game.result ?: stringResource(side)),
                    style = FluentTheme.typography.caption, color = FluentTheme.colors.text.text.secondary)
            }
            if (edit != null) SubtleButton(onClick = edit, disabled = busy) { Text("•••") }
        }
    }
}
