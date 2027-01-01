package com.chuishui.katago

import kotlin.math.min

/**
 * Immutable zoom/pan transform of the square board inside its viewport, used by fullscreen play.
 *
 * The transform maps a board-local point `p` (pixels from the board's top-left corner) to
 * `screen = offset + scale * p`. The offset is always zero at 1x; when zoomed in it is clamped
 * to `[side - side * scale, 0]` on both axes so the scaled board always covers its original
 * square and can never be dragged out of view.
 */
data class BoardZoom(
    val scale: Float = MIN_SCALE,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
) {
    val isZoomed: Boolean get() = scale > MIN_SCALE + SCALE_EPSILON

    /** Board-local content coordinate under a board-local viewport pixel. */
    fun contentX(screenX: Float): Float = (screenX - offsetX) / scale

    /** Board-local content coordinate under a board-local viewport pixel. */
    fun contentY(screenY: Float): Float = (screenY - offsetY) / scale

    /**
     * Applies one pinch/pan gesture update around [centroidX]/[centroidY] (pixels relative to the
     * board's top-left corner). [panX]/[panY] move the content by that many pixels and [zoomDelta]
     * is the multiplicative scale change reported by the gesture.
     */
    fun transform(
        side: Float,
        centroidX: Float,
        centroidY: Float,
        panX: Float = 0f,
        panY: Float = 0f,
        zoomDelta: Float = 1f,
    ): BoardZoom {
        if (!side.isFinite() || side <= 0f) return Identity
        val safeDelta = if (zoomDelta.isFinite() && zoomDelta > 0f) zoomDelta else 1f
        val safePanX = if (panX.isFinite()) panX else 0f
        val safePanY = if (panY.isFinite()) panY else 0f
        val cx = if (centroidX.isFinite()) centroidX else side / 2f
        val cy = if (centroidY.isFinite()) centroidY else side / 2f
        val newScale = (scale * safeDelta).coerceIn(MIN_SCALE, MAX_SCALE)
        val ratio = newScale / scale
        // Keep the content point under the gesture centroid glued to centroid + pan.
        val nextX = cx + safePanX - ratio * (cx - offsetX)
        val nextY = cy + safePanY - ratio * (cy - offsetY)
        return clamped(newScale, nextX, nextY, side)
    }

    /** Re-clamps the transform after the viewport changes size (rotation, fold or multi-window resize). */
    fun coerceTo(side: Float): BoardZoom {
        if (!side.isFinite() || side <= 0f) return Identity
        return clamped(scale, offsetX, offsetY, side)
    }

    private fun clamped(scaleValue: Float, x: Float, y: Float, side: Float): BoardZoom {
        if (!scaleValue.isFinite() || scaleValue <= MIN_SCALE) return Identity
        val safeScale = scaleValue.coerceIn(MIN_SCALE, MAX_SCALE)
        val minOffset = min(0f, side - side * safeScale)
        return BoardZoom(
            scale = safeScale,
            offsetX = if (x.isFinite()) x.coerceIn(minOffset, 0f) else minOffset / 2f,
            offsetY = if (y.isFinite()) y.coerceIn(minOffset, 0f) else minOffset / 2f,
        )
    }

    companion object {
        const val MIN_SCALE = 1f
        const val MAX_SCALE = 4f
        private const val SCALE_EPSILON = 0.001f
        val Identity = BoardZoom()
    }
}

/** Single place for the visibility rules of the in-game board controls. */
object GameChromePolicy {
    /**
     * True when the game screen should show only the board and the fullscreen toggle. The user
     * setting hides the other controls during play; fullscreen always presents the board alone.
     */
    fun boardOnly(fullscreen: Boolean, hideOtherButtonsDuringPlay: Boolean): Boolean =
        fullscreen || hideOtherButtonsDuringPlay

    /** Pinch-to-zoom and panning are only enabled while the board is fullscreen. */
    fun zoomEnabled(fullscreen: Boolean): Boolean = fullscreen
}
