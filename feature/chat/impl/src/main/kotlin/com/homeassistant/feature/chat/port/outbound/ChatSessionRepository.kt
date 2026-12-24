package com.homeassistant.feature.chat.port.outbound

import com.homeassistant.feature.chat.api.port.inbound.ChatExchange
import com.homeassistant.sharedkernel.UserId

data class ChatSession(
    val id: Int,
    val userId: UserId,
    val chatId: ChatId,
    val createdAt: Long,
    val lastActiveAt: Long,
)

/** A change to a session that is no longer its user's active session. */
class ChatSessionConflict(sessionId: Int) : IllegalStateException("chat session is no longer active: $sessionId")

/** Stores each user's model chats, which one is active, and what was said in the active one. */
interface ChatSessionRepository {
    /** [userId]'s active session, or null. */
    fun findActiveByUser(userId: UserId): ChatSession?

    /**
     * Starts [chatId] at [now] as [userId]'s active session, replacing the previous one and deleting its exchanges, and
     * returns it.
     */
    fun saveActive(userId: UserId, chatId: ChatId, now: Long): ChatSession

    /**
     * Marks session [sessionId] active at [now] and returns it.
     * @throws ChatSessionConflict when the session is no longer [userId]'s active session.
     */
    fun saveActivity(userId: UserId, sessionId: Int, now: Long): ChatSession

    /**
     * Adds [exchange] to session [sessionId], marks the session active at [now] and returns it.
     * @throws ChatSessionConflict when the session is no longer [userId]'s active session.
     */
    fun saveExchange(userId: UserId, sessionId: Int, exchange: ChatExchange, now: Long): ChatSession

    /** The exchanges of session [sessionId], oldest first; none once it is no longer active. */
    fun findExchanges(sessionId: Int): List<ChatExchange>

    /**
     * Deactivates session [sessionId], deletes its exchanges and returns it, or null when it is no longer [userId]'s
     * active session.
     */
    fun deleteActive(userId: UserId, sessionId: Int): ChatSession?

    /**
     * Deactivates every active session last active at or before [beforeInclusive], deletes their exchanges and returns
     * the sessions.
     */
    fun deleteActiveIdleSince(beforeInclusive: Long): List<ChatSession>
}
