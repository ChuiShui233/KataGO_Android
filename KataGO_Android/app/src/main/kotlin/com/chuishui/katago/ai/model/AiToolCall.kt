package com.chuishui.katago.ai.model

import org.json.JSONObject

/** Vendor-neutral description of a callable tool exposed to the model. */
data class AiToolDefinition(
    val name: String,
    val description: String,
    /** JSON Schema of the tool's single object argument. */
    val parameters: JSONObject = JSONObject().put("type", "object").put("properties", JSONObject()),
)

/** One tool invocation requested by the model. [arguments] is a raw JSON object string. */
data class AiToolCall(
    val id: String,
    val name: String,
    val arguments: String = "{}",
)
