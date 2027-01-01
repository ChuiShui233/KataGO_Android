package com.chuishui.katago

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chuishui.katago.go.BoardState
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.Button
import io.github.composefluent.component.PillButton
import io.github.composefluent.component.Slider
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.github.composefluent.component.TextField
import io.github.composefluent.surface.Card
import java.text.NumberFormat
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GameReviewScreen(
    visible: Boolean,
    boardSize: Int,
    moves: List<BoardState.Move>,
    winrates: List<Float?>,
    pv: List<String>,
    source: ReviewRecord? = null,
    points: Map<Int, ReviewPoint> = emptyMap(),
    critical: Set<Int> = emptySet(),
    analysisPanel: (@Composable (Int, (Int) -> Unit) -> Unit)? = null,
    initialStep: Int? = null,
    extraPanels: Map<String, @Composable (Int, (Int) -> Unit) -> Unit> = emptyMap(),
    onBack: () -> Unit,
) {
    // Start hidden on first composition so opening a review from the library/save list also
    // plays the slide-in transition (AnimatedVisibility(visible = true) would not animate).
    val transitionState = remember { MutableTransitionState(false).apply { targetState = visible } }
    transitionState.targetState = visible
    AnimatedVisibility(
        visibleState = transitionState,
        enter = slideInHorizontally(tween(260)) { it },
        exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(160)),
    ) {
        val personalization = LocalPersonalization.current
        val record = moves.toList()
        val history = remember(boardSize, record, source?.setup, source?.nextPlayer) {
            ReviewTimeline(boardSize, record, emptyList(), source?.setup.orEmpty(), source?.nextPlayer)
        }
        val rates = remember(winrates.toList(), history.gameLength) { reviewRates(winrates, history.gameLength) }
        val liveGame = source == null
        // Draw the personalization wallpaper ourselves so the review screen stays opaque: it slides
        // in over the previous screen (library / save list) rather than replacing it, and a
        // transparent review would let that page bleed through once the transition finishes.
        val ownWallpaper = if (personalization.hasBackground) {
            val context = LocalContext.current
            remember(personalization.backgroundUri) {
                runCatching {
                    context.contentResolver.openInputStream(android.net.Uri.parse(personalization.backgroundUri))?.use {
                        android.graphics.BitmapFactory.decodeStream(it)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        } else null
        var variation by rememberSaveable(liveGame) { mutableStateOf(false) }
        var panel by rememberSaveable(liveGame) { mutableStateOf<String?>(null) }
        val showAnalysis = panel == "KataGo" && analysisPanel != null
        val showHistory = panel == null || (panel == "KataGo" && analysisPanel == null)
        var showNumbers by rememberSaveable { mutableStateOf(true) }
        var showCandidates by rememberSaveable { mutableStateOf(true) }
        var showOwnership by rememberSaveable { mutableStateOf(false) }
        var fullscreen by rememberSaveable(liveGame) { mutableStateOf(false) }
        var boardZoom by remember { mutableStateOf(BoardZoom.Identity) }
        // Same lifecycle as the game board: zoom only exists in fullscreen and resets on every toggle.
        val enterFullscreen: () -> Unit = { boardZoom = BoardZoom.Identity; fullscreen = true }
        val exitFullscreen: () -> Unit = { fullscreen = false; boardZoom = BoardZoom.Identity }
        if (!liveGame) HideSystemBarsInFullscreen(fullscreen)
        var playing by remember(history) { mutableStateOf(false) }
        var intervalMs by rememberSaveable { mutableIntStateOf(1000) }
        // A null cursor follows the end while analysis updates. Scrubbing pins it to a move.
        var gameCursor by rememberSaveable(boardSize, record, initialStep) { mutableStateOf(initialStep) }
        val cursor = (gameCursor ?: history.gameLength).coerceIn(rates.indices)
        var trial by remember(history, cursor) { mutableStateOf<ReviewTrial?>(null) }
        var trialFrame by remember(trial) { mutableStateOf(trial?.frame()) }
        var illegal by remember(trial) { mutableStateOf(false) }
        val playTrial: (Int) -> Unit = { v ->
            trial?.let { branch ->
                illegal = !branch.play(v)
                if (!illegal) trialFrame = branch.frame()
            }
        }
        val back: () -> Unit = {
            when {
                fullscreen -> exitFullscreen()
                trial != null -> trial = null
                else -> { playing = false; onBack() }
            }
        }
        BackHandler(enabled = visible, onBack = back)
        LaunchedEffect(playing, intervalMs, history) {
            if (!playing) return@LaunchedEffect
            var position = cursor
            if (position == history.gameLength) {
                position = 0
                gameCursor = 0
            }
            while (position < history.gameLength) {
                delay(intervalMs.toLong())
                position++
                gameCursor = position
            }
            playing = false
        }
        val timeline = if (liveGame && variation) remember(boardSize, record, pv) {
            ReviewTimeline(boardSize, record, pv)
        } else history
        var pvCursor by rememberSaveable(boardSize, record) { mutableStateOf<Int?>(null) }
        val count = if (variation) timeline.variationLength else timeline.gameLength
        val step = ((if (variation) pvCursor else gameCursor) ?: count).coerceIn(0, count)
        val baseFrame = remember(timeline, variation, step) { timeline.frame(variation, step) }
        val frame = trialFrame ?: baseFrame
        val seek: (Int) -> Unit = { target ->
            playing = false
            val pinned = target.coerceIn(0, count).takeIf { it < count }
            if (variation) pvCursor = pinned else gameCursor = pinned
        }
        // Keep the callback identity stable while dragging: Fluent Slider keys its gesture
        // loop on onValueChange, so a fresh lambda per recomposition can cancel the drag.
        val currentSeek = rememberUpdatedState(seek)
        val sliderDragRaw = remember(count) { mutableStateOf<Float?>(null) }
        val sliderGeneration = remember(count) { mutableStateOf(0) }
        // External scrubbing must recreate the Fluent slider so its private rawFraction follows step.
        // Do this only between drags; bumping the key on pointer-down would cancel the gesture.
        LaunchedEffect(step, count) {
            if (sliderDragRaw.value == null) sliderGeneration.value++
        }
        val sliderOnValueChange = remember(count) {
            { raw: Float ->
                sliderDragRaw.value = raw
                currentSeek.value(raw.roundToInt())
            }
        }
        val sliderOnValueChangeFinished = remember(count) {
            { raw: Float ->
                sliderDragRaw.value = null
                currentSeek.value(raw.roundToInt())
                sliderGeneration.value = sliderGeneration.value + 1
            }
        }
        val board: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier, contentAlignment = Alignment.Center) {
                ReviewBoard(boardSize, frame, if (trial == null) points[cursor] else null,
                    showNumbers, showCandidates, showOwnership, !liveGame,
                    if (trial != null) playTrial else null,
                    Modifier.fillMaxSize().then(
                        if (personalization.hasBackground) {
                            Modifier.graphicsLayer { alpha = personalization.boardAlpha }
                        } else {
                            Modifier
                        }
                    ),
                    zoom = boardZoom,
                    zoomEnabled = !liveGame && GameChromePolicy.zoomEnabled(fullscreen),
                    onZoomChange = { boardZoom = it },
                    outerPadding = personalization.boardSpacing.dp)
            }
        }
        val jumpToHistory: (Int) -> Unit = { target ->
            playing = false
            panel = null
            variation = false
            trial = null
            gameCursor = target.coerceIn(rates.indices)
        }
        val trialControls: @Composable (ReviewTrial) -> Unit = { branch ->
            ReplayTrialTools(frame.nextPlayer, branch.count, illegal, playTrial,
                undo = { branch.undo(); trialFrame = branch.frame(); illegal = false },
                exit = { trial = null })
        }
        val bottomSafe = with(LocalDensity.current) { WindowInsets.safeDrawing.getBottom(this).toDp() }
        Box(Modifier.fillMaxSize()) {
        ownWallpaper?.let { bitmap ->
            Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.fillMaxSize().then(
                if (personalization.blurRadius > 0f) Modifier.blur(personalization.blurRadius.dp) else Modifier),
                contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = personalization.overlayAlpha)))
        }
        Column(Modifier.fillMaxSize()
            .then(
                if (ownWallpaper == null) Modifier.background(FluentTheme.colors.background.mica.base)
                else Modifier
            )
            // Hit-test the entire overlay, including blank areas above the live game.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
            // Portrait content runs behind the bottom gesture bar (the scrollable pages add the
            // inset inside their content); in fullscreen the board also extends behind the
            // bottom bar, which floats over it as a translucent pill.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .imePadding()
            .then(if (fullscreen) Modifier else Modifier.padding(start = 8.dp, top = 8.dp, end = 8.dp))) {
            if (fullscreen) {
                // The board fills the whole stage and shows through the floating bottom bar, which
                // overlays it as a translucent pill instead of taking layout space below the board.
                Box(Modifier.fillMaxSize()) {
                    board(Modifier.fillMaxSize())
                    Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility.only(
                            WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(FluentTheme.colors.background.mica.base.copy(alpha = 0.66f))
                        .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FullscreenToggleButton(true, exitFullscreen)
                        val branch = trial
                        if (branch != null) trialControls(branch) else {
                            Button(onClick = { seek(step - 1) }, disabled = step == 0) { Text("−1") }
                            Text("$step / $count")
                            Button(onClick = { seek(step + 1) }, disabled = step == count) { Text("+1") }
                            if (count > 0) ReplayPlayButton(playing) { playing = !playing }
                        }
                    }
                }
                return@Column
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(source?.title ?: stringResource(R.string.review_title), style = FluentTheme.typography.subtitle,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (!liveGame) FullscreenToggleButton(false, enterFullscreen)
                SubtleButton(onClick = back) { Text(stringResource(R.string.back)) }
            }
            BoxWithConstraints(Modifier.fillMaxSize().padding(top = 6.dp)) {
                val wide = maxWidth >= 560.dp && maxWidth > maxHeight
                val panelWidth = (maxWidth * .44f).coerceIn(276.dp, 460.dp)
                val panelHeight = maxHeight * .56f
                val pageRank: (String) -> Int = { name ->
                    if (name.isEmpty()) 0 else {
                        var index = 1
                        var found = -1
                        if (analysisPanel != null) {
                            if (name == "KataGo") found = index
                            index++
                        }
                        for (key in extraPanels.keys) {
                            if (key == name) found = index
                            index++
                        }
                        found
                    }
                }
                val controls: @Composable (Modifier) -> Unit = { modifier ->
                    val tabs = rememberScrollState()
                    LaunchedEffect(panel, variation, trial) {
                        if (panel == null && !variation) tabs.scrollTo(0)
                    }
                    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) tools@{
                        val branch = trial
                        if (branch != null) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) { trialControls(branch) }
                            ReviewHint(R.string.replay_trial_hint)
                            return@tools
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(tabs), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton(selected = !variation && showHistory, onSelectedChanged = { variation = false; panel = null }) {
                                Text(stringResource(if (liveGame) R.string.review_history else R.string.replay_tab))
                            }
                            if (liveGame) {
                                PillButton(selected = variation, onSelectedChanged = { variation = true; panel = null }) {
                                    Text(stringResource(R.string.review_variation))
                                }
                            }
                            if (analysisPanel != null) PillButton(selected = showAnalysis,
                                onSelectedChanged = { variation = false; playing = false; panel = "KataGo" }) {
                                Text("KataGo")
                            }
                            extraPanels.keys.forEach { name ->
                                PillButton(selected = panel == name,
                                    onSelectedChanged = { variation = false; playing = false; panel = name }) { Text(name) }
                            }
                        }
                        // The move label and step slider are shared by every tab, so they stay
                        // fixed above the animated area instead of sliding with each page.
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val move = frame.last
                                    val label = when {
                                        variation && step == 0 -> stringResource(R.string.review_current)
                                        move == null -> stringResource(R.string.review_start)
                                        else -> stringResource(if (move.color == 'B') R.string.side_black else R.string.side_white) +
                                            "  " + (frame.coordinate ?: stringResource(R.string.pass))
                                    }
                                    Text(label, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    Text("$step / $count")
                                }
                                if (count > 0) {
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { seek(step - 1) }, disabled = step == 0) { Text("−1") }
                                        Box(Modifier.weight(1f)) {
                                            // Fluent 0.1.0 draws the thumb from internal rawFraction, which its
                                            // value= setter does not sync. Recreate after external changes only;
                                            // the key stays stable during a drag so internal raw dragging wins.
                                            key(sliderGeneration.value) {
                                                Slider(value = sliderDragRaw.value ?: step.toFloat(),
                                                    valueRange = 0f..count.toFloat(),
                                                    onValueChange = sliderOnValueChange,
                                                    onValueChangeFinished = sliderOnValueChangeFinished,
                                                    steps = (count - 1).coerceAtLeast(0),
                                                    snap = true, showTickMark = true)
                                            }
                                        }
                                        Button(onClick = { seek(step + 1) }, disabled = step == count) { Text("+1") }
                                    }
                                }
                            }
                        }
                        ReviewSwitch(
                            target = panel.orEmpty(),
                            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                            direction = { from, to -> if (pageRank(to) >= pageRank(from)) 1 else -1 },
                        ) { targetPanel ->
                            // Each page owns its complete scrollable column below the fixed step card.
                            val pageScroll = rememberScrollState()
                            val pageHistory = targetPanel.isEmpty()
                            val pageVariation = variation && pageHistory
                            if (pageVariation) LaunchedEffect(Unit) { pageScroll.scrollTo(0) }
                            Column(
                                Modifier.fillMaxWidth().verticalScroll(pageScroll),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                when {
                                    pageHistory -> Card(Modifier.fillMaxWidth()) {
                                        Column(Modifier.fillMaxWidth().padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (!liveGame) {
                                                ReplayTools(step, count, critical, playing, intervalMs, seek,
                                                    togglePlay = { playing = !playing }, changeSpeed = { intervalMs = it },
                                                    startTrial = { playing = false; trial = history.trialAt(cursor) })
                                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    PillButton(selected = showNumbers, onSelectedChanged = { showNumbers = !showNumbers }) {
                                                        Text(stringResource(R.string.move_numbers))
                                                    }
                                                    PillButton(selected = showCandidates, onSelectedChanged = { showCandidates = !showCandidates }) {
                                                        Text(stringResource(R.string.replay_candidates))
                                                    }
                                                    PillButton(selected = showOwnership, onSelectedChanged = { showOwnership = !showOwnership }) {
                                                        Text(stringResource(R.string.replay_heat))
                                                    }
                                                }
                                                if (showNumbers && showCandidates && !points[cursor]?.candidates.isNullOrEmpty()) ReviewHint(R.string.replay_candidate_hint)
                                                if (showOwnership) ReviewHint(if (points[cursor]?.ownership?.size == boardSize * boardSize)
                                                    R.string.replay_heat_hint else R.string.replay_heat_missing)
                                            }
                                            Crossfade(targetState = pageVariation, animationSpec = tween(220), label = "reviewMode") { isPv ->
                                                if (isPv) {
                                                    ReviewHint(if (timeline.variationLength == 0) R.string.review_no_pv else R.string.review_pv_hint)
                                                } else {
                                                    ReviewChart(rates, cursor, critical, !liveGame, seek)
                                                }
                                            }
                                        }
                                    }
                                    targetPanel == "KataGo" -> analysisPanel?.invoke(cursor, jumpToHistory)
                                    else -> extraPanels[targetPanel]?.invoke(cursor, jumpToHistory)
                                }
                                // Lets the last card scroll clear of the gesture bar while the
                                // card itself still draws down behind it.
                                Spacer(Modifier.height(bottomSafe))
                            }
                        }
                    }
                }
                if (wide) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        board(Modifier.weight(1f).fillMaxHeight())
                        controls(Modifier.width(panelWidth))
                    }
                } else {
                    Column(Modifier.widthIn(max = 760.dp).fillMaxSize().align(Alignment.Center),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        board(Modifier.fillMaxWidth().weight(1f))
                        controls(Modifier.fillMaxWidth().heightIn(max = panelHeight))
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ReviewHint(id: Int) {
    Text(stringResource(id), style = FluentTheme.typography.caption, color = FluentTheme.colors.text.text.secondary)
}

@Composable
private fun ReviewChart(rates: List<Float?>, cursor: Int, critical: Set<Int>, both: Boolean, onSeek: (Int) -> Unit) {
    val accent = FluentTheme.colors.text.accent.primary
    val neutral = FluentTheme.colors.text.text.secondary
    val whiteInk = if (neutral.red < .5f) Color(0xFFA14206) else Color(0xFFFFC084)
    val length = rates.lastIndex
    val seek by rememberUpdatedState(onSeek)
    val percent = remember { NumberFormat.getPercentInstance().apply { maximumFractionDigits = 1 } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (both) R.string.side_black else R.string.review_black_rate), modifier = Modifier.weight(1f))
            Text(rates[cursor]?.let { percent.format(it) } ?: "—", color = accent, fontWeight = FontWeight.SemiBold)
        }
        if (both) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.side_white), modifier = Modifier.weight(1f))
            Text(rates[cursor]?.let { percent.format(1f - it) } ?: "—", color = whiteInk, fontWeight = FontWeight.SemiBold)
        }
        if (rates.none { it != null }) {
            ReviewHint(R.string.review_no_rates)
            return@Column
        }
        Row {
            Column(Modifier.height(108.dp), verticalArrangement = Arrangement.SpaceBetween) {
                for (level in listOf("100%", "50%", "0%")) Text(level, style = FluentTheme.typography.caption, color = neutral)
            }
            Canvas(Modifier.weight(1f).height(108.dp).padding(horizontal = 8.dp, vertical = 9.dp)
                .pointerInput(length) {
                    detectTapGestures { position ->
                        val width = size.width.coerceAtLeast(1).toFloat()
                        seek(reviewStep(position.x / width, length))
                    }
                }
                .pointerInput(length) {
                    fun updateFromX(x: Float) {
                        val width = size.width.coerceAtLeast(1).toFloat()
                        seek(reviewStep(x / width, length))
                    }
                    detectDragGestures(
                        onDragStart = { position -> updateFromX(position.x) },
                        onDrag = { change, _ ->
                            // Consume on every move, so vertical scrolling cannot steal a horizontal scrub.
                            updateFromX(change.position.x)
                            change.consume()
                        },
                    )
                }) {
                fun x(index: Int) = if (length == 0) size.width / 2 else size.width * index / length
                for (y in listOf(0f, size.height / 2, size.height)) {
                    drawLine(neutral.copy(alpha = .22f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
                drawLine(neutral, Offset(x(cursor), 0f), Offset(x(cursor), size.height), 1.dp.toPx())
                var previous: Offset? = null
                rates.forEachIndexed { i, rate ->
                    val point = rate?.let { Offset(x(i), (1f - it) * size.height) }
                    if (point != null) {
                        if (both) {
                            val whitePoint = Offset(point.x, size.height - point.y)
                            previous?.let { drawLine(whiteInk, Offset(it.x, size.height - it.y), whitePoint, 1.5.dp.toPx()) }
                            drawCircle(whiteInk, if (i == cursor) 4.dp.toPx() else 1.5.dp.toPx(), whitePoint)
                        }
                        previous?.let { drawLine(accent, it, point, 2.dp.toPx()) }
                        if (i in critical) drawCircle(androidx.compose.ui.graphics.Color(0xFFE48738), 6.dp.toPx(), point)
                        drawCircle(accent, if (i == cursor) 5.dp.toPx() else 2.dp.toPx(), point)
                    }
                    previous = point // Keep gaps: an unanalysed move has no estimate.
                }
            }
        }
        if (length > 0) ReviewHint(R.string.review_chart_hint)
    }
}

@Composable
private fun ReplayPlayButton(playing: Boolean, toggle: () -> Unit) {
    Button(onClick = toggle) { Text(stringResource(if (playing) R.string.replay_pause else R.string.replay_play)) }
}

@Composable
private fun ReplayTrialTools(
    next: Char,
    count: Int,
    illegal: Boolean,
    play: (Int) -> Unit,
    undo: () -> Unit,
    exit: () -> Unit,
) {
    Text(if (illegal) stringResource(R.string.replay_illegal) else
        stringResource(if (next == 'B') R.string.side_black else R.string.side_white) + " · +$count")
    Button(onClick = undo, disabled = count == 0) { Text(stringResource(R.string.undo)) }
    Button(onClick = { play(-1) }) { Text(stringResource(R.string.pass)) }
    Button(onClick = exit) { Text(stringResource(R.string.replay_leave)) }
}

@Composable
private fun ReplayTools(
    step: Int,
    count: Int,
    critical: Set<Int>,
    playing: Boolean,
    interval: Int,
    seek: (Int) -> Unit,
    togglePlay: () -> Unit,
    changeSpeed: (Int) -> Unit,
    startTrial: () -> Unit,
) {
    var jump by remember { mutableStateOf(false) }
    if (count > 0) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SubtleButton(onClick = { seek(0) }, disabled = step == 0) { Text(stringResource(R.string.replay_first)) }
            SubtleButton(onClick = { seek(step - 10) }, disabled = step == 0) { Text("−10") }
            ReplayPlayButton(playing, togglePlay)
            SubtleButton(onClick = { seek(step + 10) }, disabled = step == count) { Text("+10") }
            SubtleButton(onClick = { seek(count) }, disabled = step == count) { Text(stringResource(R.string.replay_last)) }
            Button(onClick = { changeSpeed(if (interval == 250) 2000 else interval / 2) }) {
                Text(if (interval == 2000) "0.5×" else "${1000 / interval}×")
            }
        }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = startTrial) { Text(stringResource(R.string.replay_trial)) }
        if (count > 0) Button(onClick = { if (playing) togglePlay(); jump = true }) { Text(stringResource(R.string.replay_jump)) }
        if (critical.isNotEmpty()) {
            val previous = adjacentCritical(critical, step, count, false)
            val next = adjacentCritical(critical, step, count, true)
            Button(onClick = { previous?.let(seek) }, disabled = previous == null) { Text(stringResource(R.string.replay_prev)) }
            Button(onClick = { next?.let(seek) }, disabled = next == null) { Text(stringResource(R.string.replay_next)) }
        }
    }
    if (jump) {
        FluentModalDialog(onDismiss = { jump = false }, title = stringResource(R.string.replay_jump)) {
            var text by remember { mutableStateOf("") }
            val target = text.toIntOrNull()?.takeIf { it in 0..count }
            TextField(value = text, onValueChange = { value -> if (value.all(Char::isDigit)) text = value },
                modifier = Modifier.fillMaxWidth(), placeholder = { Text("0 – $count") })
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SubtleButton(onClick = { jump = false }) { Text(stringResource(R.string.cancel)) }
                Button(onClick = { target?.let(seek); jump = false }, disabled = target == null) {
                    Text(stringResource(R.string.replay_jump))
                }
            }
        }
    }
}
