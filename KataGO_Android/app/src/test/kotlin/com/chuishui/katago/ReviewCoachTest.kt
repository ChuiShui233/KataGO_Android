package com.chuishui.katago

import com.chuishui.katago.ai.model.AiChatMessage
import com.chuishui.katago.go.BoardState.Move
import org.junit.Assert.*
import org.junit.Test

class ReviewCoachTest {
    private val game = ReviewRecord("Private-name.sgf", 9, listOf(Move(1, 'W'), Move(9, 'B')),
        setup = listOf(Move(0, 'B')), komi = 0.5, rules = "japanese", result = "private-result")
    private val data = mapOf(
        0 to ReviewPoint(.6f, 2f, listOf("C9", "B9"), 64),
        1 to ReviewPoint(.8f, 12f, listOf("A8"), 64),
        2 to ReviewPoint(.8f, 12f, listOf("pass"), 64),
    )

    @Test fun usesActualPreMoveBoardAndRecommendationWithoutMetadataOrTools() {
        val request = reviewCoachRequest(game, data, 1, 1, "zh-CN")!!
        assertTrue(request.userPrompt.contains("9 B........"))
        assertTrue(request.userPrompt.contains("Actual #1 W B9"))
        assertTrue(request.userPrompt.contains("PV=C9 B9"))
        assertTrue(request.userPrompt.contains("Selected, B to play: position=1"))
        assertFalse(request.userPrompt.contains("private", ignoreCase = true))
        assertTrue(request.tools.isEmpty())
        assertTrue(request.history.isEmpty())
        assertTrue(request.systemPrompt.contains("Beginner"))
    }

    @Test fun incompleteAnalysisDoesNotGenerateUnsupportedCommentary() {
        assertNull(reviewCoachRequest(game, data - 1, null, 0, "en"))
        assertNull(reviewCoachRequest(game, data - 0, 1, 0, "en"))
        assertNull(reviewCoachRequest(game, data, 3, 0, "en"))
        assertNotNull(reviewCoachRequest(game, data - 2, 1, 0, "en"))
        assertNotNull(reviewCoachRequest(game, data, 0, 0, "en"))
    }

    @Test fun summaryIsGroundedAndCacheSeparatesAnalysisLevelsAndGames() {
        val summary = reviewCoachRequest(game, data, null, 0, "en")!!
        assertTrue(summary.userPrompt.contains("#1 W B9"))
        assertTrue(summary.userPrompt.contains("pointLoss=10.000"))
        assertFalse(summary.userPrompt.contains("private", ignoreCase = true))
        val key = reviewCoachKey("id", summary)
        assertNotEquals(key, reviewCoachKey("other", summary))
        assertNotEquals(key, reviewCoachKey("id", reviewCoachRequest(game, data, null, 3, "en")!!))
        assertNotEquals(key, reviewCoachKey("id", reviewCoachRequest(game, data, 1, 0, "en")!!))
        assertEquals(key, reviewCoachKey("id", reviewCoachRequest(game.copy(title = "renamed"), data, null, 0, "en")!!))
    }

    @Test fun questionsIncludeOnlyBoundedPlainChatAndTheCurrentPosition() {
        val request = reviewCoachRequest(game, data, 2, 0, "en")!!
        val follow = request.reviewFollowUp("why?", "previous explanation", listOf(
            AiChatMessage("tool", "private"), AiChatMessage("user", "earlier", boardSize = 19),
            AiChatMessage("assistant", "x".repeat(2000))))
        assertTrue(follow.userPrompt.contains("Actual #2 B A8"))
        assertTrue(follow.userPrompt.endsWith("why?"))
        assertEquals(4, follow.history.size)
        assertTrue(follow.history.all { it.boardSize == null && it.content.length <= 1600 && it.content != "private" })
        assertTrue(follow.tools.isEmpty())
    }
}
