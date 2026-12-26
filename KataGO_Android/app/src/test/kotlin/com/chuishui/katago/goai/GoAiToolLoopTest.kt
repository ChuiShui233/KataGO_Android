package com.chuishui.katago.goai

import com.chuishui.katago.FakeConfigSource
import com.chuishui.katago.ai.model.AiCapabilities
import com.chuishui.katago.ai.model.AiRequest
import com.chuishui.katago.ai.model.AiResponse
import com.chuishui.katago.ai.model.AiToolCall
import com.chuishui.katago.ai.model.AiToolDefinition
import com.chuishui.katago.ai.provider.AiProvider
import com.chuishui.katago.ai.provider.ProviderHealth
import com.chuishui.katago.ai.queue.AiRequestQueue
import com.chuishui.katago.ai.registry.AiProviderRegistry
import com.chuishui.katago.ai.router.AiRouter
import com.chuishui.katago.ai.tools.AiTool
import com.chuishui.katago.ai.usage.AiUsageManager
import com.chuishui.katago.ai.log.NoopAiLogger
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class ScriptedProvider(
    private val responses: MutableList<AiResponse>,
) : AiProvider {
    override val id = "scripted"
    override val name = "Scripted"
    override val capabilities = AiCapabilities(supportsToolCalling = true)
    override val health = ProviderHealth()
    val requests = mutableListOf<AiRequest>()

    override suspend fun chat(request: AiRequest): AiResponse {
        requests += request
        return responses.removeAt(0)
    }

    override suspend fun isAvailable(): Boolean = true
}

class GoAiToolLoopTest {

    private fun setup(provider: ScriptedProvider, tool: AiTool?): GoAiCoachImpl {
        val registry = AiProviderRegistry()
        registry.register(provider)
        val config = FakeConfigSource().apply {
            configs[provider.id] = com.chuishui.katago.ai.config.AiProviderConfig(
                id = provider.id,
                enabled = true,
                apiKey = "test-key",
                model = "test-model",
            )
            keys += provider.id
        }
        val router = AiRouter(registry, config, AiUsageManager(), NoopAiLogger)
        val coach = GoAiCoachImpl(router, config, AiRequestQueue())
        return coach
    }

    private class CountingTool(name: String, private val answer: String) : AiTool {
        var calls = 0
        override val definition = AiToolDefinition(name, "test tool")
        override suspend fun execute(arguments: JSONObject): String {
            calls++
            return answer
        }
    }

    @Test
    fun modelToolCallIsExecutedAndResultIsSentBackForFinalAnswer() = runBlocking {
        val provider = ScriptedProvider(
            mutableListOf(
                AiResponse(
                    providerId = "scripted",
                    model = "m",
                    content = "",
                    toolCalls = listOf(AiToolCall("call_1", "get_katago_analysis", "{}")),
                ),
                AiResponse(
                    providerId = "scripted",
                    model = "m",
                    content = "KataGo 显示黑方胜率 55.2%。",
                ),
            ).toMutableList(),
        )
        val analysisTool = CountingTool("get_katago_analysis", """{"available":true,"rootWinrateBlackPct":55.2}""")
        val coach = setup(provider, analysisTool)

        val result = coach.answer("当前胜率？", GoAiContext(tools = listOf(analysisTool)))

        assertEquals("KataGo 显示黑方胜率 55.2%。", result.suggestion)
        assertEquals(1, analysisTool.calls)
        assertEquals(2, provider.requests.size)
        val first = provider.requests[0]
        assertEquals(listOf("get_katago_analysis"), first.tools.map { it.name })
        assertTrue(first.history.isEmpty())
        val second = provider.requests[1]
        val assistantTurn = second.history[0]
        assertEquals("assistant", assistantTurn.role)
        assertEquals("call_1", assistantTurn.toolCalls.single().id)
        val resultTurn = second.history[1]
        assertEquals("tool", resultTurn.role)
        assertEquals("call_1", resultTurn.toolCallId)
        assertEquals("get_katago_analysis", resultTurn.toolName)
        assertTrue(resultTurn.content.contains("55.2"))
        assertTrue(coach.lastRawRequest!!.contains("工具调用"))
    }

    @Test
    fun unknownToolReturnsErrorToModelWithoutCrashing() = runBlocking {
        val provider = ScriptedProvider(
            mutableListOf(
                AiResponse(
                    providerId = "scripted",
                    model = "m",
                    content = "",
                    toolCalls = listOf(AiToolCall("c1", "missing_tool", "{}")),
                ),
                AiResponse(providerId = "scripted", model = "m", content = "无法获取该数据。"),
            ).toMutableList(),
        )
        val coach = setup(provider, null)
        val result = coach.answer("问题", GoAiContext(tools = listOf(CountingTool("known_tool", "{}"))))
        assertEquals("无法获取该数据。", result.suggestion)
        val toolResult = provider.requests[1].history.single { it.role == "tool" }
        assertTrue(toolResult.content.contains("unknown tool"))
    }

    @Test
    fun malformedToolArgumentsAndToolExceptionsBecomeToolErrors() = runBlocking {
        val failing = object : AiTool {
            override val definition = AiToolDefinition("failing", "throws")
            override suspend fun execute(arguments: JSONObject): String = error("boom")
        }
        val provider = ScriptedProvider(
            mutableListOf(
                AiResponse(
                    providerId = "scripted",
                    model = "m",
                    content = "",
                    toolCalls = listOf(
                        AiToolCall("a", "failing", "not-json"),
                        AiToolCall("b", "failing", "{}"),
                    ),
                ),
                AiResponse(providerId = "scripted", model = "m", content = "工具不可用。"),
            ).toMutableList(),
        )
        val coach = setup(provider, null)
        val result = coach.answer("问题", GoAiContext(tools = listOf(failing)))
        assertEquals("工具不可用。", result.suggestion)
        val errors = provider.requests[1].history.filter { it.role == "tool" }
        assertEquals(2, errors.size)
        assertTrue(errors[0].content.contains("invalid arguments"))
        assertTrue(errors[1].content.contains("boom"))
    }

    @Test
    fun toolUnsupportedErrorsAreRecognisedNarrowly() {
        assertTrue(isToolUnsupportedError(com.chuishui.katago.ai.provider.AiException.ServerError("model does not support tools", 400)))
        assertTrue(isToolUnsupportedError(com.chuishui.katago.ai.provider.AiException.ServerError("Unrecognized request argument: tools", 400)))
        assertFalse(isToolUnsupportedError(com.chuishui.katago.ai.provider.AiException.ServerError("rate limited", 400)))
        assertFalse(isToolUnsupportedError(com.chuishui.katago.ai.provider.AiException.ServerError("invalid json", 400)))
    }
}
