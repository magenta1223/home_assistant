package com.homeassistant.feature.chat.adapter.outbound.persistence

import com.homeassistant.feature.chat.api.port.inbound.ChatExchange
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatSession
import com.homeassistant.feature.chat.port.outbound.ChatSessionConflict
import com.homeassistant.feature.chat.port.outbound.ChatSessionRepository
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update

/** Keeps each user's chat sessions, which one is active, and the active one's exchanges in [db]. */
class ChatSessionRepositoryImpl(
    private val db: SqliteDatabases,
) : ChatSessionRepository {
    override fun findActiveByUser(userId: UserId): ChatSession? = db.read {
        findActive(ActiveChatSessionTable.userId eq userId.value).singleOrNull()
    }

    override fun saveActive(userId: UserId, chatId: ChatId, now: Long): ChatSession = db.write {
        val id = ChatSessionTable.insert {
            it[ChatSessionTable.userId] = userId.value
            it[conversationId] = chatId.value
            it[createdAt] = now
            it[lastActiveAt] = now
        }[ChatSessionTable.id]
        deactivateAll(findActive(ActiveChatSessionTable.userId eq userId.value))
        ActiveChatSessionTable.insert {
            it[ActiveChatSessionTable.userId] = userId.value
            it[sessionId] = id
        }
        sessionRow(id).toSession()
    }

    override fun saveActivity(userId: UserId, sessionId: Int, now: Long): ChatSession = db.write {
        renewActive(userId, sessionId, now)
    }

    override fun saveExchange(userId: UserId, sessionId: Int, exchange: ChatExchange, now: Long): ChatSession = db.write {
        renewActive(userId, sessionId, now).also {
            ChatExchangeTable.insert {
                it[ChatExchangeTable.sessionId] = sessionId
                it[question] = exchange.question
                it[answer] = exchange.answer
            }
        }
    }

    override fun findExchanges(sessionId: Int): List<ChatExchange> = db.read {
        ChatExchangeTable.selectAll()
            .where { ChatExchangeTable.sessionId eq sessionId }
            .orderBy(ChatExchangeTable.id)
            .map { ChatExchange(it[ChatExchangeTable.question], it[ChatExchangeTable.answer]) }
    }

    override fun deleteActive(userId: UserId, sessionId: Int): ChatSession? = db.write {
        deactivateAll(findActive(isActive(userId, sessionId))).singleOrNull()
    }

    override fun deleteActiveIdleSince(beforeInclusive: Long): List<ChatSession> = db.write {
        deactivateAll(findActive(ChatSessionTable.lastActiveAt lessEq beforeInclusive))
    }

    /** Marks [userId]'s active session [sessionId] active at [now] and returns it. */
    private fun renewActive(userId: UserId, sessionId: Int, now: Long): ChatSession {
        findActive(isActive(userId, sessionId)).singleOrNull() ?: throw ChatSessionConflict(sessionId)
        ChatSessionTable.update({ ChatSessionTable.id eq sessionId }) {
            it[lastActiveAt] = now
        }
        return sessionRow(sessionId).toSession()
    }

    /** Takes each of [sessions] out of the active sessions, deletes their exchanges and returns them. */
    private fun deactivateAll(sessions: List<ChatSession>): List<ChatSession> =
        sessions.onEach { session ->
            ActiveChatSessionTable.deleteWhere { isActive(session.userId, session.id) }
            ChatExchangeTable.deleteWhere { sessionId eq session.id }
        }

    private fun findActive(condition: Op<Boolean>): List<ChatSession> =
        (ActiveChatSessionTable innerJoin ChatSessionTable)
            .selectAll()
            .where { condition }
            .map { it.toSession() }

    private fun isActive(userId: UserId, sessionId: Int): Op<Boolean> =
        (ActiveChatSessionTable.userId eq userId.value) and (ActiveChatSessionTable.sessionId eq sessionId)

    private fun sessionRow(id: Int): ResultRow =
        ChatSessionTable.selectAll()
            .where { ChatSessionTable.id eq id }
            .single()

    private fun ResultRow.toSession(): ChatSession =
        ChatSession(
            id = this[ChatSessionTable.id],
            userId = UserId(this[ChatSessionTable.userId]),
            chatId = ChatId(this[ChatSessionTable.conversationId]),
            createdAt = this[ChatSessionTable.createdAt],
            lastActiveAt = this[ChatSessionTable.lastActiveAt],
        )
}
