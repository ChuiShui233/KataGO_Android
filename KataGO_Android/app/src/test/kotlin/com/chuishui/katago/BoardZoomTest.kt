package com.chuishui.katago

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardZoomTest {
    @Test
    fun identityShowsTheWholeBoardUnchanged() {
        val zoom = BoardZoom.Identity
        assertEquals(1f, zoom.scale, 0f)
        assertEquals(0f, zoom.offsetX, 0f)
        assertEquals(0f, zoom.offsetY, 0f)
        assertFalse(zoom.isZoomed)
        assertEquals(321f, zoom.contentX(321f), 0f)
        assertEquals(654f, zoom.contentY(654f), 0f)
    }

    @Test
    fun pinchZoomKeepsTheContentUnderTheFingersInPlace() {
        val side = 1000f
        val zoom = BoardZoom.Identity.transform(
            side = side,
            centroidX = 300f,
            centroidY = 700f,
            zoomDelta = 2f,
        )
        assertEquals(2f, zoom.scale, 0.0001f)
        assertTrue(zoom.isZoomed)
        // The board-local point below the pinch centre stays under the pinch centre.
        assertEquals(300f, zoom.contentX(300f), 0.001f)
        assertEquals(700f, zoom.contentY(700f), 0.001f)
        // A second pinch around another point keeps that point fixed too.
        val second = zoom.transform(
            side = side,
            centroidX = 500f,
            centroidY = 500f,
            zoomDelta = 1.5f,
        )
        assertEquals(3f, second.scale, 0.0001f)
        assertEquals(400f, second.contentX(500f), 0.001f)
        assertEquals(600f, second.contentY(500f), 0.001f)
    }

    @Test
    fun zoomIsClampedBetweenOneAndFourTimes() {
        val max = BoardZoom.Identity.transform(1000f, 500f, 500f, zoomDelta = 10f)
        assertEquals(BoardZoom.MAX_SCALE, max.scale, 0f)
        assertTrue(max.offsetX >= 1000f - 1000f * max.scale - 0.001f && max.offsetX <= 0f)
        assertTrue(max.offsetY >= 1000f - 1000f * max.scale - 0.001f && max.offsetY <= 0f)
        // Pinching back out stops at 1x and snaps the pan back to the origin.
        val back = max.transform(1000f, 123f, 456f, zoomDelta = 0.01f)
        assertEquals(BoardZoom.Identity, back)
        assertFalse(back.isZoomed)
    }

    @Test
    fun panOnlyMovesWhenZoomedAndNeverLeavesBlankSpaceInsideTheBoardSquare() {
        val side = 1000f
        val unbounded = BoardZoom.Identity.transform(side, 500f, 500f, panX = 240f, panY = -180f)
        assertEquals(BoardZoom.Identity, unbounded)
        val zoomed = BoardZoom.Identity.transform(side, 500f, 500f, zoomDelta = 2f)
        assertEquals(-500f, zoomed.offsetX, 0.001f)
        assertEquals(-500f, zoomed.offsetY, 0.001f)
        val panned = zoomed.transform(side, 500f, 500f, panX = 80f, panY = -40f)
        assertEquals(-420f, panned.offsetX, 0.001f)
        assertEquals(-540f, panned.offsetY, 0.001f)
        // Dragging far past an edge clamps at that edge: [side - side*scale, 0].
        val rightBottom = panned.transform(side, 500f, 500f, panX = 100000f, panY = 100000f)
        assertEquals(0f, rightBottom.offsetX, 0f)
        assertEquals(0f, rightBottom.offsetY, 0f)
        val leftTop = panned.transform(side, 500f, 500f, panX = -100000f, panY = -100000f)
        assertEquals(-1000f, leftTop.offsetX, 0.001f)
        assertEquals(-1000f, leftTop.offsetY, 0.001f)
    }

    @Test
    fun resizeReclampsThePanForTheNewBoardSide() {
        val zoomed = BoardZoom.Identity.transform(1000f, 500f, 500f, panX = -100000f, panY = -100000f, zoomDelta = 2f)
        assertEquals(-1000f, zoomed.offsetX, 0.001f)
        // A smaller viewport keeps 2x scale and pulls the old offset into its -800..0 range.
        val smaller = zoomed.coerceTo(800f)
        assertEquals(2f, smaller.scale, 0f)
        assertEquals(-800f, smaller.offsetX, 0.001f)
        assertEquals(-800f, smaller.offsetY, 0.001f)
        // A larger viewport still contains the old offset, so it stays untouched.
        val wider = zoomed.coerceTo(1500f)
        assertEquals(2f, wider.scale, 0f)
        assertEquals(-1000f, wider.offsetX, 0.001f)
        assertEquals(-1000f, wider.offsetY, 0.001f)
        assertEquals(BoardZoom.Identity, zoomed.coerceTo(0f))
    }

    @Test
    fun invalidGestureValuesCannotCorruptTheTransform() {
        val invalid = BoardZoom.Identity.transform(
            side = 1000f,
            centroidX = Float.NaN,
            centroidY = Float.NaN,
            panX = Float.NaN,
            panY = Float.POSITIVE_INFINITY,
            zoomDelta = Float.NaN,
        )
        assertEquals(BoardZoom.Identity, invalid)
        val zoomed = BoardZoom.Identity.transform(1000f, 500f, 500f, zoomDelta = 2f)
        val ignored = zoomed.transform(1000f, 500f, 500f, panX = Float.NaN, zoomDelta = -3f)
        assertEquals(zoomed, ignored)
        assertEquals(BoardZoom.Identity, BoardZoom.Identity.transform(0f, 10f, 10f, zoomDelta = 2f))
    }

    @Test
    fun fullscreenIsBoardOnlyAndTheOnlyModeThatZooms() {
        assertFalse(GameChromePolicy.boardOnly(fullscreen = false, hideOtherButtonsDuringPlay = false))
        assertTrue(GameChromePolicy.boardOnly(fullscreen = false, hideOtherButtonsDuringPlay = true))
        assertTrue(GameChromePolicy.boardOnly(fullscreen = true, hideOtherButtonsDuringPlay = false))
        assertTrue(GameChromePolicy.boardOnly(fullscreen = true, hideOtherButtonsDuringPlay = true))
        assertFalse(GameChromePolicy.zoomEnabled(fullscreen = false))
        assertTrue(GameChromePolicy.zoomEnabled(fullscreen = true))
    }
}
