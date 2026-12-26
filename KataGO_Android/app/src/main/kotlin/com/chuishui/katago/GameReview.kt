package com.chuishui.katago

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import io.github.composefluent.surface.Card
import java.text.NumberFormat
import kotlin.math.roundToInt

@Composable
fun GameReviewScreen(
    visible: Boolean,
    boardSize: Int,
    moves: List<BoardState.Move>,
    winrates: List<Float?>,
    pv: List<String>,
    onBack: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(tween(260)) { it } + fadeIn(tween(220)),
        exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(160)),
    ) {
        BackHandler(enabled = visible, onBack = onBack)
        val record = moves.toList()
        val timeline = remember(boardSize, record, pv.toList()) { ReviewTimeline(boardSize, record, pv) }
        val rates = remember(winrates.toList(), timeline.gameLength) { reviewRates(winrates, timeline.gameLength) }
        var variation by rememberSaveable { mutableStateOf(false) }
        // A null cursor follows the end while analysis updates. Scrubbing pins it to a move.
        var gameCursor by rememberSaveable(boardSize, record) { mutableStateOf<Int?>(null) }
        var pvCursor by rememberSaveable(boardSize, record) { mutableStateOf<Int?>(null) }
        val count = if (variation) timeline.variationLength else timeline.gameLength
        val step = ((if (variation) pvCursor else gameCursor) ?: count).coerceIn(0, count)
        val frame = remember(timeline, variation, step) { timeline.frame(variation, step) }
        val seek: (Int) -> Unit = { target ->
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
        Column(Modifier.fillMaxSize().background(FluentTheme.colors.background.mica.base)
            // Hit-test the entire overlay, including blank areas above the live game.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
            .safeDrawingPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.review_title), style = FluentTheme.typography.title,
                    modifier = Modifier.weight(1f))
                SubtleButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            }
            BoxWithConstraints(Modifier.fillMaxSize().padding(top = 6.dp)) {
                val wide = maxWidth >= 560.dp && maxWidth > maxHeight
                val panelWidth = (maxWidth * .44f).coerceIn(276.dp, 460.dp)
                val panelHeight = maxHeight * .56f
                val controls: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton(selected = !variation, onSelectedChanged = { variation = false }) {
                                Text(stringResource(R.string.review_history))
                            }
                            PillButton(selected = variation, onSelectedChanged = { variation = true }) {
                                Text(stringResource(R.string.review_variation))
                            }
                        }
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()
                                .animateContentSize(tween(280, easing = FastOutSlowInEasing))
                                .padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                Crossfade(targetState = variation, animationSpec = tween(220), label = "reviewMode") { isPv ->
                                    if (isPv) {
                                        ReviewHint(if (timeline.variationLength == 0) R.string.review_no_pv else R.string.review_pv_hint)
                                    } else {
                                        val cursor = (gameCursor ?: timeline.gameLength).coerceIn(rates.indices)
                                        ReviewChart(rates, cursor) { gameCursor = it.takeIf { i -> i < timeline.gameLength } }
                                    }
                                }
                            }
                        }
                    }
                }
                if (wide) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ReviewBoard(boardSize, frame, Modifier.weight(1f).fillMaxHeight())
                        controls(Modifier.width(panelWidth))
                    }
                } else {
                    Column(Modifier.widthIn(max = 760.dp).fillMaxSize().align(Alignment.Center),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReviewBoard(boardSize, frame, Modifier.fillMaxWidth().weight(1f))
                        controls(Modifier.fillMaxWidth().heightIn(max = panelHeight))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewBoard(boardSize: Int, frame: ReviewFrame, modifier: Modifier) {
    val context = LocalContext.current.applicationContext
    val renderer = remember(context) { BoardArtRenderer(context) }
    DisposableEffect(renderer) { onDispose { renderer.release() } }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(minOf(maxHeight, maxWidth))) {
            renderer.draw(
                canvas = drawContext.canvas.nativeCanvas,
                widthPx = this.size.width.roundToInt(), heightPx = this.size.height.roundToInt(),
                density = density, boardSize = boardSize, grid = frame.grid,
                lastMove = frame.last?.takeUnless { it.pass }?.vertex,
                previewVertex = null, currentPlayer = frame.nextPlayer, aiPlanVertex = null,
                tipVertices = emptyList(), moveNumbers = frame.numbers,
            )
        }
    }
}

@Composable
private fun ReviewHint(id: Int) {
    Text(stringResource(id), style = FluentTheme.typography.caption, color = FluentTheme.colors.text.text.secondary)
}

@Composable
private fun ReviewChart(rates: List<Float?>, cursor: Int, onSeek: (Int) -> Unit) {
    val accent = FluentTheme.colors.text.accent.primary
    val neutral = FluentTheme.colors.text.text.secondary
    val length = rates.lastIndex
    val seek by rememberUpdatedState(onSeek)
    val percent = remember { NumberFormat.getPercentInstance().apply { maximumFractionDigits = 1 } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.review_black_rate), modifier = Modifier.weight(1f))
            Text(rates[cursor]?.let { percent.format(it) } ?: "—", color = accent, fontWeight = FontWeight.SemiBold)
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
                        previous?.let { drawLine(accent, it, point, 2.dp.toPx()) }
                        drawCircle(accent, if (i == cursor) 5.dp.toPx() else 2.dp.toPx(), point)
                    }
                    previous = point // Keep gaps: an unanalysed move has no estimate.
                }
            }
        }
        if (length > 0) ReviewHint(R.string.review_chart_hint)
    }
}
