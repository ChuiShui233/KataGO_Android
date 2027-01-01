package com.chuishui.katago

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chuishui.katago.ai.AiContainer
import com.chuishui.katago.go.BoardState
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Button
import io.github.composefluent.component.ComboBox
import io.github.composefluent.component.PillButton
import io.github.composefluent.component.ProgressRingSize
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.component.TextField
import io.github.composefluent.surface.Card
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat

/** Duration of the review slide-out transition before the workspace is dismissed. */
private const val REVIEW_EXIT_MS = 240L

internal fun reviewSteps(cursor: Int, length: Int, all: Boolean, cached: Set<Int>): List<Int> {
    require(cursor in 0..length)
    val range = if (all) 0..length else maxOf(0, cursor - 1)..cursor
    return range.filterNot { it in cached }
}

internal fun ReviewRecord.branch(index: Int): ReviewRecord {
    if (index == 0) return this
    val path = branches[index - 1]
    val common = moves.indices.firstOrNull { i -> path.getOrNull(i) != moves[i] } ?: moves.size
    // The game result, later winrates and the player's personal statistics belong to the played line.
    return copy(moves = path, branches = emptyList(), blackWinrates = blackWinrates.take(common + 1),
        result = null, player = null, nextPlayer = path.firstOrNull()?.color ?: nextPlayer)
}

internal fun trainingContinuation(record: ReviewRecord, step: Int, move: String): ReviewRecord? {
    val color = record.moves.getOrNull(step)?.color ?: return null
    if (record.player != color) return null
    val board = BoardState(record.boardSize)
    for (stone in record.setup) board.grid[stone.vertex] = stone.color
    for (m in record.moves.take(step)) board.forcePlay(m.vertex, m.color, m.pass)
    val vertex = board.fromGtpCoord(move) ?: return null
    if (board.moves.size != step || !board.play(vertex, color, vertex < 0)) return null
    return record.copy(moves = board.moves.toList(), branches = emptyList(), result = null,
        blackWinrates = emptyList(), instanceId = null)
}

@Composable
internal fun ReviewWorkspace(
    game: ReviewRecord, models: List<File>, queue: ReviewQueue, ai: AiContainer,
    initialStep: Int?, close: () -> Unit,
) {
    var branch by remember(game) { mutableIntStateOf(0) }
    val record = remember(game, branch) { game.branch(branch) }
    val aiScope = rememberCoroutineScope()
    val aiSession = remember(record) { ReviewAiSession(aiScope) }
    DisposableEffect(aiSession) { onDispose { aiSession.cancel() } }
    // Keep the workspace composed long enough to play the slide-out transition before closing.
    var visible by remember(game) { mutableStateOf(true) }
    val exitScope = rememberCoroutineScope()
    val exit: () -> Unit = {
        if (visible) {
            visible = false
            exitScope.launch {
                delay(REVIEW_EXIT_MS)
                close()
            }
        }
    }
    BackHandler(enabled = !visible) { /* swallow back while sliding out */ }
    key(record) {
        var model by remember { mutableStateOf<File?>(null) }
        var budget by remember { mutableStateOf("64") }
        var ready by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            val last = queue.latestConfig(record)
            model = last?.first ?: models.firstOrNull()
            budget = (last?.second ?: 64).toString()
            ready = true
        }
        val visits = budget.toIntOrNull()?.takeIf { it in 32..10000 }
        val pointsState = rememberReviewPoints(queue, record, model.takeIf { visits != null }, visits ?: 64)
        val points = pointsState.points
        val loading = !ready || !pointsState.loaded
        val length = record.moves.size
        val rates = List(length + 1) { points[it]?.blackRate ?: record.blackWinrates.getOrNull(it) }
        val critical = reviewDiagnostics(record, points).filter { it.severity >= 3 }.mapTo(mutableSetOf()) { it.step }
        val panels = linkedMapOf<String, @Composable (Int, (Int) -> Unit) -> Unit>()
        panels[stringResource(R.string.hub_report)] = { _, seek ->
            if (!loading) ReviewReport(record, points, seek)
        }
        panels[stringResource(R.string.hub_coach)] = { cursor, _ ->
            ReviewCoachPanel(ai, record, points, cursor, aiSession, loading)
        }
        panels[stringResource(R.string.hub_notes)] = { cursor, seek -> ReviewNotes(record, cursor, seek) }
        if (game.branches.isNotEmpty()) {
            panels[stringResource(R.string.hub_branches)] = { _, _ ->
                (0..game.branches.size).forEach { index ->
                    val label = if (index == 0) stringResource(R.string.hub_mainline) else {
                        val moves = game.branches[index - 1]
                        val first = moves.indices.firstOrNull { moves[it] != game.moves.getOrNull(it) }
                        "#$index · ${first?.plus(1) ?: moves.size} → ${moves.size}"
                    }
                    PillButton(selected = branch == index, onSelectedChanged = { branch = index }) { Text(label) }
                }
            }
        }
        GameReviewScreen(visible, record.boardSize, record.moves, rates, emptyList(), record, points,
            critical = critical, initialStep = if (branch == 0) initialStep else null, extraPanels = panels,
            analysisPanel = { cursor, seek ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.review_meta, record.boardSize, record.komi.toString(), record.rules.orEmpty()) +
                            (record.result?.let { " · $it" } ?: ""), style = FluentTheme.typography.caption)
                        CurrentPosition(record, points, cursor, seek)
                        Text(stringResource(R.string.review_progress, points.size, length + 1), fontWeight = FontWeight.SemiBold)
                        if (ready) {
                            AnalysisOptions(models, model, budget, { model = it }, { budget = it })
                            val selected = model
                            if (selected != null && selected in models && visits != null) {
                                AnalysisActions(record, queue, selected, visits, cursor, points.keys)
                            }
                        }
                    }
                }
                ReviewQueuePanel(queue, record)
            }, onBack = exit)
    }
}

@Composable
private fun CurrentPosition(record: ReviewRecord, points: Map<Int, ReviewPoint>, step: Int, seek: (Int) -> Unit) {
    val point = points[step] ?: return
    val percent = remember { NumberFormat.getPercentInstance().apply { maximumFractionDigits = 1 } }
    val actual = record.moves.getOrNull(step - 1)
    val before = points[step - 1]
    if (actual != null && before != null) {
        val loss = reviewLoss(before, point, actual.color)
        val coordinate = if (actual.pass) stringResource(R.string.pass) else BoardState(record.boardSize).toGtpCoord(actual.vertex)
        val recommended = reviewBestMove(before) ?: "—"
        SubtleButton(onClick = { seek(step - 1) }) {
            Text("#$step  $coordinate · " + stringResource(R.string.review_best, recommended) +
                (loss?.let { " · −${percent.format(it)}" } ?: ""))
        }
    }
    Text(stringResource(R.string.review_current) + " · " + stringResource(R.string.review_budget, point.visits))
    point.blackLead?.let { Text(stringResource(R.string.review_lead, it)) }
    Text(stringResource(R.string.review_black_rate) + " · " + percent.format(point.blackRate))
    point.candidates.forEachIndexed { index, c ->
        Text("${index + 1}. ${c.move}   ${percent.format(c.blackRate)}   " +
            (c.blackLead?.let { stringResource(R.string.review_lead, it) } ?: "—") + "   · ${c.visits}",
            color = if (index == 0) FluentTheme.colors.text.accent.primary else FluentTheme.colors.text.text.secondary)
    }
}

@Composable
private fun AnalysisOptions(models: List<File>, selected: File?, budget: String, select: (File) -> Unit, setBudget: (String) -> Unit) {
    if (models.isEmpty()) {
        Text(stringResource(R.string.models_empty))
        return
    }
    ComboBox(items = models.map { it.name }, selected = models.indexOf(selected).takeIf { it >= 0 },
        placeholder = stringResource(R.string.models_title), onSelectionChange = { i, _ -> select(models[i]) })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (n in listOf("64", "256", "1024")) PillButton(selected = budget == n,
            onSelectedChanged = { setBudget(n) }) { Text(n) }
    }
    Text(stringResource(R.string.visits_label) + " · 32–10000 · ≤30 s", style = FluentTheme.typography.caption)
    TextField(value = budget, onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) setBudget(it) },
        modifier = Modifier.fillMaxWidth())
}

@Composable
private fun rememberNotify(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            val prefs = context.getSharedPreferences("review_notifications", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("asked", false)) {
                prefs.edit().putBoolean("asked", true).apply()
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnalysisActions(record: ReviewRecord, queue: ReviewQueue, model: File, visits: Int,
                            step: Int, cached: Set<Int>) {
    val notify = rememberNotify()
    var confirm by remember { mutableStateOf(false) }
    fun start(all: Boolean, force: Boolean = false) {
        val steps = reviewSteps(step, record.moves.size, all, if (force) emptySet() else cached)
        if (steps.isNotEmpty()) {
            queue.enqueue(record, model, visits, steps, force)
            notify()
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = { start(false, force = reviewSteps(step, record.moves.size, false, cached).isEmpty()) }) {
            Text(stringResource(if (step == 0) R.string.review_current else R.string.review_single))
        }
        if (cached.size <= record.moves.size) AccentButton(onClick = { start(true) }) { Text(stringResource(R.string.review_all)) }
        if (cached.isNotEmpty()) SubtleButton(onClick = { confirm = true }) { Text(stringResource(R.string.hub_redo)) }
    }
    if (confirm) FluentModalDialog(onDismiss = { confirm = false }, title = stringResource(R.string.hub_redo)) {
        Text(stringResource(R.string.hub_redo_hint))
        Row {
            Button(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) }
            AccentButton(onClick = { confirm = false; start(true, true) }) { Text(stringResource(R.string.hub_redo)) }
        }
    }
}

@Composable
internal fun ReviewHub(queue: ReviewQueue, onTraining: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onTraining) { Text(stringResource(R.string.hub_training)) }
        ReviewQueuePanel(queue)
    }
}

@Composable
internal fun TrainingHost(archive: ReviewArchive, queue: ReviewQueue, open: (ReviewRecord, Int) -> Unit,
                          verify: suspend (ReviewRecord, Int, String) -> ReviewPoint?, back: () -> Unit) {
    var data by remember { mutableStateOf<List<TrainingGame>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(archive) {
        try {
            data = withContext(Dispatchers.IO) {
                archive.history().mapNotNull { record ->
                    val points = queue.best(record)
                    // Diagnose while ownership is available, then retain only pre-mistake values.
                    val game = trainingGames(listOf(record to points)).singleOrNull() ?: return@mapNotNull null
                    val compact = game.moves.filter { it.severity >= 2 }.associate { d ->
                        val i = d.step - 1
                        i to points.getValue(i).copy(ownership = emptyList())
                    }
                    TrainingGame(game.id, record, compact, game.moves)
                }
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = e.message ?: e.javaClass.simpleName }
    }
    val games = data
    if (games == null) {
        androidx.activity.compose.BackHandler(onBack = back)
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            Button(onClick = back) { Text(stringResource(R.string.back)) }
            if (error != null) Text(error.orEmpty()) else Box(
                Modifier.fillMaxWidth().padding(top = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                FluentLoadingIndicator(
                    message = stringResource(R.string.review_loading),
                    size = ProgressRingSize.Large,
                    vertical = true,
                )
            }
        }
    } else ReviewTraining(games, open, verify, back)
}
