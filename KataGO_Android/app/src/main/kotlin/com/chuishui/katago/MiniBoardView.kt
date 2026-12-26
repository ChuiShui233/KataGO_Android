/*
 * Cropped AI-suggestion board. Its rendering now shares the native kaya/stone artwork from BoardArt.kt,
 * adapted from Masame (https://github.com/Slymaster/masame), Copyright (c) 2026 Sylvain Rey, MIT.
 * See THIRD_PARTY_NOTICES.md and assets/licenses/masame-MIT.txt.
 */
package com.chuishui.katago

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Renders a cropped window of the board around the suggested move points from
 * an AI answer. Generates a [android.graphics.Bitmap] snapshot with Android Canvas,
 * then displays it as an [Image]. This avoids Compose Canvas measurement issues inside
 * scrollable containers. The crop and tip semantics are unchanged; only the artwork moved
 * to the shared top-down kaya board and volumetric stone sprites.
 */
@Composable
fun CroppedBoardView(
    boardSize: Int,
    grid: List<Char>,
    tipVertices: List<Int>,
    modifier: Modifier = Modifier,
) {
    if (tipVertices.isEmpty()) return
    val n = boardSize

    // Compute the bounding box of the tips.
    var minR = Int.MAX_VALUE
    var maxR = Int.MIN_VALUE
    var minC = Int.MAX_VALUE
    var maxC = Int.MIN_VALUE
    tipVertices.forEach { idx ->
        if (idx in 0 until n * n) {
            val r = idx / n
            val c = idx % n
            if (r < minR) minR = r
            if (r > maxR) maxR = r
            if (c < minC) minC = c
            if (c > maxC) maxC = c
        }
    }
    if (maxR < minR || maxC < minC) return
    val margin = 2
    var top = (minR - margin).coerceIn(0, n - 1)
    var bottom = (maxR + margin).coerceIn(0, n - 1)
    var left = (minC - margin).coerceIn(0, n - 1)
    var right = (maxC + margin).coerceIn(0, n - 1)
    // Make it square-ish (grow along the smaller axis).
    val h = bottom - top
    val w = right - left
    val target = maxOf(h, w)
    val growH = target - h
    val growW = target - w
    top = (top - growH / 2).coerceIn(0, n - 1)
    bottom = (top + target).coerceIn(0, n - 1)
    left = (left - growW / 2).coerceIn(0, n - 1)
    right = (left + target).coerceIn(0, n - 1)
    if (bottom - top < target) top = (bottom - target).coerceIn(0, n - 1)
    if (right - left < target) left = (right - target).coerceIn(0, n - 1)
    val rows = bottom - top + 1
    val cols = right - left + 1
    val tipSet = tipVertices.toSet()

    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current.density
    val px = (240f * density).roundToInt().coerceIn(480, 720)
    val snapshot = remember(boardSize, grid, tipVertices, top, left, rows, cols, px) {
        // The renderer (and its per-bubble sprite cache) only lives for this snapshot; the shared kaya bitmap
        // stays cached for the process and the message keeps only its final thumbnail bitmap.
        BoardArtRenderer(context).use { renderer ->
            renderer.renderCropped(
                px = px,
                boardSize = boardSize,
                grid = grid,
                topRow = top,
                leftCol = left,
                rows = rows,
                cols = cols,
                tipVertices = tipSet,
            )
        }
    }
    Image(
        bitmap = snapshot.asImageBitmap(),
        contentDescription = null,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .aspectRatio(1f),
        contentScale = ContentScale.Fit,
    )
}
