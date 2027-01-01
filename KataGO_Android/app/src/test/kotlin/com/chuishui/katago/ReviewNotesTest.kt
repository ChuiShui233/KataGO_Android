package com.chuishui.katago

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.chuishui.katago.go.BoardState.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewNotesTest {
    private val points = mapOf(
        0 to ReviewPoint(.6f, 3f, listOf("C3"), 64),
        1 to ReviewPoint(.3f, -3f, listOf("D4"), 64),
        2 to ReviewPoint(.31f, -3f, listOf("E5"), 64),
    )
    private val game = ReviewRecord("SecretTitle", 9, listOf(Move(1, 'B'), Move(10, 'W')), rules = "chinese", komi = 7.0)

    @Test fun aiNotesAppendWithoutChangingOriginalNotes() {
        val original = "## 我的想法\n- 保留这一段  \n"
        val merged = mergeAiNotes(
            existing = mapOf(1 to original),
            suggestions = mapOf(1 to "**要点**\n- 学习建议", 2 to "简明笔记"),
            sectionTitle = "AI 教练笔记",
        )
        assertEquals(2, merged.added)
        assertTrue(merged.updated.getValue(1).startsWith(original))
        assertTrue(merged.updated.getValue(1).contains("---"))
        assertTrue(merged.updated.getValue(1).endsWith("#### AI 教练笔记\n\n**要点**\n- 学习建议"))
        assertEquals("#### AI 教练笔记\n\n简明笔记", merged.updated.getValue(2))
        val again = mergeAiNotes(merged.updated, mapOf(1 to "**要点**\n- 学习建议"), "AI 教练笔记")
        assertEquals(0, again.added)
        assertEquals(1, again.skippedDuplicate)
        assertEquals(merged.updated, again.updated)
    }

    @Test fun oversizedAppendIsSkippedWithoutLosingUserText() {
        val original = "用户笔记" + "x".repeat(40)
        val result = mergeAiNotes(mapOf(0 to original), mapOf(0 to "y".repeat(50)), "AI", maxLength = 80)
        assertEquals(0, result.added)
        assertEquals(1, result.skippedLimit)
        assertEquals(original, result.updated.getValue(0))
    }

    @Test fun markdownSupportsHeadingsEmphasisListsQuotesCodeAndRules() {
        val palette = NoteMarkdownPalette(Color.Blue, Color.Gray, Color.Gray, Color(0xFFEEEEEE), Color.Black)
        val raw = "# 标题\n**重点** 与 *斜体* 和 ~~删除~~ 以及 `code` 和 [链接](https://example.com)\n- 条目\n1. 第一\n> 引用\n- [x] 完成\n---\n```kt\nval a = 1\n```"
        val rendered = parseReviewNoteMarkdown(raw, palette)
        val text = rendered.text
        assertTrue(text.contains("标题"))
        assertTrue(text.contains("重点"))
        assertFalse(text.contains("**"))
        assertFalse(text.contains("`code`"))
        assertTrue(text.contains("• 条目"))
        assertTrue(text.contains("1. 第一"))
        assertTrue(text.contains("│ 引用"))
        assertTrue(text.contains("☑ 完成"))
        assertTrue(text.contains("val a = 1"))
        assertTrue(rendered.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
        assertTrue(rendered.spanStyles.any { it.item.fontStyle == FontStyle.Italic })
        assertTrue(rendered.spanStyles.any { it.item.textDecoration == TextDecoration.LineThrough })
        assertTrue(rendered.spanStyles.any { it.item.color == Color.Blue })
        assertTrue(rendered.spanStyles.any { it.item.background == Color(0xFFEEEEEE) })
    }

    @Test fun markdownHandlesTaskItemsWithoutTrailingText() {
        val palette = NoteMarkdownPalette(Color.Blue, Color.Gray, Color.Gray, Color(0xFFEEEEEE), Color.Black)
        val rendered = parseReviewNoteMarkdown("- [ ]\n- [x]\n", palette)
        assertTrue(rendered.text.contains("☐"))
        assertTrue(rendered.text.contains("☑"))
        assertFalse(rendered.text.contains("•"))
    }

    @Test fun noteTargetsNeedFullAnalysisAndSplitIntoBatches() {
        assertEquals(listOf(1), reviewNoteTargets(game, points, ReviewNoteScope.KEY_MOVES))
        assertEquals(listOf(1, 2), reviewNoteTargets(game, points, ReviewNoteScope.ALL_MOVES))
        assertTrue(reviewNoteTargets(game, points - 1, ReviewNoteScope.ALL_MOVES).isEmpty())
        assertTrue(reviewNoteTargets(game, points, ReviewNoteScope.KEY_MOVES).all { it in 1..game.moves.size })
        assertEquals(listOf((1..8).toList(), listOf(9, 10, 11)), reviewNoteBatches((1..11).toList(), 8))
        assertEquals(listOf((1..5).toList(), (6..10).toList(), listOf(11)), reviewNoteBatches((1..11).toList(), 5))
        assertEquals(listOf(1, 2), reviewNoteBatches(listOf(2, 1, 2), 8).single())
    }

    @Test fun requestUsesGroundingDataAndCustomPromptAndStopsAtRequestedSteps() {
        val request = reviewNoteRequest(game, points, listOf(1), ReviewNoteScope.KEY_MOVES, "zh-CN", "请像朋友一样解释。")!!
        assertTrue(request.userPrompt.contains("STEP 1"))
        assertFalse(request.userPrompt.contains("STEP 2"))
        assertFalse(request.userPrompt.contains("SecretTitle"))
        assertTrue(request.userPrompt.contains("AI_top=C3"))
        assertTrue(request.userPrompt.contains("winLoss=30.0pp"))
        assertTrue(request.systemPrompt.contains("请像朋友一样解释。"))
        assertTrue(request.systemPrompt.contains("Never invent moves"))
        assertEquals(com.chuishui.katago.ai.model.ResponseFormat.JSON, request.responseFormat)
        assertTrue(request.tools.isEmpty())
        val all = reviewNoteRequest(game, points, listOf(1, 2), ReviewNoteScope.ALL_MOVES, "zh-CN")!!
        assertTrue(all.systemPrompt.contains("Scope ALL_MOVES"))
        assertTrue(all.userPrompt.contains("STEP 2"))
    }

    @Test fun parserAcceptsFencesFiltersDisallowedAndAppliesSafetyLimits() {
        val raw = "```json\n{\"notes\":[{\"step\":2,\"markdown\":\"  **好棋** [tip]D4[/tip]  \"},{\"step\":1,\"markdown\":\"ok\"},{\"step\":99,\"markdown\":\"wrong\"},{\"step\":1,\"markdown\":\"duplicate\"}]}\n```"
        val parsed = parseReviewNoteSuggestions(raw, listOf(1, 2))
        assertEquals(listOf(1, 2), parsed.map { it.step })
        assertEquals("ok", parsed[0].markdown)
        assertEquals("**好棋** **D4**", parsed[1].markdown)
        val long = parseReviewNoteSuggestions("{\"notes\":[{\"step\":1,\"markdown\":\"" + "长".repeat(2000) + "\"}]}", listOf(1)).single()
        assertEquals(1200, long.markdown.length)
        val array = parseReviewNoteSuggestions("[{\"step\":\"1\",\"markdown\":\"plain\"}]", listOf(1))
        assertEquals("plain", array.single().markdown)
        assertNotNull(parseReviewNoteSuggestions("prefix {\"notes\":[{\"step\":1,\"markdown\":\"a\"}]} suffix", listOf(1)).singleOrNull())
        assertThrows(IllegalArgumentException::class.java) { parseReviewNoteSuggestions("not json", listOf(1)) }
        assertThrows(IllegalArgumentException::class.java) { parseReviewNoteSuggestions("{\"notes\":[{\"step\":2,\"markdown\":\"other\"}]}", listOf(1)) }
        assertThrows(IllegalArgumentException::class.java) { parseReviewNoteSuggestions("{\"notes\":[{\"step\":1,\"markdown\":\"   \"}]}", listOf(1)) }
    }
}
