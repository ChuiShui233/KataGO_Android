package com.chuishui.katago.ai.config

/**
 * Per-provider configuration, editable from the settings UI.
 */
data class AiProviderConfig(
    val id: String,
    /** User-chosen display name shown in the provider list and routing UI. */
    val displayName: String = "",
    /** Wire protocol: [PROTOCOL_OPENAI] (default, compatible with most vendors), [PROTOCOL_ANTHROPIC] or [PROTOCOL_GEMINI]. */
    val protocol: String = PROTOCOL_OPENAI,
    val enabled: Boolean = false,
    val apiKey: String = "",
    val baseUrl: String = "",
    val model: String = "",
    val maxTokens: Int = DEFAULT_MAX_TOKENS,
    val temperature: Double = 0.2,
    val priority: Int = 100,
    val enabledForAutoAnalysis: Boolean = true,
    val enabledForUserChat: Boolean = true,
) {
    companion object {
        const val PROTOCOL_OPENAI = "openai"
        const val PROTOCOL_ANTHROPIC = "anthropic"
        const val PROTOCOL_GEMINI = "gemini"

        /** Default per-request output budget for newly added providers. */
        const val DEFAULT_MAX_TOKENS = 4096

        val PROTOCOLS = listOf(PROTOCOL_OPENAI, PROTOCOL_ANTHROPIC, PROTOCOL_GEMINI)
    }
}
