package com.chuishui.katago.ai.provider.openai

import com.chuishui.katago.ai.ProviderFactory
import com.chuishui.katago.ai.config.AiProviderConfig
import com.chuishui.katago.ai.model.AiRequest
import com.chuishui.katago.ai.model.ResponseFormat
import com.chuishui.katago.ai.provider.AiException
import com.chuishui.katago.ai.provider.AiHttpClient
import com.chuishui.katago.ai.provider.AiHttpResponse
import com.chuishui.katago.goai.isJsonValidationError
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class CloudflareHttpClient : AiHttpClient {
    var lastUrl: String? = null
    var lastHeaders: Map<String, String> = emptyMap()
    var lastBody: String = ""
    var statusCode: Int = 200
    var responseBody: String = ""
    var calls: Int = 0

    override suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
        timeoutMs: Long,
    ): AiHttpResponse {
        calls++
        lastUrl = url
        lastHeaders = headers
        lastBody = body
        return AiHttpResponse(statusCode, responseBody)
    }
}

class CloudflareProviderTest {

    private val okBody =
        """
        {
          "id": "chatcmpl-1",
          "object": "chat.completion",
          "model": "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
          "choices": [{
            "index": 0,
            "message": { "role": "assistant", "content": "hello from workers ai" },
            "finish_reason": "stop"
          }],
          "usage": { "prompt_tokens": 12, "completion_tokens": 7, "total_tokens": 19 }
        }
        """.trimIndent()

    @Test
    fun accountIdBuildsOpenAiCompatibleWorkersAiEndpoint() = runBlocking {
        val client = CloudflareHttpClient().apply { responseBody = okBody }
        val provider = CloudflareProvider.factory(apiKey = "cf-token", accountIdOrBaseUrl = "0123456789abcdef0123456789abcdef", httpClient = client)
        provider.chat(AiRequest(userPrompt = "hi", maxTokens = 256, temperature = 0.3))
        assertEquals(
            "https://api.cloudflare.com/client/v4/accounts/0123456789abcdef0123456789abcdef/ai/v1/chat/completions",
            client.lastUrl,
        )
        assertEquals("Bearer cf-token", client.lastHeaders["Authorization"])
        assertEquals("application/json", client.lastHeaders["Accept"])
        val root = JSONObject(client.lastBody)
        assertEquals("@cf/meta/llama-3.3-70b-instruct-fp8-fast", root.getString("model"))
        assertEquals(256, root.getInt("max_tokens"))
        assertFalse(root.has("max_completion_tokens"))
        assertEquals(0.3, root.getDouble("temperature"), 1e-6)
    }

    @Test
    fun explicitBaseUrlAndFullEndpointAreNotDoubled() = runBlocking {
        val client = CloudflareHttpClient().apply { responseBody = okBody }
        val base = CloudflareProvider.factory(
            apiKey = "cf-token",
            accountIdOrBaseUrl = "https://gateway.ai.cloudflare.com/v1/acc/gw/workers-ai/v1",
            httpClient = client,
        )
        base.chat(AiRequest(userPrompt = "hi"))
        assertEquals("https://gateway.ai.cloudflare.com/v1/acc/gw/workers-ai/v1/chat/completions", client.lastUrl)

        val full = CloudflareProvider.factory(
            apiKey = "cf-token",
            accountIdOrBaseUrl = "https://api.cloudflare.com/client/v4/accounts/acc/ai/v1/chat/completions",
            httpClient = client,
        )
        full.chat(AiRequest(userPrompt = "hi"))
        assertEquals("https://api.cloudflare.com/client/v4/accounts/acc/ai/v1/chat/completions", client.lastUrl)
    }

    @Test
    fun parsesContentUsageAndToolCalls() = runBlocking {
        val toolBody =
            """
            {
              "choices": [{
                "message": {
                  "role": "assistant",
                  "content": null,
                  "tool_calls": [{
                    "id": "call_1",
                    "type": "function",
                    "function": { "name": "get_board", "arguments": "{\"side\":\"black\"}" }
                  }]
                },
                "finish_reason": "tool_calls"
              }],
              "usage": { "prompt_tokens": 20, "completion_tokens": 5, "total_tokens": 25 }
            }
            """.trimIndent()
        val client = CloudflareHttpClient().apply { responseBody = toolBody }
        val provider = CloudflareProvider.factory(apiKey = "cf-token", accountIdOrBaseUrl = "acc", httpClient = client)
        val response = provider.chat(AiRequest(userPrompt = "board?", tools = listOf(
            com.chuishui.katago.ai.model.AiToolDefinition("get_board", "Board state"),
        )))
        assertEquals(1, response.toolCalls.size)
        assertEquals("get_board", response.toolCalls[0].name)
        assertEquals("{\"side\":\"black\"}", response.toolCalls[0].arguments)
        assertEquals(20, response.inputTokens)
        assertEquals(5, response.outputTokens)
        assertEquals(25, response.totalTokens)
        assertEquals("tool_calls", response.finishReason)
        val root = JSONObject(client.lastBody)
        assertTrue(root.has("tools"))
    }

    @Test
    fun jsonModeSendsJsonObjectResponseFormat() = runBlocking {
        val client = CloudflareHttpClient().apply { responseBody = okBody }
        val provider = CloudflareProvider.factory(apiKey = "cf-token", accountIdOrBaseUrl = "acc", httpClient = client)
        provider.chat(AiRequest(userPrompt = "hi", responseFormat = ResponseFormat.JSON))
        val root = JSONObject(client.lastBody)
        assertEquals("json_object", root.getJSONObject("response_format").getString("type"))
    }

    @Test
    fun cloudflareErrorEnvelopeMapsToTypedExceptions() = runBlocking {
        val client = CloudflareHttpClient().apply {
            statusCode = 401
            responseBody = """{"success":false,"errors":[{"code":10000,"message":"Authentication error"}],"messages":[],"result":null}"""
        }
        val provider = CloudflareProvider.factory(apiKey = "bad", accountIdOrBaseUrl = "acc", httpClient = client)
        val auth = runCatching { provider.chat(AiRequest(userPrompt = "hi")) }.exceptionOrNull()
        assertTrue(auth is AiException.AuthFailed)
        assertTrue(auth!!.message!!.contains("Authentication error"))

        client.statusCode = 429
        client.responseBody = """{"success":false,"errors":[{"code":3036,"message":"You have used up your daily free allocation of 10,000 neurons"}],"result":null}"""
        val quota = runCatching { provider.chat(AiRequest(userPrompt = "hi")) }.exceptionOrNull()
        assertTrue(quota is AiException.QuotaExceeded)

        client.statusCode = 429
        client.responseBody = """{"success":false,"errors":[{"code":3040,"message":"Rate limit exceeded"}],"result":null}"""
        val limited = runCatching { provider.chat(AiRequest(userPrompt = "hi")) }.exceptionOrNull()
        assertTrue(limited is AiException.RateLimited)

        client.statusCode = 400
        client.responseBody = """{"success":false,"errors":[{"code":5006,"message":"JSON Mode couldn't be met"}],"result":null}"""
        val json = runCatching { provider.chat(AiRequest(userPrompt = "hi", responseFormat = ResponseFormat.JSON)) }.exceptionOrNull()
        assertTrue(json is AiException.ServerError)
        assertTrue(isJsonValidationError(json as AiException))
    }

    @Test
    fun providerFactoryCreatesCloudflareProviderForProtocol() {
        val cfg = AiProviderConfig(
            id = "cf-1",
            displayName = "My Cloudflare",
            protocol = AiProviderConfig.PROTOCOL_CLOUDFLARE,
            enabled = true,
            apiKey = "cf-token",
            baseUrl = "0123456789abcdef0123456789abcdef",
            model = "@cf/meta/llama-3.1-8b-instruct",
        )
        val provider = ProviderFactory.create(cfg)
        assertNotNull(provider)
        assertEquals("cf-1", provider!!.id)
        assertEquals("My Cloudflare", provider.name)
        assertNull(ProviderFactory.create(cfg.copy(model = "")))
        assertNull(ProviderFactory.create(cfg.copy(baseUrl = "")))
    }
}
