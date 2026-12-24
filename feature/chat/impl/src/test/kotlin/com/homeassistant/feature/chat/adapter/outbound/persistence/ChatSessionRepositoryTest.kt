package com.homeassistant.feature.chat.adapter.outbound.persistence

import com.homeassistant.feature.chat.api.port.inbound.ChatExchange
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatSessionConflict
import com.homeassistant.feature.chat.port.outbound.ChatSessionRepository
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ChatSessionRepositoryTest {
    @Test
    fun `a started session is its user's active session until another replaces it`() = withSessions { sessions ->
        val first = sessions.saveActive(USER_ID, ChatId("thread-1"), 100)
        assertEquals(first, sessions.findActiveByUser(USER_ID))
        assertNull(sessions.findActiveByUser(UserId("different-user")))

        val second = sessions.saveActive(USER_ID, ChatId("thread-2"), 200)

        assertEquals(second, sessions.findActiveByUser(USER_ID))
        assertFailsWith<ChatSessionConflict> { sessions.saveActivity(USER_ID, first.id, 300) }
    }

    @Test
    fun `renewing the active session moves its last activity`() = withSessions { sessions ->
        val session = sessions.saveActive(USER_ID, ChatId("thread-1"), 100)

        val renewed = sessions.saveActivity(USER_ID, session.id, 150)

        assertEquals(session.copy(lastActiveAt = 150), renewed)
        assertEquals(renewed, sessions.findActiveByUser(USER_ID))
        assertFailsWith<ChatSessionConflict> {
            sessions.saveActivity(UserId("different-user"), session.id, 160)
        }
    }

    @Test
    fun `deactivates only the named session while it is active`() = withSessions { sessions ->
        val session = sessions.saveActive(USER_ID, ChatId("thread-1"), 100)

        assertNull(sessions.deleteActive(UserId("different-user"), session.id))
        assertEquals(session, sessions.deleteActive(USER_ID, session.id))
        assertNull(sessions.deleteActive(USER_ID, session.id))
        assertNull(sessions.findActiveByUser(USER_ID))
    }

    @Test
    fun `deactivates sessions idle at the boundary`() = withSessions { sessions ->
        val idle = sessions.saveActive(USER_ID, ChatId("idle-thread"), 100)
        val recent = sessions.saveActive(UserId("member-2"), ChatId("recent-thread"), 101)

        assertEquals(listOf(idle), sessions.deleteActiveIdleSince(100))
        assertNull(sessions.findActiveByUser(USER_ID))
        assertEquals(recent, sessions.findActiveByUser(UserId("member-2")))
    }

    @Test
    fun `an exchange is kept in its session and moves the session's last activity`() = withSessions { sessions ->
        val session = sessions.saveActive(USER_ID, ChatId("thread-1"), 100)
        val other = sessions.saveActive(UserId("member-2"), ChatId("thread-2"), 100)

        sessions.saveExchange(USER_ID, session.id, FIRST_EXCHANGE, 110)
        val renewed = sessions.saveExchange(USER_ID, session.id, SECOND_EXCHANGE, 120)

        assertEquals(session.copy(lastActiveAt = 120), renewed)
        assertEquals(listOf(FIRST_EXCHANGE, SECOND_EXCHANGE), sessions.findExchanges(session.id))
        assertEquals(emptyList(), sessions.findExchanges(other.id))
    }

    @Test
    fun `an exchange is refused once its session is no longer active`() = withSessions { sessions ->
        val session = sessions.saveActive(USER_ID, ChatId("thread-1"), 100)
        sessions.deleteActive(USER_ID, session.id)

        assertFailsWith<ChatSessionConflict> { sessions.saveExchange(USER_ID, session.id, FIRST_EXCHANGE, 110) }

        assertEquals(emptyList(), sessions.findExchanges(session.id))
    }

    @Test
    fun `a session's exchanges are deleted when it is ended, expires or is replaced`() = withSessions { sessions ->
        fun sessionWithExchange(userId: UserId, chatId: String) =
            sessions.saveActive(userId, ChatId(chatId), 100)
                .let { sessions.saveExchange(userId, it.id, FIRST_EXCHANGE, 100) }
        val ended = sessionWithExchange(USER_ID, "ended")
        sessions.deleteActive(USER_ID, ended.id)
        val replaced = sessionWithExchange(USER_ID, "replaced")
        sessions.saveActive(USER_ID, ChatId("replacement"), 200)
        val expired = sessionWithExchange(UserId("member-2"), "expired")
        sessions.deleteActiveIdleSince(100)

        assertEquals(emptyList(), listOf(ended, replaced, expired).flatMap { sessions.findExchanges(it.id) })
    }

    private fun withSessions(block: (ChatSessionRepository) -> Unit) {
        val path = Files.createTempFile("chat-sessions", ".db")
        try {
            block(ChatSessionRepositoryImpl(DatabaseFactory.init(path.toString())))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val USER_ID = UserId("member-1")
        val FIRST_EXCHANGE = ChatExchange("first question", "first answer")
        val SECOND_EXCHANGE = ChatExchange("second question", "second answer")
    }
}
