package com.chuishui.katago

import com.chuishui.katago.go.BoardState.Move
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class ReviewMarkdownTest {
    private val game = ReviewRecord("对局 | [link](file)\n<img>", 9,
        listOf(Move(0, 'B'), Move(-1, 'W', true), Move(11, 'B')), player = 'W')
    private fun snapshot(points: Map<Int, ReviewPoint>) = ReportSnapshot(game, points, "9 × 9 · W+R",
        "${points.size} / 4", listOf("normal", "watch", "minor", "major", "critical"), Locale.US) {
        when (it) {
            R.string.side_black -> "Black"
            R.string.side_white -> "White"
            R.string.pass -> "pass"
            R.string.report_mistakes -> "Mistakes"
            else -> "label"
        }
    }

    @Test fun reportContainsRealStepsAndDoesNotFillGaps() {
        val report = snapshot(mapOf(1 to ReviewPoint(.25f, -4f, listOf("D4"), 64),
            2 to ReviewPoint(.75f, 6f, listOf("D5"), 64)))
        val md = report.markdown()
        assertTrue(md.contains("## Mistakes · 1"))
        assertTrue(md.contains("White ★"))
        assertTrue(md.contains("| 2 | White pass | D4 | 75% → 25% | 50% | 10 |"))
        assertTrue(md.contains("| 2 | White pass | D4 | 75% | 25% | 6 | 64 |"))
        assertTrue(md.contains("| 3 | Black C8 | D5 | — | — | — | — |"))
        assertTrue(md.contains("2 / 4"))
        assertFalse(md.contains("NaN"))
    }

    @Test fun escapesTitleAndSupportsNoAnalysis() {
        val md = snapshot(emptyMap()).markdown()
        assertTrue(md.lineSequence().first().contains("对局 \\| \\[link\\](file) &lt;img&gt;"))
        assertFalse(md.contains("## Mistakes"))
        assertTrue(md.contains("0 / 4"))
        assertTrue(md.contains("| 1 | Black A9 | — | — | — | — | — |"))
    }

    @Test fun filenameIsBoundedAndHasMarkdownExtension() {
        assertEquals("KataGo-review.md", reportFileName(" .. "))
        val title = reportFileName("a/b:c?" + "棋".repeat(100))
        assertTrue(title.endsWith(".md"))
        assertTrue(title.toByteArray().size < 255)
        assertFalse(title.any { it in "/:?" })
    }
}
