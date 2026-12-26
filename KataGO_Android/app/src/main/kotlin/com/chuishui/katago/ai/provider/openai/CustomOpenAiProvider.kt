package com.chuishui.katago.ai.provider.openai

import com.chuishui.katago.ai.model.AiCapabilities
import com.chuishui.katago.ai.model.AiRequest
import com.chuishui.katago.ai.model.ResponseFormat
import com.chuishui.katago.ai.provider.AiHttpClient
import org.json.JSONObject

/**
 * User-added provider speaking the OpenAI-compatible chat-completions API.
 * Unlike the named vendor presets there are no hidden defaults for Base URL,
 * model or token limits: everything comes from the provider the user saved.
 */
class CustomOpenAiProvider(
    providerId: String,
    displayName: String,
    private val baseUrl: String,
    apiKey: String,
    private val modelId: String,
    httpClient: AiHttpClient = com.chuishui.katago.ai.provider.HttpUrlConnectionClient(),
) : OpenAiCompatibleProvider(
    config = OpenAiCompatibleConfig(
        providerId = providerId,
        name = displayName.ifBlank { providerId },
        baseUrl = baseUrl,
        apiKey = apiKey,
        defaultModel = modelId,
        useMaxCompletionTokens = true,
        modernTokenFieldForReasoningOnly = true,
        supportsTemperature = false,
    ),
    capabilities = AiCapabilities(supportsToolCalling = true),
    httpClient = httpClient,
) {
    override suspend fun testConnection(): String {
        if (config.apiKey.isBlank()) throw com.chuishui.katago.ai.provider.AiException.NotConfigured("$id: no api key configured")
        val request = AiRequest(userPrompt = "ping", maxTokens = 4, temperature = 0.0)
        val http = httpClient.post(
            endpointUrl(),
            mapOf("Authorization" to "Bearer ${config.apiKey}", "Accept" to "application/json") + config.extraHeaders,
            buildBody(request, modelId),
            20_000,
        )
        if (http.statusCode !in 200..299) throw httpError(http)
        return modelId
    }

    override suspend fun chat(request: AiRequest): com.chuishui.katago.ai.model.AiResponse {
        // The model ID is exactly what the user typed, never a vendor default.
        return super.chat(request.copy(model = modelId))
    }

}
