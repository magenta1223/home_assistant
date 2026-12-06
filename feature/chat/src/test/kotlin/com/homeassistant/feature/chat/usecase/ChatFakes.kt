package com.homeassistant.feature.chat.usecase

import com.homeassistant.domain.identity.UserId
import com.homeassistant.feature.chat.port.outbound.ChatGateway
import com.homeassistant.feature.chat.port.outbound.ChatGatewayResult
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatSession
import com.homeassistant.feature.chat.port.outbound.ChatSessionConflict
import com.homeassistant.feature.chat.port.outbound.ChatSessionDeactivation
import com.homeassistant.feature.chat.port.outbound.ChatSessionRenewal
import com.homeassistant.feature.chat.port.outbound.ChatSessionRepository
import com.homeassistant.feature.chat.port.outbound.ChatSessionStart
import com.homeassistant.feature.chat.port.outbound.ChatTurn

/** Hands out numbered provider chats and records what it was asked. */
internal class RecordingChatGateway(
    private val turnResult: ChatGatewayResult = ChatGatewayResult.Success("grounded answer"),
    private val createFailure: Exception? = null,
    private val events: MutableList<String>? = null,
    private val onTurn: (ChatTurn) -> Unit = {},
) : ChatGateway {
    var executedPrompt: String? = null
    var executedTurn: ChatTurn? = null
    var executedThreadId: String? = null
    val createdThreadIds = mutableListOf<String>()
    val executedThreadIds = mutableListOf<String>()
    val endedThreadIds = mutableListOf<String>()
    private var nextThreadId = 1

    override fun begin(): Result<ChatId> {
        createFailure?.let { return Result.failure(it) }
        events?.add("begin")
        return Result.success(
            ChatId("new-thread-${nextThreadId++}").also { createdThreadIds += it.value },
        )
    }

    override fun chat(chatId: ChatId, turn: ChatTurn): ChatGatewayResult {
        events?.add("continue")
        executedTurn = turn
        onTurn(turn)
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
    private var nextSessionId = 1

    override fun findActiveByUser(userId: UserId): ChatSession? = activeSessions[userId]

    override fun save(start: ChatSessionStart): ChatSession = if (failStart) error("start failed") else ChatSession(
        id = nextSessionId++,
        userId = start.userId,
        chatId = start.chatId,
        createdAt = start.now,
        lastActiveAt = start.now,
    ).also {
        events?.add("start")
        activeSessions[start.userId] = it
    }

    override fun save(renewal: ChatSessionRenewal): ChatSession {
        if (expireOnRenewal) activeSessions.remove(renewal.userId)
        val active = activeSessions[renewal.userId]?.takeIf { it.id == renewal.sessionId }
            ?: throw ChatSessionConflict(renewal.sessionId)
        return active.copy(lastActiveAt = renewal.now).also { activeSessions[renewal.userId] = it }
    }

    override fun save(deactivation: ChatSessionDeactivation): List<ChatSession> {
        val deactivated = when (deactivation) {
            is ChatSessionDeactivation.OfSession ->
                listOfNotNull(activeSessions[deactivation.userId]?.takeIf { it.id == deactivation.sessionId })
            is ChatSessionDeactivation.IdleSince ->
                activeSessions.values.filter { it.lastActiveAt <= deactivation.beforeInclusive }
        }
        deactivated.forEach { activeSessions.remove(it.userId) }
        return deactivated
    }
}
