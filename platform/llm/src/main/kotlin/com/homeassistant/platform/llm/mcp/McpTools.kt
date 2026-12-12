package com.homeassistant.platform.llm.mcp

import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Runs a blocking [lookup] off the request thread and returns its text as the tool's result. */
suspend fun textResult(lookup: () -> String): CallToolResult =
    CallToolResult(content = listOf(TextContent(withContext(Dispatchers.IO) { lookup() })))

/** The trimmed text argument [name] of this tool call, or null when it is missing or blank. */
fun CallToolRequest.stringArgument(name: String): String? =
    arguments?.get(name)?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)

/** Declares the text argument [name], described to the agent by [description], in a tool's input schema. */
fun JsonObjectBuilder.string(name: String, description: String) {
    putJsonObject(name) {
        put("type", "string")
        put("description", description)
    }
}

/** A tool result telling the agent the call failed with [message]. */
fun toolError(message: String) = CallToolResult(content = listOf(TextContent(message)), isError = true)
