package com.homeassistant.feature.chat.usecase

import com.homeassistant.feature.chat.api.port.inbound.ChatExchange
import com.homeassistant.feature.chat.port.inbound.ExpireIdleChats
import com.homeassistant.feature.chat.port.outbound.ChatGateway
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatSession
import com.homeassistant.feature.chat.port.outbound.ChatSessionConflict
import com.homeassistant.feature.chat.port.outbound.ChatSessionRepository
import com.homeassistant.sharedkernel.UserId
import org.slf4j.LoggerFactory
import java.time.Clock

/**
 * Keeps each user's provider chat session: resumes it while the user was active within [IDLE_TIMEOUT_MILLIS], starts a
 * new one otherwise, and expires the idle ones. A session that stops being active always has its provider chat ended
 * and its user's context token revoked by [grants]. Starting, ending and expiring run one at a time, so an expiry never
 * revokes the token of a session the same user started meanwhile.
 */
class ChatSessionService(
    private val sessions: ChatSessionRepository,
    private val chatGateway: ChatGateway,
    private val grants: ContextGrants,
    private val clock: Clock = Clock.systemUTC(),
) : ExpireIdleChats {
    private val log = LoggerFactory.getLogger(javaClass)

    /** The user's active session renewed now, or a new one when there is none or it was idle; null when starting failed. */
    @Synchronized
    fun resumeOrStart(userId: UserId): ChatSession? = resume(userId) ?: start(userId)

    /** Keeps [exchange] in [session] and renews it now, unless the session stopped being active meanwhile. */
    fun record(session: ChatSession, exchange: ChatExchange) {
        whileActive { sessions.saveExchange(session.userId, session.id, exchange, clock.millis()) }
    }

    /** What was said in [session] so far, oldest first. */
    fun exchangesOf(session: ChatSession): List<ChatExchange> = sessions.findExchanges(session.id)

    /** Deactivates [session], ends its provider chat and revokes its token, unless the idle expiry already did. */
    @Synchronized
    fun release(session: ChatSession) {
        endChats(listOfNotNull(sessions.deleteActive(session.userId, session.id)))
    }

    /**
     * Expires sessions idle for [IDLE_TIMEOUT_MILLIS], ends their provider chats, revokes their tokens and returns how
     * many expired.
     */
    @Synchronized
    override fun execute(): Int {
        val expired = sessions.deleteActiveIdleSince(clock.millis() - IDLE_TIMEOUT_MILLIS)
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
        return whileActive { sessions.saveActivity(userId, active.id, clock.millis()) }
            ?.also { log.info("Episode conversation sessionMode=resume") }
    }

    /** The session [save] changed, or null when it stopped being active meanwhile. */
    private fun whileActive(save: () -> ChatSession): ChatSession? =
        try {
            save()
        } catch (_: ChatSessionConflict) {
            null
        }

    /**
     * A new provider chat, looking context up with the user's token, made the user's active session, or null when that
     * failed and the token was revoked.
     */
    private fun start(userId: UserId): ChatSession? =
        chatGateway.begin(grants.getOrIssueToken(userId)).fold(
            onSuccess = { chatId -> activate(userId, chatId) },
            onFailure = { error -> failStart(userId, error) },
        )

    private fun activate(userId: UserId, chatId: ChatId): ChatSession? =
        runCatching { sessions.saveActive(userId, chatId, clock.millis()) }.fold(
            onSuccess = { session -> session.also { log.info("Episode conversation sessionMode=start") } },
            onFailure = { error ->
                chatGateway.end(chatId)
                failStart(userId, error)
            },
        )

    private fun failStart(userId: UserId, error: Throwable): ChatSession? {
        grants.revoke(userId)
        log.warn("Episode conversation session start failed category={}", error.javaClass.simpleName)
        return null
    }

    /**
     * Revokes the tokens and ends the provider chats of [released]; a chat that fails to end is logged and the rest
     * still end.
     */
    private fun endChats(released: List<ChatSession>) {
        released.forEach { session ->
            grants.revoke(session.userId)
            runCatching { chatGateway.end(session.chatId) }
                .onFailure { log.warn("Failed to end released conversation category={}", it.javaClass.simpleName) }
        }
    }

    companion object {
        /** How long a session stays resumable after the user's last turn. */
        const val IDLE_TIMEOUT_MILLIS = 600_000L
    }
}
