package com.chuishui.katago.ai.provider

import com.chuishui.katago.ai.model.AiChatMessage
import com.chuishui.katago.ai.model.AiRequest
import com.chuishui.katago.ai.model.AiToolCall
import com.chuishui.katago.ai.model.AiToolDefinition
import com.chuishui.katago.ai.provider.anthropic.ClaudeProvider
import com.chuishui.katago.ai.provider.gemini.GeminiProvider
import com.chuishui.katago.ai.provider.openai.DeepSeekProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class CapturingToolHttpClient : AiHttpClient {
    var responseBody: String = ""
    var lastBody: String = ""

    override suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
        timeoutMs: Long,
    ): AiHttpResponse {
        lastBody = body
        return AiHttpResponse(200, responseBody)
    }
}

class AiToolProtocolTest {

    private val definition = AiToolDefinition(
        name = "get_katago_analysis",
        description = "live KataGo analysis",
        parameters = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject().put("limit", JSONObject().put("type", "integer").put("description", "max")),
            ),
    )

    private val transcript = listOf(
        AiChatMessage(
            role = "assistant",
            content = "",
            toolCalls = listOf(AiToolCall("call_1", "get_katago_analysis", """{"limit":3}""")),
        ),
        AiChatMessage(
            role = "tool",
            content = """{"available":true,"rootWinrateBlackPct":55.2}""",
            toolCallId = "call_1",
            toolName = "get_katago_analysis",
        ),
    )

    @Test
    fun openAiCompatibleRequestCarriesToolsAndReplaysToolTranscript() = runBlocking {
        val client = CapturingToolHttpClient().apply {
            responseBody = """
                {"choices":[{"message":{"role":"assistant","content":null,
                "tool_calls":[{"id":"call_1","type":"function",
                "function":{"name":"get_katago_analysis","arguments":"{\"limit\":3}"}}]},
                "finish_reason":"tool_calls"}]}
            """.trimIndent()
        }
        val provider = DeepSeekProvider.factory(apiKey = "k", baseUrl = "https://example.test", httpClient = client)
        val first = provider.chat(AiRequest(userPrompt = "当前胜率？", tools = listOf(definition)))
        assertEquals("", first.content)
        assertEquals("get_katago_analysis", first.toolCalls.single().name)
        assertEquals("""{"limit":3}""", first.toolCalls.single().arguments)
        assertEquals("call_1", first.toolCalls.single().id)
        val firstBody = JSONObject(client.lastBody)
        val fn = firstBody.getJSONArray("tools").getJSONObject(0).getJSONObject("function")
        assertEquals("get_katago_analysis", fn.getString("name"))
        assertEquals("integer", fn.getJSONObject("parameters").getJSONObject("properties").getJSONObject("limit").getString("type"))
        assertEquals("auto", firstBody.getString("tool_choice"))

        provider.chat(
            AiRequest(
                systemPrompt = "coach",
                userPrompt = "当前胜率？",
                tools = listOf(definition),
                history = transcript,
            ),
        )
        val messages = JSONObject(client.lastBody).getJSONArray("messages")
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        val assistant = messages.getJSONObject(1)
        assertEquals("assistant", assistant.getString("role"))
        assertFalse(assistant.has("content"))
        val call = assistant.getJSONArray("tool_calls").getJSONObject(0)
        assertEquals("call_1", call.getString("id"))
        assertEquals("function", call.getString("type"))
        assertEquals("get_katago_analysis", call.getJSONObject("function").getString("name"))
        val result = messages.getJSONObject(2)
        assertEquals("tool", result.getString("role"))
        assertEquals("call_1", result.getString("tool_call_id"))
        assertTrue(result.getString("content").contains("55.2"))
        assertEquals("user", messages.getJSONObject(3).getString("role"))
    }

    @Test
    fun claudeRequestCarriesNativeToolsAndToolResultBlocks() = runBlocking {
        val client = CapturingToolHttpClient().apply {
            responseBody = """
                {"content":[{"type":"text","text":"我先查一下"},
                {"type":"tool_use","id":"toolu_1","name":"get_katago_analysis","input":{"limit":3}}],
                "usage":{"input_tokens":10,"output_tokens":5},"stop_reason":"tool_use"}
            """.trimIndent()
        }
        val provider = ClaudeProvider(apiKey = "k", baseUrl = "https://example.test", httpClient = client)
        val first = provider.chat(AiRequest(userPrompt = "当前胜率？", tools = listOf(definition)))
        assertEquals("我先查一下", first.content)
        val call = first.toolCalls.single()
        assertEquals("toolu_1", call.id)
        assertEquals("get_katago_analysis", call.name)
        assertEquals("""{"limit":3}""", call.arguments)
        val firstBody = JSONObject(client.lastBody)
        val tool = firstBody.getJSONArray("tools").getJSONObject(0)
        assertEquals("get_katago_analysis", tool.getString("name"))
        assertEquals("object", tool.getJSONObject("input_schema").getString("type"))

        provider.chat(
            AiRequest(
                userPrompt = "当前胜率？",
                tools = listOf(definition),
                history = transcript.map {
                    if (it.toolCallId != null) {
                        it.copy(toolCallId = "toolu_1")
                    } else {
                        it.copy(
                            toolCalls = it.toolCalls.map { call -> call.copy(id = "toolu_1") },
                        )
                    }
                },
            ),
        )
        val messages = JSONObject(client.lastBody).getJSONArray("messages")
        val assistant = messages.getJSONObject(0)
        assertEquals("assistant", assistant.getString("role"))
        val use = assistant.getJSONArray("content").getJSONObject(0)
        assertEquals("tool_use", use.getString("type"))
        assertEquals("toolu_1", use.getString("id"))
        assertEquals(3, use.getJSONObject("input").getInt("limit"))
        val resultMessage = messages.getJSONObject(1)
        assertEquals("user", resultMessage.getString("role"))
        val resultBlock = resultMessage.getJSONArray("content").getJSONObject(0)
        assertEquals("tool_result", resultBlock.getString("type"))
        assertEquals("toolu_1", resultBlock.getString("tool_use_id"))
        assertTrue(resultBlock.getString("content").contains("55.2"))
    }

    @Test
    fun geminiRequestCarriesFunctionDeclarationsAndFunctionResponses() = runBlocking {
        val client = CapturingToolHttpClient().apply {
            responseBody = """
                {"candidates":[{"content":{"parts":[{"text":"查一下"},
                {"functionCall":{"name":"get_katago_analysis","args":{"limit":3}}}]},"finishReason":"STOP"}],
                "usageMetadata":{"promptTokenCount":10,"candidatesTokenCount":5,"totalTokenCount":15}}
            """.trimIndent()
        }
        val provider = GeminiProvider(apiKey = "k", baseUrl = "https://example.test", httpClient = client)
        val first = provider.chat(AiRequest(userPrompt = "当前胜率？", tools = listOf(definition)))
        assertEquals("查一下", first.content)
        val call = first.toolCalls.single()
        assertEquals("get_katago_analysis", call.name)
        assertEquals("""{"limit":3}""", call.arguments)
        val firstBody = JSONObject(client.lastBody)
        val declaration = firstBody.getJSONArray("tools").getJSONObject(0)
            .getJSONArray("functionDeclarations").getJSONObject(0)
        assertEquals("get_katago_analysis", declaration.getString("name"))
        val parameters = declaration.getJSONObject("parameters")
        assertEquals("OBJECT", parameters.getString("type"))
        assertEquals("INTEGER", parameters.getJSONObject("properties").getJSONObject("limit").getString("type"))

        provider.chat(AiRequest(userPrompt = "当前胜率？", tools = listOf(definition), history = transcript))
        val contents = JSONObject(client.lastBody).getJSONArray("contents")
        val modelTurn = contents.getJSONObject(0)
        assertEquals("model", modelTurn.getString("role"))
        val functionCall = modelTurn.getJSONArray("parts").getJSONObject(0).getJSONObject("functionCall")
        assertEquals("get_katago_analysis", functionCall.getString("name"))
        assertEquals(3, functionCall.getJSONObject("args").getInt("limit"))
        val resultTurn = contents.getJSONObject(1)
        assertEquals("user", resultTurn.getString("role"))
        val functionResponse = resultTurn.getJSONArray("parts").getJSONObject(0).getJSONObject("functionResponse")
        assertEquals("get_katago_analysis", functionResponse.getString("name"))
        assertTrue(functionResponse.getJSONObject("response").getBoolean("available"))
        assertEquals("user", contents.getJSONObject(2).getString("role"))
    }
}
