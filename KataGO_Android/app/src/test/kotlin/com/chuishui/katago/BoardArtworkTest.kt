package com.chuishui.katago

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardArtworkTest {

    @Test
    fun viewportFitsTallPhoneAndUnfoldedLandscape() {
        assertEquals(360f, BoardViewport.fitSide(360f, 800f), 0f)
        assertEquals(480f, BoardViewport.fitSide(840f, 480f), 0f)
        assertEquals(600f, BoardViewport.fitSide(600f, Float.POSITIVE_INFINITY), 0f)
        assertEquals(0f, BoardViewport.fitSide(0f, 500f), 0f)
    }

    @Test
    fun expandedFoldablesAndLandscapePhonesUseTwoPaneLayout() {
        // Unfolded Galaxy Z Fold-class inner display in portrait, plus landscape/tablet windows.
        assertEquals(GameLayoutMode.TWO_PANE, GameLayoutPolicy.modeFor(673f, 841f))
        assertEquals(GameLayoutMode.TWO_PANE, GameLayoutPolicy.modeFor(900f, 500f))
        assertEquals(GameLayoutMode.TWO_PANE, GameLayoutPolicy.modeFor(640f, 320f))
        // Cover display and normal phones stay on the single-pane pager layout.
        assertEquals(GameLayoutMode.SINGLE_PANE, GameLayoutPolicy.modeFor(360f, 800f))
        assertEquals(GameLayoutMode.SINGLE_PANE, GameLayoutPolicy.modeFor(412f, 915f))
        assertEquals(GameLayoutMode.SINGLE_PANE, GameLayoutPolicy.modeFor(Float.NaN, 800f))
    }

    @Test
    fun geometryIsSymmetricAndKeepsStonesInsideBoardForAllSizes() {
        for (n in listOf(9, 13, 19)) {
            for (density in listOf(1f, 2.75f, 3.5f)) {
                for (side in listOf(320f, 540f, 840f, 1200f)) {
                    val g = BoardGeometry.create(side, density, n)
                    assertTrue("cell must be positive", g.cell > 0f)
                    // The board fills its viewport; visible margins are controlled solely by the spacing setting.
                    assertEquals(0f, g.boardLeft, 0f)
                    assertEquals(0f, g.boardTop, 0f)
                    assertEquals(side, g.boardSize, 0.001f)
                    assertEquals(side, g.boardRight, 0f)
                    assertEquals(side, g.boardBottom, 0f)
                    assertEquals(g.cell * 0.49f, g.stoneRadius, 0.0001f)
                    assertEquals(g.gridLeft - g.boardLeft, g.boardRight - g.gridRight, 0.01f)
                    assertEquals(g.gridTop - g.boardTop, g.boardBottom - g.gridBottom, 0.01f)
                    assertTrue("grid must stay on the top face", g.gridLeft > g.boardLeft && g.gridTop > g.boardTop)
                    assertTrue("grid must stay on the top face", g.gridRight < g.boardRight && g.gridBottom < g.boardBottom)
                    assertTrue("stones must not overlap", g.stoneRadius * 2f < g.cell)
                    assertTrue(g.labelFontPx >= 9.5f * density - 0.01f)
                    assertTrue(g.labelFontPx <= 13f * density + 0.01f)
                    // Coordinate labels on all four sides must stay on the wooden face at every size.
                    assertTrue(g.gridLeft - g.labelOffset - g.labelFontPx / 2f >= g.boardLeft - 0.01f)
                    assertTrue(g.gridRight + g.labelOffset + g.labelFontPx / 2f <= g.boardRight + 0.01f)
                    // Labels sit exactly in the middle of the shortened grid-to-edge band.
                    assertEquals((g.gridLeft - g.boardLeft) / 2f, g.labelOffset, 0.0001f)
                }
            }
        }
    }

    @Test
    fun everyIntersectionRoundTripsThroughHitTesting() {
        for (n in listOf(9, 13, 19)) {
            val g = BoardGeometry.create(900f, 3f, n)
            for (row in 0 until n) {
                for (col in 0 until n) {
                    val expected = row * n + col
                    assertEquals(expected, g.hitVertex(g.x(col), g.y(row)))
                    assertEquals(expected, g.hitVertex(g.x(col) + g.cell * 0.47f, g.y(row) - g.cell * 0.47f))
                    val center = g.vertexCenter(expected)
                    assertNotNull(center)
                    assertEquals(g.x(col), center!![0], 0f)
                    assertEquals(g.y(row), center[1], 0f)
                }
            }
            assertNull(g.hitVertex(0f, 0f))
            assertNull(g.hitVertex(g.boardRight + g.cell, g.boardBottom + g.cell))
            assertNull(g.vertexCenter(-1))
            assertNull(g.vertexCenter(n * n))
        }
    }

    @Test
    fun stoneCentersScaleWithFoldableViewportAndStayCentered() {
        val phone = BoardGeometry.create(360f * 3f, 3f, 19)
        val unfolded = BoardGeometry.create(720f * 3f, 3f, 19)
        // With the tighter label band the grid is no longer budget-limited on phones, so doubling the
        // viewport doubles both cell and stone radius exactly.
        assertTrue(unfolded.stoneRadius >= phone.stoneRadius * 2f - 0.001f)
        assertTrue(unfolded.cell / phone.cell < 2.5f)
        // Center intersections stay centered at every size.
        assertEquals(unfolded.boardLeft + unfolded.boardSize / 2f, unfolded.x(9), 0.01f)
        assertEquals(unfolded.boardTop + unfolded.boardSize / 2f, unfolded.y(9), 0.01f)
    }

    @Test
    fun coordinateAndStarHelpersRemainCompatible() {
        assertEquals("A", columnLabel(0))
        assertEquals("H", columnLabel(7))
        assertEquals("J", columnLabel(8))
        assertEquals("T", columnLabel(18))
        assertEquals(9, starPoints(9).size)
        assertEquals(9, starPoints(13).size)
        assertEquals(9, starPoints(19).size)
    }
}
