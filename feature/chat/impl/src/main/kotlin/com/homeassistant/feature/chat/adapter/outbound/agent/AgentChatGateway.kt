package com.homeassistant.feature.chat.adapter.outbound.agent

import com.homeassistant.feature.chat.port.outbound.ChatGateway
import com.homeassistant.feature.chat.port.outbound.ChatGatewayResult
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatTurn
import com.homeassistant.platform.llm.ChatClient
import com.homeassistant.platform.llm.ChatSendResult
import com.homeassistant.platform.llm.McpToolServer
import org.slf4j.LoggerFactory

/**
 * Adapts an agent backend [com.homeassistant.platform.llm.ChatClient] to the application conversation port. A chat lets the agent call the
 * context tool server at [contextToolUrl] as the user of the context token it was begun with; a turn passes its own
 * token for the client to use when it has to resume the chat.
 */
class AgentChatGateway(
    private val client: ChatClient,
    private val contextToolUrl: String,
) : ChatGateway {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun begin(contextToken: String): Result<ChatId> =
        client.openChat(contextToolServer(contextToken)).map(::ChatId)

    override fun chat(chatId: ChatId, turn: ChatTurn): ChatGatewayResult =
        when (val result = client.send(chatId.value, turn.prompt, contextToolServer(turn.contextToken))) {
            is ChatSendResult.Answered -> ChatGatewayResult.Success(result.text)
            ChatSendResult.Busy -> ChatGatewayResult.Busy
            is ChatSendResult.Failed -> {
                log.warn("Conversation turn failed category={}", result.category)
                ChatGatewayResult.Failure
            }
        }

    override fun end(chatId: ChatId) {
        client.closeChat(chatId.value)
    }

    private fun contextToolServer(contextToken: String) =
        McpToolServer(CONTEXT_TOOL_SERVER_NAME, contextToolUrl, contextToken)

    private companion object {
        /** The agent sees the context tools as `mcp__home__<tool>`. */
        const val CONTEXT_TOOL_SERVER_NAME = "home"
    }
}