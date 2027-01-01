package com.chuishui.katago.ai

import com.chuishui.katago.ai.config.AiProviderConfig
import com.chuishui.katago.ai.provider.AiProvider
import com.chuishui.katago.ai.provider.anthropic.ClaudeProvider
import com.chuishui.katago.ai.provider.gemini.GeminiProvider
import com.chuishui.katago.ai.provider.openai.CloudflareProvider
import com.chuishui.katago.ai.provider.openai.CustomOpenAiProvider

/**
 * Builds a provider from a user-added [AiProviderConfig]. There are no
 * built-in vendors or hidden endpoint/model defaults: Base URL, API key,
 * model ID and protocol are all supplied by the user.
 */
object ProviderFactory {

    fun create(config: AiProviderConfig): AiProvider? {
        if (config.id.isBlank() || config.baseUrl.isBlank() || config.model.isBlank()) return null
        val name = config.displayName.ifBlank { config.id }
        val baseUrl = config.baseUrl.trim()
        return when (config.protocol) {
            AiProviderConfig.PROTOCOL_ANTHROPIC -> ClaudeProvider(
                apiKey = config.apiKey,
                baseUrl = baseUrl,
                defaultModel = config.model,
                id = config.id,
                name = name,
            )
            AiProviderConfig.PROTOCOL_GEMINI -> GeminiProvider(
                apiKey = config.apiKey,
                baseUrl = baseUrl,
                defaultModel = config.model,
                id = config.id,
                name = name,
            )
            AiProviderConfig.PROTOCOL_CLOUDFLARE -> CloudflareProvider(
                apiKey = config.apiKey,
                accountIdOrBaseUrl = baseUrl,
                defaultModel = config.model,
                providerId = config.id,
                displayName = name,
                httpClient = com.chuishui.katago.ai.provider.HttpUrlConnectionClient(),
            )
            AiProviderConfig.PROTOCOL_OPENAI -> CustomOpenAiProvider(
                providerId = config.id,
                displayName = name,
                baseUrl = baseUrl,
                apiKey = config.apiKey,
                modelId = config.model,
            )
            else -> null
        }
    }
}
