package com.chuishui.katago

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chuishui.katago.go.BoardState
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

internal fun reviewCandidates(size: Int, point: ReviewPoint): List<SearchCandidate> {
    val board = BoardState(size)
    val total = point.visits.coerceAtLeast(1).toFloat()
    return point.candidates.mapIndexedNotNull { order, candidate ->
        val v = board.fromGtpCoord(candidate.move) ?: return@mapIndexedNotNull null
        // Keep pass in the ordering so a second-best point never receives the green rim.
        SearchCandidate(v, candidate.visits.toLong(), (candidate.visits / total).coerceIn(0f, 1f),
            order, candidate.blackRate)
    }
}

@Composable
internal fun ReviewBoard(
    boardSize: Int,
    frame: ReviewFrame,
    point: ReviewPoint?,
    showNumbers: Boolean,
    showCandidates: Boolean,
    showOwnership: Boolean,
    interactive: Boolean,
    onPlay: ((Int) -> Unit)?,
    modifier: Modifier,
    /** Fullscreen zoom/pan transform; offsets are pixels from the board's top-left corner. */
    zoom: BoardZoom = BoardZoom.Identity,
    /** Enables pinch-to-zoom and panning. Only fullscreen review turns this on, like the game board. */
    zoomEnabled: Boolean = false,
    onZoomChange: (BoardZoom) -> Unit = {},
    /** Outer spacing kept around the board, matching the play board's personalization setting. */
    outerPadding: Dp = 8.dp,
) {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current.density
    val renderer = remember(context) { BoardArtRenderer(context) }
    DisposableEffect(renderer) { onDispose { renderer.release() } }
    val candidates = remember(boardSize, point, showCandidates) {
        if (showCandidates && point != null) reviewCandidates(boardSize, point) else emptyList()
    }
    val recommendation = remember(boardSize, point, showCandidates) {
        if (!showCandidates) null else point?.let(::reviewBestMove)?.let { BoardState(boardSize).fromGtpCoord(it) }
    }
    val currentPlay by rememberUpdatedState(onPlay)
    val currentZoom = rememberUpdatedState(zoom)
    val currentOnZoomChange = rememberUpdatedState(onZoomChange)
    BoxWithConstraints(modifier.padding(outerPadding), contentAlignment = Alignment.Center) {
        val side = BoardViewport.fitSide(maxWidth.value, maxHeight.value).coerceAtLeast(1f).dp
        val sidePx = with(LocalDensity.current) { side.toPx() }
        // Rotation or a fold can change the board side while a zoom is active: pull the pan back in range.
        LaunchedEffect(sidePx, zoomEnabled) {
            if (zoomEnabled) {
                val clamped = currentZoom.value.coerceTo(sidePx)
                if (clamped != currentZoom.value) currentOnZoomChange.value(clamped)
            }
        }
        // The gesture viewport fills the whole available area, so the enlarged fullscreen board stays
        // interactive even where it extends past its original square, exactly like BoardView.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .then(
                    if (zoomEnabled) {
                        Modifier.pointerInput(density) {
                            detectTransformGestures(panZoomLock = false) { centroid, pan, zoomChange, _ ->
                                val width = size.width.toFloat()
                                val height = size.height.toFloat()
                                val side = min(width, height)
                                val originX = (width - side) / 2f
                                val originY = (height - side) / 2f
                                val before = currentZoom.value
                                val after = before.transform(
                                    side = side,
                                    centroidX = centroid.x - originX,
                                    centroidY = centroid.y - originY,
                                    panX = pan.x,
                                    panY = pan.y,
                                    zoomDelta = zoomChange,
                                )
                                if (after != before) currentOnZoomChange.value(after)
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (interactive && onPlay != null) {
                        Modifier.pointerInput(boardSize, density) {
                            detectTapGestures { pos ->
                                val width = size.width.toFloat()
                                val height = size.height.toFloat()
                                val side = min(width, height)
                                val originX = (width - side) / 2f
                                val originY = (height - side) / 2f
                                val z = currentZoom.value
                                // Undo the fullscreen zoom/pan before hit-testing the board geometry.
                                val localX = z.contentX(pos.x - originX)
                                val localY = z.contentY(pos.y - originY)
                                if (localX in 0f..side && localY in 0f..side) {
                                    val geometry = BoardGeometry.create(side, density, boardSize)
                                    geometry.hitVertex(localX, localY)?.let { currentPlay?.invoke(it) }
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                ),
        ) {
            Box(
                modifier = Modifier
                    .size(side)
                    .align(Alignment.Center)
                    .graphicsLayer {
                        if (zoomEnabled) {
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = zoom.scale
                            scaleY = zoom.scale
                            translationX = zoom.offsetX
                            translationY = zoom.offsetY
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    if (size.minDimension <= 1f) return@Canvas
                    renderer.draw(
                        canvas = drawContext.canvas.nativeCanvas,
                        widthPx = size.width.roundToInt(), heightPx = size.height.roundToInt(),
                        density = density, boardSize = boardSize, grid = frame.grid,
                        lastMove = frame.last?.takeUnless { it.pass }?.vertex,
                        previewVertex = null, currentPlayer = frame.nextPlayer, aiPlanVertex = recommendation,
                        tipVertices = emptyList(), moveNumbers = frame.numbers.takeIf { showNumbers },
                        searchCandidates = candidates,
                    )
                    val ownership = point?.ownership.orEmpty()
                    if (showOwnership && ownership.size == frame.grid.size) {
                        val g = BoardGeometry.create(size.minDimension, density, boardSize)
                        ownership.forEachIndexed { index, value ->
                            if (!value.isFinite() || abs(value) < .05f) return@forEachIndexed
                            val black = value > 0f
                            val color = if (black) Color.Black else Color.White
                            val center = Offset(g.x(index % boardSize), g.y(index / boardSize))
                            val occupied = frame.grid[index] != ' ' || candidates.any { it.vertex == index } || index == recommendation
                            // Keep move numbers legible; on stones, annotate only predicted opponent control.
                            if (occupied && frame.grid[index] == (if (black) 'B' else 'W')) return@forEachIndexed
                            val half = g.cell * (if (occupied) .13f else .34f) * abs(value).coerceAtMost(1f)
                            val origin = if (occupied) center + Offset(g.cell * .29f, g.cell * .29f) else center
                            drawRect(color, origin - Offset(half, half), Size(2 * half, 2 * half), alpha = .78f)
                        }
                    }
                }
            }
        }
        if (zoomEnabled && zoom.isZoomed) BoardZoomResetChip(zoom.scale,
            { currentOnZoomChange.value(BoardZoom.Identity) },
            Modifier.align(Alignment.TopEnd).padding(8.dp))
    }
}
