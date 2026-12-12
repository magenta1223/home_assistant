package com.homeassistant.platform.llm.mcp

import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The path the test context tool server is served at. */
const val CONTEXT_TOOL_PATH = "/test/context-tools"

/** The context token the test context tool server knows. */
const val TURN_TOKEN = "turn-token"

/**
 * Serves [providers] at [CONTEXT_TOOL_PATH] with the application's JSON content negotiation, answering requests that
 * bear [TURN_TOKEN] as [owner].
 */
fun Application.serveContextTools(owner: UserId, vararg providers: McpToolProvider) {
    serveContextTools(
        object : ContextToolAccess {
            override fun ownerOf(contextToken: String): UserId? = owner.takeIf { contextToken == TURN_TOKEN }

            override fun mayUseTools(user: UserId): Boolean = true
        },
        *providers,
    )
}

/** Serves [providers] at [CONTEXT_TOOL_PATH] with the application's JSON content negotiation, letting [access] in. */
fun Application.serveContextTools(access: ContextToolAccess, vararg providers: McpToolProvider) {
    install(ContentNegotiation) { json(JsonSerializer.json) }
    contextToolServer(CONTEXT_TOOL_PATH, access, providers.toList())
}

/** Sends the JSON-RPC [method] with [params] to the test context tool server, bearing [token] when it is given. */
suspend fun ApplicationTestBuilder.contextToolRequest(method: String, params: String, token: String?): HttpResponse =
    client.post(CONTEXT_TOOL_PATH) {
        token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
        jsonRpc(method, params)
    }

/** The names of the tools the test context tool server lists to a [TURN_TOKEN] bearer. */
suspend fun ApplicationTestBuilder.listedToolNames(): List<String> =
    contextToolRequest("tools/list", "{}", TURN_TOKEN).result()["tools"]!!.jsonArray
        .map { it.jsonObject["name"]!!.jsonPrimitive.content }

/** The result of calling the tool [name] with [arguments], a JSON object, as a [TURN_TOKEN] bearer. */
suspend fun ApplicationTestBuilder.callTool(name: String, arguments: String): JsonObject =
    contextToolRequest("tools/call", """{"name":"$name","arguments":$arguments}""", TURN_TOKEN).result()

/** The text of this tool result. */
fun JsonObject.text(): String =
    this["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content

/** Whether this tool result reports a failed call. */
fun JsonObject.isToolError(): Boolean = this["isError"]?.jsonPrimitive?.booleanOrNull == true

private fun HttpRequestBuilder.jsonRpc(method: String, params: String) {
    headers.set(HttpHeaders.Accept, "application/json, text/event-stream")
    contentType(ContentType.Application.Json)
    setBody("""{"jsonrpc":"2.0","id":1,"method":"$method","params":$params}""")
}

private suspend fun HttpResponse.result(): JsonObject =
    Json.parseToJsonElement(bodyAsText()).jsonObject["result"]!!.jsonObject
