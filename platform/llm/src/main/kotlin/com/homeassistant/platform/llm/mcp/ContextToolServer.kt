package com.homeassistant.platform.llm.mcp

import com.homeassistant.sharedkernel.UserId
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.request.path
import io.ktor.server.response.respond
import io.ktor.util.AttributeKey
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStatelessStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Serves the context tools an agent calls while it answers, over MCP Streamable HTTP at [path]. Each request is
 * answered statelessly as the user its bearer context token was issued for, so the agent cannot name a user: a request
 * whose token [access] does not know is rejected with 401, and one whose user may not use the tools with 403, before
 * any MCP message is read. The tools are those every one of [providers] registers.
 */
fun Application.contextToolServer(path: String, access: ContextToolAccess, providers: List<McpToolProvider>) {
    authenticateContextOwner(path, access)
    mcpStatelessStreamableHttp(path = path) {
        toolsFor(call.attributes[CONTEXT_OWNER], providers)
    }
}

/**
 * Resolves the owner of each context tool request's bearer token and keeps it on the call. The MCP SDK serves its own
 * route, so the check runs as a call interceptor instead of a Ktor authentication provider.
 */
private fun Application.authenticateContextOwner(path: String, access: ContextToolAccess) {
    intercept(ApplicationCallPipeline.Plugins) {
        if (context.request.path() != path) return@intercept
        val contextToken = context.request.headers[HttpHeaders.Authorization]?.removePrefix(BEARER)
        val owner = contextToken?.let(access::ownerOf)
        if (owner == null) {
            context.respond(HttpStatusCode.Unauthorized)
            finish()
            return@intercept
        }
        if (!withContext(Dispatchers.IO) { access.mayUseTools(owner) }) {
            context.respond(HttpStatusCode.Forbidden)
            finish()
            return@intercept
        }
        context.attributes.put(CONTEXT_OWNER, owner)
    }
}

/** The tools of [providers] answering as [owner]. */
private fun toolsFor(owner: UserId, providers: List<McpToolProvider>): Server =
    Server(
        Implementation(name = SERVER_NAME, version = SERVER_VERSION),
        ServerOptions(capabilities = ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false))),
    ) { providers.forEach { it.register(this, owner) } }

private val CONTEXT_OWNER = AttributeKey<UserId>("ContextOwner")
private const val BEARER = "Bearer "
private const val SERVER_NAME = "home"
private const val SERVER_VERSION = "1"
