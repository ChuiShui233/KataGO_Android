package com.chuishui.katago.ai.provider.openai

import com.chuishui.katago.ai.model.AiCapabilities
import com.chuishui.katago.ai.provider.AiException
import com.chuishui.katago.ai.provider.AiHttpClient
import com.chuishui.katago.ai.provider.AiHttpResponse
import com.chuishui.katago.ai.provider.ProviderStatus
import org.json.JSONObject

/**
 * Cloudflare Workers AI through its OpenAI-compatible chat-completions endpoint
 * (`POST https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/v1/chat/completions`).
 *
 * Workers AI keeps the classic `max_tokens` field, accepts `temperature`, JSON mode
 * (`response_format: {"type":"json_object"}`) and function calling on supported models.
 * Failures arrive as `{"success":false,"errors":[{"code":...,"message":"..."}]}` instead
 * of the OpenAI `{"error":{...}}` shape, so [httpError] normalizes them for the router.
 */
class CloudflareProvider internal constructor(
    apiKey: String,
    accountIdOrBaseUrl: String,
    defaultModel: String,
    providerId: String = ID,
    displayName: String = NAME,
    httpClient: AiHttpClient,
) : OpenAiCompatibleProvider(
    config = OpenAiCompatibleConfig(
        providerId = providerId,
        name = displayName.ifBlank { NAME },
        baseUrl = normalizeBaseUrl(accountIdOrBaseUrl),
        apiKey = apiKey,
        defaultModel = defaultModel,
        supportsTemperature = true,
    ),
    capabilities = AiCapabilities(supportsToolCalling = true),
    httpClient = httpClient,
) {
    override fun httpError(http: AiHttpResponse): AiException {
        val message = cloudflareErrorMessage(http.body)
        return when (http.statusCode) {
            401, 403 -> {
                health.onFailure(ProviderStatus.AUTH_FAILED)
                AiException.AuthFailed("$id: ${message.ifBlank { "auth failed" }}")
            }
            429 -> {
                val quota = message.contains("quota", ignoreCase = true) ||
                    message.contains("allocation", ignoreCase = true) ||
                    message.contains("neuron", ignoreCase = true)
                if (quota) {
                    health.onFailure(ProviderStatus.QUOTA_EXCEEDED, markQuota = true)
                    AiException.QuotaExceeded("$id: $message")
                } else {
                    health.onFailure(ProviderStatus.RATE_LIMITED, markRateLimited = true)
                    AiException.RateLimited("$id: $message")
                }
            }
            in 500..599 -> {
                health.onFailure(ProviderStatus.ERROR)
                AiException.ServerError("$id: $message", http.statusCode)
            }
            else -> {
                health.onFailure(ProviderStatus.ERROR)
                AiException.ServerError("$id: $message", http.statusCode)
            }
        }
    }

    companion object {
        const val ID = "cloudflare"
        const val NAME = "Cloudflare Workers AI"
        const val DEFAULT_MODEL = "@cf/meta/llama-3.3-70b-instruct-fp8-fast"
        const val API_ROOT = "https://api.cloudflare.com/client/v4/accounts"

        /**
         * The settings field accepts either the bare Account ID (32 hex chars) or a full
         * OpenAI-compatible base URL / chat-completions URL (custom gateway or proxy).
         */
        fun normalizeBaseUrl(value: String): String {
            val raw = value.trim()
            if (raw.contains("://")) return raw
            return "$API_ROOT/${raw.trim('/')}/ai/v1"
        }

        fun factory(
            apiKey: String,
            accountIdOrBaseUrl: String,
            defaultModel: String = DEFAULT_MODEL,
            httpClient: AiHttpClient = com.chuishui.katago.ai.provider.HttpUrlConnectionClient(),
        ): CloudflareProvider = CloudflareProvider(apiKey, accountIdOrBaseUrl, defaultModel, httpClient = httpClient)
    }
}

/** Extracts the human-readable message from Cloudflare's `errors` envelope. */
internal fun cloudflareErrorMessage(body: String): String {
    return try {
        val root = JSONObject(body)
        root.optJSONArray("errors")?.optJSONObject(0)?.optString("message", "")?.takeIf { it.isNotBlank() }
            ?: root.optJSONObject("error")?.optString("message", "")?.takeIf { it.isNotBlank() }
            ?: root.optString("message", "").takeIf { it.isNotBlank() }
            ?: body.take(300)
    } catch (_: Exception) {
        body.take(300)
    }
}
