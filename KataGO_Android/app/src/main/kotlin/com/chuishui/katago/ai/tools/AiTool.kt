package com.chuishui.katago.ai.tools

import com.chuishui.katago.ai.model.AiToolDefinition
import org.json.JSONObject

/**
 * Local capability the model can invoke while answering a question. Tool
 * implementations are supplied by the application layer so they can read live
 * game / KataGo state, while the AI layer only handles the generic call loop.
 */
interface AiTool {
    val definition: AiToolDefinition

    /** Returns a compact JSON string sent back to the model as the tool result. */
    suspend fun execute(arguments: JSONObject): String
}
