package com.homeassistant.feature.chat.usecase

import com.homeassistant.feature.chat.api.port.inbound.ChatExchange
import com.homeassistant.feature.chat.port.outbound.ChatGateway
import com.homeassistant.feature.chat.port.outbound.ChatGatewayResult
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatSession
import com.homeassistant.feature.chat.port.outbound.ChatSessionConflict
import com.homeassistant.feature.chat.port.outbound.ChatSessionRepository
import com.homeassistant.feature.chat.port.outbound.ChatTurn
import com.homeassistant.feature.chat.port.outbound.HouseholdMembership
import com.homeassistant.sharedkernel.UserId

/** Puts every user in a household, so context is always readable. */
internal val EVERYONE_IN_A_HOUSEHOLD = HouseholdMembership { true }

/** Hands out numbered provider chats and records what it was asked. */
internal class RecordingChatGateway(
    private val turnResult: ChatGatewayResult = ChatGatewayResult.Success("grounded answer"),
    private val createFailure: Exception? = null,
    private val events: MutableList<String>? = null,
) : ChatGateway {
    var executedPrompt: String? = null
    var executedTurn: ChatTurn? = null
    var executedThreadId: String? = null
    val createdThreadIds = mutableListOf<String>()
    val beginTokens = mutableListOf<String>()
    val executedThreadIds = mutableListOf<String>()
    val endedThreadIds = mutableListOf<String>()
    private var nextThreadId = 1

    override fun begin(contextToken: String): Result<ChatId> {
        beginTokens += contextToken
        createFailure?.let { return Result.failure(it) }
        events?.add("begin")
        return Result.success(
            ChatId("new-thread-${nextThreadId++}").also { createdThreadIds += it.value },
        )
    }

    override fun chat(chatId: ChatId, turn: ChatTurn): ChatGatewayResult {
        events?.add("continue")
        executedTurn = turn
        executedPrompt = turn.prompt
        executedThreadId = chatId.value
        executedThreadIds += chatId.value
        return turnResult
    }

    override fun end(chatId: ChatId) {
        endedThreadIds += chatId.value
    }
}

/** Keeps one active session per user in memory, as the store does. */
internal class RecordingSessionStore(
    private val failStart: Boolean = false,
    private val expireOnRenewal: Boolean = false,
    private val events: MutableList<String>? = null,
) : ChatSessionRepository {
    private val activeSessions = mutableMapOf<UserId, ChatSession>()
    private val exchanges = mutableMapOf<Int, List<ChatExchange>>()
    private var nextSessionId = 1

    override fun findActiveByUser(userId: UserId): ChatSession? = activeSessions[userId]

    override fun saveActive(userId: UserId, chatId: ChatId, now: Long): ChatSession =
        if (failStart) error("start failed") else ChatSession(
            id = nextSessionId++,
            userId = userId,
            chatId = chatId,
            createdAt = now,
            lastActiveAt = now,
        ).also {
            events?.add("start")
            activeSessions[userId] = it
        }

    override fun saveActivity(userId: UserId, sessionId: Int, now: Long): ChatSession {
        if (expireOnRenewal) activeSessions.remove(userId)
        val active = activeSessions[userId]?.takeIf { it.id == sessionId } ?: throw ChatSessionConflict(sessionId)
        return active.copy(lastActiveAt = now).also { activeSessions[userId] = it }
    }

    override fun saveExchange(userId: UserId, sessionId: Int, exchange: ChatExchange, now: Long): ChatSession =
        saveActivity(userId, sessionId, now).also { exchanges[sessionId] = findExchanges(sessionId) + exchange }

    override fun findExchanges(sessionId: Int): List<ChatExchange> = exchanges[sessionId].orEmpty()

    override fun deleteActive(userId: UserId, sessionId: Int): ChatSession? =
        activeSessions[userId]?.takeIf { it.id == sessionId }?.also(::deactivate)

    override fun deleteActiveIdleSince(beforeInclusive: Long): List<ChatSession> =
        activeSessions.values.filter { it.lastActiveAt <= beforeInclusive }
            .onEach(::deactivate)

    private fun deactivate(session: ChatSession) {
        activeSessions.remove(session.userId)
        exchanges.remove(session.id)
    }
}
