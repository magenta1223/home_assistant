package com.homeassistant.app.services

import com.homeassistant.feature.chat.adapter.inbound.IdleChatExpiryWorker
import com.homeassistant.feature.chat.adapter.outbound.IdentityHouseholdMembership
import com.homeassistant.feature.chat.adapter.outbound.AgentChatGateway
import com.homeassistant.feature.chat.adapter.outbound.ChatSessionRepositoryImpl
import com.homeassistant.feature.chat.api.port.inbound.Chat
import com.homeassistant.feature.chat.port.inbound.ContextAccess
import com.homeassistant.feature.chat.usecase.ChatService
import com.homeassistant.feature.chat.usecase.ChatSessionService
import com.homeassistant.feature.chat.usecase.ContextGrants
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.platform.config.Env
import com.homeassistant.platform.llm.AgentClientFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.platform.runtime.Runtime
import java.time.Duration

/**
 * Assembles memory-backed conversations on the Claude Code chat client, in which the agent looks up the memory
 * of the chosen memory method and the user's transactions with the context tools at [contextToolUrl]. Its chat sessions
 * are kept in [db].
 */
internal class ChatModule(db: SqliteDatabases, memberships: HouseholdMemberships, contextToolUrl: String) {
    private val chatClient = AgentClientFactory.conversation(timeout = agentTimeout())
    private val chatGateway = AgentChatGateway(chatClient, contextToolUrl)
    private val contextGrants = ContextGrants(agentTimeout(), IdentityHouseholdMembership(memberships))
    private val chatSessions = ChatSessionService(ChatSessionRepositoryImpl(db), chatGateway)

    /** Memory-backed conversations. */
    val chat: Chat = memoryBackedChat(chatGateway)

    /** Whose context an agent's context token reads. */
    val contextAccess: ContextAccess = contextGrants

    /** The chat client and the worker that expires idle chats. */
    val runtimes: List<Runtime> = listOf(chatClient, IdleChatExpiryWorker(chatSessions))

    /** Serves chats whose agent looks context up with the context tools. */
    private fun memoryBackedChat(gateway: AgentChatGateway): Chat =
        ChatService(
            sessions = chatSessions,
            grants = contextGrants,
            chatGateway = gateway,
        )

    private fun agentTimeout(): Duration = Duration.ofSeconds(
        Env[ENV_VAR_AGENT_TIMEOUT_SECONDS]?.toLongOrNull() ?: DEFAULT_AGENT_TIMEOUT_SECONDS,
    )

    private companion object {
        const val ENV_VAR_AGENT_TIMEOUT_SECONDS = "AGENT_TIMEOUT_SECONDS"
        const val DEFAULT_AGENT_TIMEOUT_SECONDS = 600L
    }
}
