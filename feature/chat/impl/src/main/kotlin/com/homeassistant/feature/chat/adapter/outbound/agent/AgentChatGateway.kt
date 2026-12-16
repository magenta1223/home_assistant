package com.homeassistant.feature.chat.adapter.outbound.agent

import com.homeassistant.feature.chat.port.outbound.ChatGateway
import com.homeassistant.feature.chat.port.outbound.ChatGatewayResult
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatTurn
import com.homeassistant.platform.llm.ChatClient
import com.homeassistant.platform.llm.McpToolServer
import org.slf4j.LoggerFactory

/**
 * Adapts an agent backend [com.homeassistant.platform.llm.ChatClient] to the application conversation port. Every turn lets the agent call the
 * context tool server at [contextToolUrl] as the user of the turn's context token.
 */
class AgentChatGateway(
    private val client: ChatClient,
    private val contextToolUrl: String,
) : ChatGateway {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun begin(): Result<ChatId> = client.openChat().map(::ChatId)

    override fun chat(chatId: ChatId, turn: ChatTurn): ChatGatewayResult =
        client.send(chatId.value, turn.prompt, contextToolServer(turn)).fold(
            onSuccess = ChatGatewayResult::Success,
            onFailure = { error ->
                log.warn("Conversation turn failed category={}", error.message ?: error.javaClass.simpleName)
                ChatGatewayResult.Failure
            },
        )

    override fun end(chatId: ChatId) {
        client.closeChat(chatId.value)
    }

    private fun contextToolServer(turn: ChatTurn) =
        McpToolServer(CONTEXT_TOOL_SERVER_NAME, contextToolUrl, turn.contextToken)

    private companion object {
        /** The agent sees the context tools as `mcp__home__<tool>`. */
        const val CONTEXT_TOOL_SERVER_NAME = "home"
    }
}