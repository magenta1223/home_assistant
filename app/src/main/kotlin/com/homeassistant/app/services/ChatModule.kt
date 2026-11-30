package com.homeassistant.app.services

import com.homeassistant.adapter.inbound.scheduler.IdleChatExpiryWorker
import com.homeassistant.adapter.outbound.conversation.AgentChatGateway
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.application.port.inbound.chat.Chat
import com.homeassistant.application.port.inbound.chat.ContextAccess
import com.homeassistant.application.port.inbound.finance.FindTransactions
import com.homeassistant.application.port.inbound.chat.SearchMemory
import com.homeassistant.feature.chat.usecase.ChatService
import com.homeassistant.feature.chat.usecase.ExpireIdleChatsService
import com.homeassistant.feature.chat.usecase.ContextAssembler
import com.homeassistant.application.port.outbound.context.ContextProvider
import com.homeassistant.feature.chat.usecase.ContextGrants
import com.homeassistant.feature.finance.usecase.FindTransactionsService
import com.homeassistant.feature.chat.usecase.SearchMemoryService
import com.homeassistant.configuration.AppConfig
import com.homeassistant.configuration.Env
import com.homeassistant.infrastructure.runtime.Runtime
import com.homeassistant.llm.AgentBackend
import com.homeassistant.llm.AgentClientFactory
import org.slf4j.LoggerFactory
import java.time.Duration

/**
 * Assembles memory-backed conversations on the [backend]'s chat client, in which the agent looks up the [memoryContext]
 * of the chosen memory method and the user's transactions with the context tools. Codex cannot call the context tools,
 * so with it chats are unavailable.
 */
internal class ChatModule(
    backend: AgentBackend,
    private val repositories: RepositoryStores,
    memoryContext: ContextProvider,
) {
    private val chatClient = when (backend) {
        AgentBackend.CLAUDE -> AgentClientFactory.conversation(backend = backend, timeout = agentTimeout())
        AgentBackend.CODEX -> null
    }
    private val chatGateway = chatClient?.let { AgentChatGateway(it, CONTEXT_TOOL_URL) }
    private val contextGrants = ContextGrants(agentTimeout())

    /** Memory-backed conversations, or null when the backend offers no chat client that can call the context tools. */
    val chat: Chat? = chatGateway?.let(::memoryBackedChat)

    /** Whose context an agent's context token reads. */
    val contextAccess: ContextAccess = contextGrants

    /** The memory search agents call during a turn. */
    val searchMemory: SearchMemory = SearchMemoryService(ContextAssembler(listOf(memoryContext)))

    /** The transaction search agents call during a turn. */
    val findTransactions: FindTransactions = FindTransactionsService(repositories.financeTransactions)

    /** The chat client and the worker that expires idle chats. */
    val runtimes: List<Runtime> = listOfNotNull(chatClient, chatGateway?.let(::expiryWorker))

    init {
        LoggerFactory.getLogger(ChatModule::class.java).info(
            "Agent backend={} conversation={}",
            backend,
            if (chatGateway == null) "unavailable" else "enabled",
        )
    }

    /** Serves chats whose agent looks context up with the context tools. */
    private fun memoryBackedChat(gateway: AgentChatGateway): Chat =
        ChatService(
            sessions = repositories.chatSessions,
            grants = contextGrants,
            chatGateway = gateway,
        )

    private fun expiryWorker(gateway: AgentChatGateway) = IdleChatExpiryWorker(
        ExpireIdleChatsService(sessions = repositories.chatSessions, chatGateway = gateway),
    )

    private fun agentTimeout(): Duration = Duration.ofSeconds(
        Env[AppConfig.ENV_VAR_AGENT_TIMEOUT_SECONDS]?.toLongOrNull() ?: AppConfig.DEFAULT_AGENT_TIMEOUT_SECONDS,
    )

    private companion object {
        const val CONTEXT_TOOL_URL =
            "http://${AppConfig.DEFAULT_HOST}:${AppConfig.DEFAULT_PORT}${AppConfig.ROUTE_CONTEXT_TOOLS}"
    }
}
