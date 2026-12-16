package com.homeassistant.feature.chat.port.outbound

import com.homeassistant.sharedkernel.UserId

data class ChatSession(
    val id: Int,
    val userId: UserId,
    val chatId: ChatId,
    val createdAt: Long,
    val lastActiveAt: Long,
)

/** A renewal of a session that is no longer its user's active session. */
class ChatSessionConflict(sessionId: Int) : IllegalStateException("chat session is no longer active: $sessionId")

/** Stores each user's model chats and which one is active. */
interface ChatSessionRepository {
    /** [userId]'s active session, or null. */
    fun findActiveByUser(userId: UserId): ChatSession?

    /** Starts [chatId] at [now] as [userId]'s active session, replacing the previous one, and returns it. */
    fun saveActive(userId: UserId, chatId: ChatId, now: Long): ChatSession

    /**
     * Marks session [sessionId] active at [now] and returns it.
     * @throws ChatSessionConflict when the session is no longer [userId]'s active session.
     */
    fun saveActivity(userId: UserId, sessionId: Int, now: Long): ChatSession

    /** Deactivates session [sessionId] and returns it, or null when it is no longer [userId]'s active session. */
    fun deleteActive(userId: UserId, sessionId: Int): ChatSession?

    /** Deactivates every active session last active at or before [beforeInclusive] and returns them. */
    fun deleteActiveIdleSince(beforeInclusive: Long): List<ChatSession>
}
