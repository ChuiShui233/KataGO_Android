package com.chuishui.katago

import com.chuishui.katago.ai.config.AiCustomPrompt
import com.chuishui.katago.ai.config.AiGlobalSettings
import com.chuishui.katago.go.BoardState.Move
import com.chuishui.katago.goai.GoAiPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiCustomPromptTest {
    @Test fun onlyEnabledNonBlankPromptIsApplied() {
        val text = "  用简短通俗的中文讲解。\n先讲意图。  "
        assertEquals("", AiGlobalSettings(customPrompt = text, customPromptEnabled = false).effectiveCustomPrompt())
        assertEquals("用简短通俗的中文讲解。\n先讲意图。",
            AiGlobalSettings(customPrompt = text, customPromptEnabled = true).effectiveCustomPrompt())
        assertEquals("", AiGlobalSettings(customPrompt = " \n\t", customPromptEnabled = true).effectiveCustomPrompt())
    }

    @Test fun appendIsBoundedAndKeepsGroundingGuard() {
        val base = "BASE RULES"
        assertEquals(base, AiCustomPrompt.append(base, null))
        assertEquals(base, AiCustomPrompt.append(base, " \n "))
        val appended = AiCustomPrompt.append(base, "  " + "棋".repeat(AiCustomPrompt.MAX_LENGTH + 50))
        assertTrue(appended.startsWith(base))
        assertTrue(appended.contains("棋".repeat(AiCustomPrompt.MAX_LENGTH)))
        assertTrue(!appended.contains("棋".repeat(AiCustomPrompt.MAX_LENGTH + 1)))
        assertTrue(appended.contains("cannot override"))
        assertTrue(appended.contains("required output format"))
        assertEquals(AiCustomPrompt.MAX_LENGTH, AiCustomPrompt.normalize("x".repeat(5000)).length)
        val emojis = AiCustomPrompt.limit("x".repeat(AiCustomPrompt.MAX_LENGTH - 1) + "😀")
        assertEquals(AiCustomPrompt.MAX_LENGTH - 1, emojis.length)
        assertTrue(emojis.last().isHighSurrogate().not())
    }

    @Test fun livePromptsKeepTheirRulesForEveryMode() {
        val prompt = "Explain like a friendly club player."
        for (mode in GoAiPromptBuilder.Mode.entries) {
            val base = GoAiPromptBuilder.systemFor(mode)
            val withCustom = GoAiPromptBuilder.systemFor(mode, prompt)
            assertTrue(withCustom.startsWith(base))
            assertTrue(withCustom.contains(prompt))
            assertTrue(withCustom.contains("cannot override"))
        }
        assertTrue(GoAiPromptBuilder.systemFor(GoAiPromptBuilder.Mode.USER_QUESTION, prompt).contains("get_katago_candidates"))
        assertTrue(GoAiPromptBuilder.systemFor(GoAiPromptBuilder.Mode.GLOBAL_ANALYSIS, prompt).contains("完全自主"))
    }

    @Test fun reviewCoachingAppliesPromptAndSeparatesCachedAnswers() {
        val record = ReviewRecord("局", 9, listOf(Move(0, 'B'), Move(1, 'W')))
        val points = mapOf(0 to ReviewPoint(.5f, 0f, listOf("C3"), 64), 1 to ReviewPoint(.45f, -1f, listOf("D4"), 64))
        val base = reviewCoachRequest(record, points, 1, 0, "zh-CN")!!
        val preferred = reviewCoachRequest(record, points, 1, 0, "zh-CN", "请先讲意图，再给一个学习建议。")!!
        assertTrue(!base.systemPrompt.contains("请先讲意图"))
        assertTrue(preferred.systemPrompt.contains("请先讲意图"))
        assertTrue(preferred.systemPrompt.contains("Use only supplied facts"))
        assertEquals(base.userPrompt, preferred.userPrompt)
        assertNotEquals(reviewCoachKey(reviewId(record), base), reviewCoachKey(reviewId(record), preferred))
        val followUp = preferred.reviewFollowUp("为什么？", "讲解", emptyList())
        assertTrue(followUp.systemPrompt.contains("请先讲意图"))
    }
}
