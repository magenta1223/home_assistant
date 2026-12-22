package com.homeassistant.feature.chat.adapter.outbound.agent

import com.homeassistant.feature.chat.port.outbound.ChatGatewayResult
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatTurn
import com.homeassistant.platform.llm.ChatClient
import com.homeassistant.platform.llm.ChatSendResult
import com.homeassistant.platform.llm.McpToolServer
import com.homeassistant.platform.runtime.AbstractRuntime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** A turn the client received: chat id, prompt and tool server. */
private typealias Turn = Triple<String, String, McpToolServer>

class AgentChatGatewayTest {
    @Test
    fun `maps begin continue and end to the agent conversation client`() {
        val client = RecordingClient()
        val gateway = AgentChatGateway(client, TOOL_URL)

        val conversationId = gateway.begin("chat-token").getOrThrow()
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
            RecordingClient(turnResult = ChatSendResult.Failed("TIMEOUT")),
            TOOL_URL,
        )

        assertEquals(
            ChatGatewayResult.Failure,
            gateway.chat(ChatId("conversation-1"), ChatTurn("prompt", "turn-token")),
        )
    }

    @Test
    fun `maps a turn refused while the chat is busy apart from a failure`() {
        val gateway = AgentChatGateway(RecordingClient(turnResult = ChatSendResult.Busy), TOOL_URL)

        assertEquals(
            ChatGatewayResult.Busy,
            gateway.chat(ChatId("conversation-1"), ChatTurn("prompt", "turn-token")),
        )
    }

    @Test
    fun `a chat begins with the context tool server for the given token`() {
        val client = RecordingClient()

        AgentChatGateway(client, TOOL_URL).begin("chat-token")

        assertEquals(listOf(McpToolServer("home", TOOL_URL, "chat-token")), client.openedToolServers)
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
        private val turnResult: ChatSendResult = ChatSendResult.Answered("answer"),
    ) : AbstractRuntime(), ChatClient {
        val turns = mutableListOf<Turn>()
        val ended = mutableListOf<String>()
        val openedToolServers = mutableListOf<McpToolServer>()

        override fun openChat(toolServer: McpToolServer): Result<String> {
            openedToolServers.add(toolServer)
            return Result.success("conversation-1")
        }

        override fun send(chatId: String, prompt: String, toolServer: McpToolServer): ChatSendResult {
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
