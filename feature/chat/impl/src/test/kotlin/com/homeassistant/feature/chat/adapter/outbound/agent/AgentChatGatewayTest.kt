package com.homeassistant.feature.chat.adapter.outbound.agent

import com.homeassistant.feature.chat.adapter.outbound.AgentChatGateway
import com.homeassistant.feature.chat.port.outbound.ChatGatewayResult
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatTurn
import com.homeassistant.platform.llm.ChatClient
import com.homeassistant.platform.llm.McpToolServer
import com.homeassistant.platform.runtime.AbstractRuntime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** A turn the client received: chat id, prompt and tool server. */
private typealias Turn = Triple<String, String, McpToolServer?>

class AgentChatGatewayTest {
    @Test
    fun `maps begin continue and end to the agent conversation client`() {
        val client = RecordingClient()
        val gateway = AgentChatGateway(client, TOOL_URL)

        val conversationId = gateway.begin().getOrThrow()
        val reply = assertIs<ChatGatewayResult.Success>(
            gateway.chat(conversationId, ChatTurn("prompt", "turn-token")),
        )
        gateway.end(conversationId)

        assertEquals(ChatId("conversation-1"), conversationId)
        assertEquals("answer", reply.answer)
        assertEquals(listOf("conversation-1"), client.ended)
    }

    @Test
    fun `maps a failed turn without exposing its category`() {
        val gateway = AgentChatGateway(
            RecordingClient(turnResult = Result.failure(IllegalStateException("TIMEOUT"))),
            TOOL_URL,
        )

        assertEquals(
            ChatGatewayResult.Failure,
            gateway.chat(ChatId("conversation-1"), ChatTurn("prompt", "turn-token")),
        )
    }

    @Test
    fun `a turn gives the agent the context tool server with the turn's token`() {
        val client = RecordingClient()
        val turn = ChatTurn("prompt", "turn-token")

        AgentChatGateway(client, TOOL_URL).chat(ChatId("conversation-1"), turn)

        assertEquals(
            listOf<Turn>(Triple("conversation-1", "prompt", McpToolServer("home", TOOL_URL, "turn-token"))),
            client.turns,
        )
    }

    private class RecordingClient(
        private val turnResult: Result<String> = Result.success("answer"),
    ) : AbstractRuntime(), ChatClient {
        val turns = mutableListOf<Turn>()
        val ended = mutableListOf<String>()
        override fun openChat(): Result<String> = Result.success("conversation-1")

        override fun send(chatId: String, prompt: String, toolServer: McpToolServer?): Result<String> {
            turns += Triple(chatId, prompt, toolServer)
            return turnResult
        }

        override fun closeChat(chatId: String) {
            ended += chatId
        }

        override fun onStart() = Unit

        override fun onStop() = Unit
    }

    private companion object {
        const val TOOL_URL = "http://127.0.0.1:8080/mcp"
    }
}
