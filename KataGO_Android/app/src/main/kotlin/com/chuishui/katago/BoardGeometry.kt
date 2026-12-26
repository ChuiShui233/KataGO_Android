package com.chuishui.katago

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Logical layout shared by drawing and hit-testing so a tap always lands on the intersection under the finger. */
data class BoardGeometry(
    val n: Int,
    val viewportSize: Float,
    val boardLeft: Float,
    val boardTop: Float,
    val boardSize: Float,
    val boardThickness: Float,
    val gridLeft: Float,
    val gridTop: Float,
    val cell: Float,
    val stoneRadius: Float,
    val labelFontPx: Float,
    val labelOffset: Float,
) {
    val boardRight: Float get() = boardLeft + boardSize
    val boardBottom: Float get() = boardTop + boardSize
    val gridRight: Float get() = x(n - 1)
    val gridBottom: Float get() = y(n - 1)

    fun x(col: Int): Float = gridLeft + col * cell
    fun y(row: Int): Float = gridTop + row * cell

    fun vertexCenter(vertex: Int): FloatArray? {
        if (vertex !in 0 until n * n) return null
        return floatArrayOf(x(vertex % n), y(vertex / n))
    }

    /** Nearest intersection; returns null outside the board's rounded half-cell border. */
    fun hitVertex(px: Float, py: Float): Int? {
        val col = ((px - gridLeft) / cell).roundToInt()
        val row = ((py - gridTop) / cell).roundToInt()
        if (col !in 0 until n || row !in 0 until n) return null
        return row * n + col
    }

    companion object {
        /**
         * Coordinates use the four-side layout from Masame's `geom()` so labels never sit on stones, including on
         * 19x19 phones. The wooden top face fills the whole square viewport: spacing around the board comes from the
         * caller's configurable outer padding instead of a baked-in inset, so a spacing of zero reaches the edges.
         */
        fun create(viewportSize: Float, density: Float, n: Int): BoardGeometry {
            require(viewportSize > 0f && density > 0f && n >= 2) { "Invalid board geometry" }
            val size = viewportSize
            val boardLeft = 0f
            val boardTop = boardLeft
            val boardSize = size
            val thickness = size * 0.016f

            val fontDp = min(13f, max(9.5f, (size / density) * 0.0155f))
            val fontPx = fontDp * density
            val span = n - 1
            // A 0.78-cell margin is enough for the four-side labels: they are centred inside it instead of
            // being pushed towards the outer edge. Only very small viewports need to shrink the grid further
            // to keep two-digit row labels on the wooden face.
            var cell = boardSize / (span + 1.56f)
            val minLabelMargin = fontPx * 1.2f
            val labelBudget = (boardSize - 2f * minLabelMargin) / span
            if (labelBudget > 0f) cell = min(cell, labelBudget)
            cell = cell.coerceAtLeast(1f)

            val margin = (boardSize - span * cell) / 2f
            return BoardGeometry(
                n = n,
                viewportSize = size,
                boardLeft = boardLeft,
                boardTop = boardTop,
                boardSize = boardSize,
                boardThickness = thickness,
                gridLeft = boardLeft + margin,
                gridTop = boardTop + margin,
                cell = cell,
                stoneRadius = cell * 0.49f,
                labelFontPx = fontPx,
                labelOffset = margin / 2f,
            )
        }
    }
}

/** Fits the square board inside both axes, so an unfolded or rotated foldable never pushes play off-screen. */
object BoardViewport {
    fun fitSide(maxWidthDp: Float, maxHeightDp: Float): Float {
        val width = maxWidthDp.takeIf { it.isFinite() && it > 0f } ?: return 0f
        val height = maxHeightDp.takeIf { it.isFinite() && it > 0f }
        return if (height == null) width else min(width, height)
    }
}

enum class GameLayoutMode {
    /** Phone portrait: board above the controls/commentary, with the existing guide pager. */
    SINGLE_PANE,

    /** Unfolded foldable/tablet/landscape: full board on the left, analysis and controls on the right. */
    TWO_PANE,
}

/** Chooses an expanded game layout from the *actual* window constraints, independent of device model or hinge. */
object GameLayoutPolicy {
    fun modeFor(widthDp: Float, heightDp: Float): GameLayoutMode {
        if (!widthDp.isFinite() || !heightDp.isFinite() || widthDp <= 0f || heightDp <= 0f) {
            return GameLayoutMode.SINGLE_PANE
        }
        return if (widthDp >= 600f || (widthDp > heightDp && widthDp >= 480f)) {
            GameLayoutMode.TWO_PANE
        } else {
            GameLayoutMode.SINGLE_PANE
        }
    }
}
