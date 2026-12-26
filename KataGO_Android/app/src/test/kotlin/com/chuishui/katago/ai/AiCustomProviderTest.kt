package com.chuishui.katago.ai

import com.chuishui.katago.FakeConfigSource
import com.chuishui.katago.FakeProvider
import com.chuishui.katago.ai.config.AiProviderConfig
import com.chuishui.katago.ai.log.NoopAiLogger
import com.chuishui.katago.ai.model.AiRequest
import com.chuishui.katago.ai.provider.AiHttpClient
import com.chuishui.katago.ai.provider.AiHttpResponse
import com.chuishui.katago.ai.provider.anthropic.ClaudeProvider
import com.chuishui.katago.ai.provider.gemini.GeminiProvider
import com.chuishui.katago.ai.provider.openai.CustomOpenAiProvider
import com.chuishui.katago.ai.registry.AiProviderRegistry
import com.chuishui.katago.ai.router.AiRouter
import com.chuishui.katago.ai.usage.AiUsageManager
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class CapturingClient : AiHttpClient {
    var lastBody: String = ""
    override suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
        timeoutMs: Long,
    ): AiHttpResponse {
        lastBody = body
        return AiHttpResponse(200, """{"choices":[{"message":{"role":"assistant","content":"ok"}}]}""")
    }
}

class AiCustomProviderTest {

    private val base = AiProviderConfig(
        id = "custom_abc123",
        displayName = "My Own AI",
        enabled = true,
        apiKey = "secret",
        baseUrl = "https://gateway.example/v1",
        model = "deepseek-chat",
    )

    @Test
    fun defaultsAreLargerAndNoDefaultProvidersShip() {
        assertEquals(4096, AiProviderConfig.DEFAULT_MAX_TOKENS)
        assertEquals(4096, AiProviderConfig(id = "x").maxTokens)
        assertEquals(4096, AiRequest(userPrompt = "hi").maxTokens)
        val empty = AiProviderConfig(id = "custom_empty", displayName = "Incomplete")
        assertNull(ProviderFactory.create(empty))
        assertNull(ProviderFactory.create(base.copy(baseUrl = "   ")))
        assertNull(ProviderFactory.create(base.copy(model = "")))
    }

    @Test
    fun userAddedProviderKeepsChosenNameProtocolAndId() {
        val openai = ProviderFactory.create(base)
        assertTrue(openai is CustomOpenAiProvider)
        assertEquals("custom_abc123", openai!!.id)
        assertEquals("My Own AI", openai.name)
        assertTrue(openai.capabilities.supportsToolCalling)

        val claude = ProviderFactory.create(base.copy(id = "my_claude", protocol = AiProviderConfig.PROTOCOL_ANTHROPIC))
        assertTrue(claude is ClaudeProvider)
        assertEquals("my_claude", claude!!.id)
        assertEquals("My Own AI", claude.name)

        val gemini = ProviderFactory.create(base.copy(id = "my_gemini", protocol = AiProviderConfig.PROTOCOL_GEMINI))
        assertTrue(gemini is GeminiProvider)
        assertEquals("my_gemini", gemini!!.id)
        assertEquals("My Own AI", gemini.name)
    }

    @Test
    fun customProviderSendsExactUserModelIdAndWorksWithCommonModels() = runBlocking {
        for (modelId in listOf("gpt-4o-mini", "deepseek-chat")) {
            val client = CapturingClient()
            val provider = CustomOpenAiProvider("c1", "Mine", "https://gateway.example/v1", "k", modelId, client)
            provider.chat(AiRequest(userPrompt = "hello", maxTokens = 4096))
            val body = JSONObject(client.lastBody)
            assertEquals(modelId, body.getString("model"))
            assertEquals(4096, body.getInt("max_tokens"))
            assertFalse(body.has("max_completion_tokens"))
            assertFalse(body.has("temperature"))
        }
    }

    @Test
    fun customProviderUsesCompletionTokenFieldOnlyForGpt5() = runBlocking {
        val client = CapturingClient()
        val provider = CustomOpenAiProvider("c1", "Mine", "https://gateway.example/v1", "k", "gpt-5-mini", client)
        provider.chat(AiRequest(userPrompt = "hello"))
        val body = JSONObject(client.lastBody)
        assertEquals("gpt-5-mini", body.getString("model"))
        assertEquals(4096, body.getInt("max_completion_tokens"))
        assertFalse(body.has("max_tokens"))
    }

    @Test
    fun routerUsesConfiguredTokenBudgetInsteadOfOldSmallDefault() = runBlocking {
        val fake = FakeProvider("mine")
        val registry = AiProviderRegistry().apply { register(fake) }
        val config = FakeConfigSource().apply {
            configs["mine"] = base.copy(id = "mine", model = "gpt-4o-mini", maxTokens = 8192)
            keys += "mine"
        }
        val router = AiRouter(registry, config, AiUsageManager(), NoopAiLogger)
        router.chat(AiRequest(userPrompt = "hi", maxTokens = 320))
        val sent = fake.calls.single()
        assertEquals("gpt-4o-mini", sent.model)
        assertEquals(8192, sent.maxTokens)
    }

    @Test
    fun routerFallsBackToLargeDefaultWhenProviderBudgetIsInvalid() = runBlocking {
        val fake = FakeProvider("mine")
        val registry = AiProviderRegistry().apply { register(fake) }
        val config = FakeConfigSource().apply {
            configs["mine"] = base.copy(id = "mine", maxTokens = 0)
            keys += "mine"
        }
        val router = AiRouter(registry, config, AiUsageManager(), NoopAiLogger)
        router.chat(AiRequest(userPrompt = "hi"))
        assertEquals(4096, fake.calls.single().maxTokens)
        assertNotNull(ProviderFactory.create(base))
    }
}
