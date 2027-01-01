/*
 * Rendering adapted from Masame (https://github.com/Slymaster/masame), Copyright (c) 2026 Sylvain Rey, MIT.
 * See THIRD_PARTY_NOTICES.md and assets/licenses/masame-MIT.txt. This Android version keeps the original
 * BoardView contract and replaces the Compose primitives with the hybrid Bitmap/Canvas renderer in BoardArt.kt.
 */
package com.chuishui.katago

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.chuishui.katago.go.BoardState
import com.chuishui.katago.go.moveNumbersForBoard
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.currentCoroutineContext

/**
 * Top-down kaya board with pre-rendered, volumetric slate/shell stones. Touch coordinates, last-move ring,
 * tap-to-confirm ghost, AI plan and coach tips all use the same geometry and keep the existing callbacks.
 *
 * The square board is limited by both available width and height. On a tall phone this is the previous
 * full-width layout; when a foldable unfolds or rotates, the board shrinks to fit instead of pushing controls
 * below the fold.
 */
@Composable
fun BoardView(
    board: BoardState,
    lastMove: Int?,
    previewVertex: Int?,
    aiPlanVertex: Int?,
    onTap: (Int) -> Unit,
    tipVertices: List<Int> = emptyList(),
    showMoveNumbers: Boolean = true,
    modifier: Modifier = Modifier,
    searchCandidates: List<SearchCandidate> = emptyList(),
    outerPadding: Dp = 8.dp,
    animationsEnabled: Boolean = true,
    focusVertex: Int? = null,
    /** Fullscreen zoom/pan transform; offsets are pixels from the board's top-left corner. */
    zoom: BoardZoom = BoardZoom.Identity,
    /** Enables pinch-to-zoom and panning. Only fullscreen play turns this on. */
    zoomEnabled: Boolean = false,
    onZoomChange: (BoardZoom) -> Unit = {},
) {
    val n = board.size
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current.density
    val renderer = remember(context) { BoardArtRenderer(context) }
    DisposableEffect(renderer) {
        onDispose { renderer.release() }
    }
    val motion = remember(board, n, animationsEnabled) { BoardMotion() }
    val motionClock = remember(motion) { doubleArrayOf(SystemClock.uptimeMillis().toDouble(), 0.0) }
    val motionFrame = remember(motion) { mutableStateOf<BoardMotionFrame?>(null) }
    val motionPosition = remember(motion) { mutableStateOf<Pair<List<Char>, Char>?>(null) }
    // BoardState is a mutable engine mirror. Capture values, not its mutable list identity, for effect keys.
    val gridSnapshot = board.grid.toList()
    val moveCount = board.moves.size
    val player = board.currentPlayer
    LaunchedEffect(motion, gridSnapshot, moveCount, player, searchCandidates, animationsEnabled) {
        if (!animationsEnabled) {
            // Static rendering: stones and search candidates appear at their final appearance immediately.
            motionFrame.value = null
            motionPosition.value = null
            return@LaunchedEffect
        }
        val durationScale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        fun timeMs(): Long {
            val now = SystemClock.uptimeMillis().toDouble()
            motionClock[1] += (now - motionClock[0]).coerceAtLeast(0.0) / durationScale.coerceAtLeast(0.01f)
            motionClock[0] = now
            return motionClock[1].toLong()
        }
        if (durationScale <= 0f) {
            motion.update(gridSnapshot, moveCount, emptyList(), player, timeMs())
            motionClock[1] += 1000.0
            motionFrame.value = null
            return@LaunchedEffect
        }
        motion.update(gridSnapshot, moveCount, searchCandidates, player, timeMs())
        motionPosition.value = gridSnapshot to player
        motionFrame.value = motion.frame(timeMs())
        while (motionFrame.value?.needsFrame == true) {
            withFrameNanos { motionFrame.value = motion.frame(timeMs()) }
        }
    }

    val currentZoom = rememberUpdatedState(zoom)
    val currentOnZoomChange = rememberUpdatedState(onZoomChange)
    val currentOnTap = rememberUpdatedState(onTap)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(outerPadding),
    ) {
        val sideDp = BoardViewport.fitSide(maxWidth.value, maxHeight.value).coerceAtLeast(1f).dp
        val sidePx = with(LocalDensity.current) { sideDp.toPx() }
        // Rotation or a fold can change the board side while a zoom is active: pull the pan back in range.
        LaunchedEffect(sidePx, zoomEnabled) {
            if (zoomEnabled) {
                val clamped = currentZoom.value.coerceTo(sidePx)
                if (clamped != currentZoom.value) currentOnZoomChange.value(clamped)
            }
        }
        // The gesture viewport fills the whole available area, so the enlarged fullscreen board stays
        // interactive even where it extends past its original square.
        Box(
            modifier = Modifier
                .fillMaxSize()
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
                .pointerInput(n, density) {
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
                            val geometry = BoardGeometry.create(side, density, n)
                            geometry.hitVertex(localX, localY)?.let { currentOnTap.value(it) }
                        }
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .size(sideDp)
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
                    drawIntoCanvas { composeCanvas ->
                        renderer.draw(
                            canvas = composeCanvas.nativeCanvas,
                            widthPx = size.width.roundToInt(),
                            heightPx = size.height.roundToInt(),
                            density = density,
                            boardSize = n,
                            grid = board.grid,
                            lastMove = lastMove,
                            previewVertex = previewVertex,
                            currentPlayer = board.currentPlayer,
                            aiPlanVertex = aiPlanVertex,
                            tipVertices = tipVertices,
                            moveNumbers = if (showMoveNumbers) moveNumbersForBoard(board) else null,
                            searchCandidates = searchCandidates,
                            motion = motionFrame.value.takeIf { motionPosition.value == (gridSnapshot to player) },
                            focusVertex = focusVertex,
                        )
                    }
                }
            }
        }
    }
}

/** Standard Go column letter, skipping "I" (A..T). */
fun columnLabel(c: Int): String {
    val idx = c + if (c >= 8) 1 else 0
    return ('A'.code + idx).toChar().toString()
}

fun starPoints(n: Int): List<Pair<Int, Int>> {
    val star = when (n) {
        19 -> listOf(3, 9, 15) to listOf(3, 9, 15)
        13 -> listOf(3, 6, 9) to listOf(3, 6, 9)
        9 -> listOf(2, 4, 6) to listOf(2, 4, 6)
        else -> listOf(0) to listOf(0)
    }
    val rows = star.first
    val cols = star.second
    val points = mutableListOf<Pair<Int, Int>>()
    for (r in rows) for (c in cols) points.add(r to c)
    return points
}
