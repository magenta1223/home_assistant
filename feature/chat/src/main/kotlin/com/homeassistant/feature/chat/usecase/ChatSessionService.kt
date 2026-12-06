package com.homeassistant.feature.chat.usecase

import com.homeassistant.application.port.inbound.chat.ExpireIdleChats
import com.homeassistant.domain.identity.UserId
import com.homeassistant.feature.chat.port.outbound.ChatGateway
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatSession
import com.homeassistant.feature.chat.port.outbound.ChatSessionConflict
import com.homeassistant.feature.chat.port.outbound.ChatSessionDeactivation
import com.homeassistant.feature.chat.port.outbound.ChatSessionRenewal
import com.homeassistant.feature.chat.port.outbound.ChatSessionRepository
import com.homeassistant.feature.chat.port.outbound.ChatSessionStart
import org.slf4j.LoggerFactory
import java.time.Clock

/**
 * Keeps each user's provider chat session: resumes it while the user was active within [IDLE_TIMEOUT_MILLIS], starts a
 * new one otherwise, and expires the idle ones. A session that stops being active always has its provider chat ended.
 */
class ChatSessionService(
    private val sessions: ChatSessionRepository,
    private val chatGateway: ChatGateway,
    private val clock: Clock = Clock.systemUTC(),
) : ExpireIdleChats {
    private val log = LoggerFactory.getLogger(javaClass)

    /** The user's active session renewed now, or a new one when there is none or it was idle; null when starting failed. */
    fun resumeOrStart(userId: UserId): ChatSession? = resume(userId) ?: start(userId)

    /** [session] renewed now, or null when it stopped being active meanwhile. */
    fun renew(session: ChatSession): ChatSession? =
        runCatching { sessions.save(ChatSessionRenewal(session.userId, session.id, clock.millis())) }.fold(
            onSuccess = { it },
            onFailure = { error ->
                if (error !is ChatSessionConflict) throw error
                null
            },
        )

    /** Deactivates [session] and ends its provider chat, unless the idle expiry already did both. */
    fun release(session: ChatSession) {
        endChats(sessions.save(ChatSessionDeactivation.OfSession(session.userId, session.id)))
    }

    /** Expires sessions idle for [IDLE_TIMEOUT_MILLIS], ends their provider chats and returns how many expired. */
    override fun execute(): Int {
        val expired = sessions.save(ChatSessionDeactivation.IdleSince(clock.millis() - IDLE_TIMEOUT_MILLIS))
        endChats(expired)
        if (expired.isNotEmpty()) log.info("Expired idle episode conversations count={}", expired.size)
        return expired.size
    }

    /** The user's active session renewed now, or null when there is none; an idle one is released instead. */
    private fun resume(userId: UserId): ChatSession? {
        val active = sessions.findActiveByUser(userId) ?: return null
        if (clock.millis() - active.lastActiveAt >= IDLE_TIMEOUT_MILLIS) {
            release(active)
            return null
        }
        return renew(active)?.also { log.info("Episode conversation sessionMode=resume") }
    }

    /** A new provider chat made the user's active session, or null when that failed. */
    private fun start(userId: UserId): ChatSession? =
        chatGateway.begin().fold(
            onSuccess = { chatId -> activate(userId, chatId) },
            onFailure = ::failStart,
        )

    private fun activate(userId: UserId, chatId: ChatId): ChatSession? =
        runCatching { sessions.save(ChatSessionStart(userId, chatId, clock.millis())) }.fold(
            onSuccess = { session -> session.also { log.info("Episode conversation sessionMode=start") } },
            onFailure = { error ->
                chatGateway.end(chatId)
                failStart(error)
            },
        )

    private fun failStart(error: Throwable): ChatSession? {
        log.warn("Episode conversation session start failed category={}", error.javaClass.simpleName)
        return null
    }

    /** Ends the provider chats of [released]; a chat that fails to end is logged and the rest still end. */
    private fun endChats(released: List<ChatSession>) {
        released.forEach { session ->
            runCatching { chatGateway.end(session.chatId) }
                .onFailure { log.warn("Failed to end released conversation category={}", it.javaClass.simpleName) }
        }
    }

    companion object {
        /** How long a session stays resumable after the user's last turn. */
        const val IDLE_TIMEOUT_MILLIS = 600_000L
    }
}
