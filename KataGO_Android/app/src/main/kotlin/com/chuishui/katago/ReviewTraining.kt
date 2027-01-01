package com.chuishui.katago

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.Button
import io.github.composefluent.component.PillButton
import io.github.composefluent.component.ProgressRingSize
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.surface.Card
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.atomic.AtomicReference

private data class TrainingCollection(val games: List<TrainingGame>, val questions: List<TrainingQuestion>)

@Composable
internal fun ReviewTraining(
    games: List<TrainingGame>,
    open: (ReviewRecord, Int) -> Unit,
    verify: suspend (ReviewRecord, Int, String) -> ReviewPoint?,
    back: () -> Unit,
) {
    val context = LocalContext.current
    // Training favorites and answer history live on external storage; the old
    // SharedPreferences store is only read once for migration.
    val store = remember { TrainingStore(context) }
    val legacyPrefs = remember { context.getSharedPreferences("review_training_v1", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val saveMutex = remember { Mutex() }
    val latest = remember { AtomicReference(TrainingData()) }
    var favorites by remember { mutableStateOf(emptySet<String>()) }
    var attempts by remember { mutableStateOf<List<TrainingAttempt>>(emptyList()) }
    var collection by remember { mutableStateOf<TrainingCollection?>(null) }
    var current by remember { mutableStateOf<TrainingQuestion?>(null) }
    fun persist() {
        latest.set(TrainingData(favorites, attempts))
        scope.launch(Dispatchers.IO) {
            saveMutex.withLock { runCatching { store.save(latest.get()) } }
        }
    }
    LaunchedEffect(games) {
        val loaded = withContext(Dispatchers.Default) {
            TrainingCollection(games, trainingQuestions(games))
        }
        if (collection == null) {
            val data = withContext(Dispatchers.IO) { loadTrainingData(store, legacyPrefs) }
            favorites = data.favorites
            attempts = data.attempts
            latest.set(data)
        }
        collection = loaded
        if (current != null && loaded.questions.none { it.key == current?.key }) current = null
    }
    fun favorite(key: String) {
        favorites = if (key in favorites) favorites - key else favorites + key
        persist()
    }
    var tab by remember { mutableIntStateOf(0) }
    val question = current
    BackHandler(enabled = question == null, onBack = back)
    val personalization = LocalPersonalization.current
    Column(Modifier.fillMaxSize()
        .then(
            if (personalization.hasBackground) Modifier
            else Modifier.background(FluentTheme.colors.background.mica.base)
        )
        .safeDrawingPadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val data = collection
        if (question != null) {
            key(question.key) {
                TrainingDrill(question, question.key in favorites, { favorite(question.key) }, {
                    open(question.game.record, question.cursor)
                }, verify, { answer ->
                    attempts = (listOf(answer) + attempts).take(1000)
                    persist()
                }) { current = null }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.train_title), modifier = Modifier.weight(1f), style = FluentTheme.typography.title)
                SubtleButton(onClick = back) { Text(stringResource(R.string.back)) }
            }
            if (data == null) Box(
                Modifier.fillMaxWidth().padding(top = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                FluentLoadingIndicator(
                    message = stringResource(R.string.review_loading),
                    size = ProgressRingSize.Large,
                    vertical = true,
                )
            } else {
                TrainingOverview(data, favorites, attempts, tab, { tab = it }, ::favorite) { current = it }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrainingOverview(
    data: TrainingCollection, favorites: Set<String>, attempts: List<TrainingAttempt>, tab: Int,
    switchTab: (Int) -> Unit, favorite: (String) -> Unit, drill: (TrainingQuestion) -> Unit,
) {
    val byKey = remember(data) { data.questions.associateBy { it.key } }
    val visibleHistory = remember(byKey, attempts) { attempts.filter { it.key in byKey } }
    val correct = visibleHistory.count { it.result.correct }
    val formatter = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    val latest = remember(visibleHistory) { visibleHistory.asReversed().associateBy { it.key } }
    val filtered = when (tab) {
        1 -> data.questions.filter { it.key in favorites }
        2 -> data.questions.filter { latest[it.key]?.result?.correct == false }
        else -> data.questions
    }
    key(tab) {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(stringResource(R.string.train_overview, data.games.size, data.questions.size), fontWeight = FontWeight.SemiBold)
                Text(if (visibleHistory.isEmpty()) stringResource(R.string.train_no_attempts) else
                    stringResource(R.string.train_accuracy, correct, visibleHistory.size, 100f * correct / visibleHistory.size))
                Text(stringResource(R.string.train_scope), style = FluentTheme.typography.caption)
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(R.string.train_all, R.string.train_favorites, R.string.train_retry, R.string.train_history,
                        R.string.train_profile).forEachIndexed { i, label ->
                        PillButton(selected = tab == i, onSelectedChanged = { switchTab(i) }) { Text(stringResource(label)) }
                    }
                }
            }
            when {
                data.games.isEmpty() -> item { Text(stringResource(R.string.train_need_games)) }
                tab == 4 -> item { TrainingProfile(data.games) }
                tab == 3 && visibleHistory.isNotEmpty() -> items(visibleHistory) { entry ->
                    val question = byKey.getValue(entry.key)
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(trainingTitle(question), fontWeight = FontWeight.SemiBold)
                            Text(formatter.format(Date(entry.time)) + " · ${entry.move} · " + resultLabel(entry.result))
                            Text(trainingLoss(entry.result.rateLoss, entry.result.pointLoss))
                            SubtleButton(onClick = { drill(question) }) { Text(stringResource(R.string.train_again)) }
                        }
                    }
                }
                tab == 3 || filtered.isEmpty() -> item { Text(stringResource(R.string.train_empty)) }
                else -> items(filtered, key = { it.key }) { q ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(trainingTitle(q), fontWeight = FontWeight.SemiBold)
                            Text(phaseName(q.mistake.phase) + " · " + trainingLoss(q.mistake.rateLoss, q.mistake.pointLoss))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(onClick = { drill(q) }) {
                                    Text(stringResource(if (q.key in latest) R.string.train_again else R.string.train_start))
                                }
                                Star(q.key in favorites) { favorite(q.key) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrainingProfile(games: List<TrainingGame>) {
    val moves = remember(games) { games.flatMap { it.moves } }
    val errors = moves.filter { it.severity >= 2 }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.train_phases), fontWeight = FontWeight.SemiBold)
        for ((phase, group) in moves.groupBy { it.phase }.toSortedMap()) {
            SummaryRow(phaseName(phase), group)
        }
        Text(stringResource(R.string.train_weak), fontWeight = FontWeight.SemiBold)
        if (errors.isEmpty()) Text(stringResource(R.string.train_empty))
        for (group in errors.groupBy { it.category }.values.sortedByDescending { it.size }) {
            Text(diagnosisLabel(group.first()) + " · ${group.size} / ${errors.size}")
        }
        Text(stringResource(R.string.train_trend), fontWeight = FontWeight.SemiBold)
        if (games.size < 2) Text(stringResource(R.string.train_need_more))
        else {
            val trend = games.asReversed().map { game -> game.moves.map { it.rateLoss }.average().toFloat() }
            val ink = FluentTheme.colors.text.accent.primary
            val peak = trend.max().coerceAtLeast(.01f)
            Text(stringResource(R.string.report_avg_rate) + " · 0–" + java.text.NumberFormat.getPercentInstance().format(peak),
                style = FluentTheme.typography.caption)
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(92.dp).padding(6.dp)) {
                val bottom = androidx.compose.ui.geometry.Offset(0f, size.height)
                drawLine(ink.copy(alpha = .3f), bottom, bottom.copy(x = size.width), 1.dp.toPx())
                var last: androidx.compose.ui.geometry.Offset? = null
                trend.forEachIndexed { i, rate ->
                    val at = androidx.compose.ui.geometry.Offset(size.width * i / trend.lastIndex, size.height * (1f - rate / peak))
                    last?.let { drawLine(ink, it, at, 2.dp.toPx()) }
                    drawCircle(ink, 3.dp.toPx(), at)
                    last = at
                }
            }
            games.asReversed().forEach { SummaryRow(it.record.title, it.moves) }
        }
    }
}

@Composable
private fun SummaryRow(label: String, moves: List<MoveDiagnosis>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(label, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.train_summary, moves.count { it.severity >= 2 }, moves.size,
                moves.map { it.rateLoss }.average() * 100))
        }
    }
}

@Composable
private fun phaseName(phase: Int) = stringResource(when (phase) {
    0 -> R.string.ai_phase_opening
    1 -> R.string.ai_phase_middle
    else -> R.string.ai_phase_endgame
})

@Composable
private fun trainingTitle(q: TrainingQuestion) = stringResource(R.string.train_question, q.game.record.title,
    q.mistake.step, stringResource(if (q.mistake.color == 'B') R.string.side_black else R.string.side_white))

@Composable
private fun trainingLoss(rate: Float, points: Float?) = stringResource(R.string.train_loss, rate * 100) +
    (points?.let { " · " + stringResource(R.string.train_points, it) } ?: "")

@Composable
private fun resultLabel(result: TrainingResult) = stringResource(if (result.correct) R.string.train_ok else R.string.train_miss)

@Composable
private fun Star(active: Boolean, toggle: () -> Unit) {
    PillButton(selected = active, onSelectedChanged = { toggle() }) {
        Text((if (active) "★ " else "☆ ") + stringResource(R.string.train_favorites))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrainingDrill(
    q: TrainingQuestion, starred: Boolean, favorite: () -> Unit, open: () -> Unit,
    verify: suspend (ReviewRecord, Int, String) -> ReviewPoint?,
    save: (TrainingAttempt) -> Unit, back: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val position = remember(q) { q.position() }
    var selected by remember { mutableStateOf<Int?>(null) }
    var attempt by remember { mutableStateOf<TrainingAttempt?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var leaving by remember { mutableStateOf(false) }
    fun exit() {
        if (job == null) back() else {
            leaving = true
            job?.cancel()
        }
    }
    BackHandler(onBack = ::exit)
    val move = selected?.let(position::toGtpCoord)
    val busy = job != null
    fun choose(vertex: Int) {
        if (job != null || attempt != null) return
        val valid = vertex == -1 || position.isLegal(vertex, q.mistake.color)
        selected = vertex.takeIf { valid }
        error = if (valid) null else R.string.train_illegal
    }
    fun submit() {
        val answer = move ?: return
        if (job != null || attempt != null) return
        error = null
        job = scope.launch {
            try {
                val after = verify(q.game.record, q.cursor, answer)
                ensureActive()
                val result = trainingResult(q.before, after, q.mistake.color, answer.equals(q.best, true))
                if (result == null) error = R.string.train_unavailable
                else {
                    val completed = TrainingAttempt(q.key, System.currentTimeMillis(), answer, result)
                    save(completed)
                    attempt = completed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = R.string.train_unavailable
            } finally {
                job = null
                if (leaving) back()
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(trainingTitle(q), modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold)
        SubtleButton(onClick = ::exit, disabled = leaving) { Text(stringResource(if (busy) R.string.cancel else R.string.back)) }
    }
    // Replay a separate board for the proposed move so captures and handicap turns display correctly.
    val display = remember(q, selected) {
        selected?.let { v -> q.position().apply { play(v, q.mistake.color, v == -1) } } ?: position
    }
    val board: @Composable (Modifier) -> Unit = { modifier ->
        BoardView(board = display, lastMove = display.moves.lastOrNull()?.takeUnless { it.pass }?.vertex,
            previewVertex = null, aiPlanVertex = if (attempt == null) null else q.best?.let(position::fromGtpCoord),
            onTap = ::choose, showMoveNumbers = false, animationsEnabled = false, modifier = modifier)
    }
    val panel: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val completed = attempt
            if (completed == null) {
                Text(stringResource(R.string.train_hint))
                Text(stringResource(R.string.train_rule), style = FluentTheme.typography.caption)
                error?.let { Text(stringResource(it)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { choose(-1) }, disabled = busy) { Text(stringResource(R.string.pass)) }
                    AccentButton(onClick = ::submit, disabled = busy || move == null) {
                        Text(if (busy) stringResource(R.string.ai_analyzing) else stringResource(R.string.train_verify, move ?: "—"))
                    }
                    Star(starred, favorite)
                }
            } else {
                Text(resultLabel(completed.result) + " · " + diagnosisLabel(q.mistake), fontWeight = FontWeight.SemiBold)
                val original = q.game.record.moves[q.cursor]
                Text(stringResource(R.string.train_original, position.toGtpCoord(original.vertex)) + " · " +
                    trainingLoss(q.mistake.rateLoss, q.mistake.pointLoss))
                Text(stringResource(R.string.train_answer, completed.move) + " · " +
                    trainingLoss(completed.result.rateLoss, completed.result.pointLoss))
                q.best?.let { Text(stringResource(R.string.review_best, it), color = FluentTheme.colors.text.accent.primary) }
                Text(stringResource(R.string.train_rule), style = FluentTheme.typography.caption)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { attempt = null; selected = null }) { Text(stringResource(R.string.train_again)) }
                    Button(onClick = open) { Text(stringResource(R.string.train_open)) }
                    Star(starred, favorite)
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 560.dp && maxWidth > maxHeight) {
            val panelWidth = (maxWidth * .42f).coerceIn(260.dp, 440.dp)
            Row(Modifier.fillMaxSize()) {
                board(Modifier.weight(1f).fillMaxHeight())
                panel(Modifier.width(panelWidth))
            }
        } else {
            val limit = maxHeight * .45f
            Column(Modifier.fillMaxSize()) {
                board(Modifier.weight(1f).fillMaxWidth())
                panel(Modifier.fillMaxWidth().heightIn(max = limit))
            }
        }
    }
}
