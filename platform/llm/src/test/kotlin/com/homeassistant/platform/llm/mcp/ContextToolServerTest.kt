package com.homeassistant.platform.llm.mcp

import com.homeassistant.sharedkernel.UserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContextToolServerTest {
    @Test
    fun `the tools of every provider are listed`() = testApplication {
        application { serveContextTools(OWNER, RecordingTool("first"), RecordingTool("second")) }

        assertEquals(listOf("first", "second"), listedToolNames())
    }

    @Test
    fun `a tool answers as the owner of the bearer context token`() = testApplication {
        val tool = RecordingTool("echo")
        application { serveContextTools(OWNER, tool) }

        val result = callTool("echo", "{}")

        assertEquals(listOf(OWNER), tool.callers)
        assertEquals("called as member-1", result.text())
    }

    @Test
    fun `a request with a context token that grants nothing is rejected with 401`() = testApplication {
        val tool = RecordingTool("echo")
        application { serveContextTools(OWNER, tool) }

        val response = contextToolRequest("tools/call", ECHO_CALL, token = "revoked")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertTrue(tool.callers.isEmpty())
    }

    @Test
    fun `a request without a context token is rejected with 401`() = testApplication {
        val tool = RecordingTool("echo")
        application { serveContextTools(OWNER, tool) }

        val response = contextToolRequest("tools/call", ECHO_CALL, token = null)

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertTrue(tool.callers.isEmpty())
    }

    @Test
    fun `a request from a user who may not use the tools is rejected with 403`() = testApplication {
        val tool = RecordingTool("echo")
        application { serveContextTools(Barred, tool) }

        val response = contextToolRequest("tools/call", ECHO_CALL, TURN_TOKEN)

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertTrue(tool.callers.isEmpty())
    }

    /** Registers one tool named [name] that keeps who called it. */
    private class RecordingTool(private val name: String) : McpToolProvider {
        val callers = mutableListOf<UserId>()

        override fun register(server: Server, owner: UserId) {
            server.addTool(name = name, description = "test tool", inputSchema = ToolSchema()) {
                callers += owner
                textResult { "called as ${owner.value}" }
            }
        }
    }

    /** Knows [TURN_TOKEN] as [OWNER], who may not use the tools. */
    private object Barred : ContextToolAccess {
        override fun ownerOf(contextToken: String): UserId? = OWNER.takeIf { contextToken == TURN_TOKEN }

        override fun mayUseTools(user: UserId): Boolean = false
    }

    private companion object {
        val OWNER = UserId("member-1")
        const val ECHO_CALL = """{"name":"echo","arguments":{}}"""
    }
}
