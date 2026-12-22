package com.homeassistant.feature.chat.usecase

import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ChatSessionServiceTest {
    @Test
    fun `resumes the user's active session within its idle lease`() {
        val store = RecordingSessionStore().apply { saveActive(USER_ID, ChatId("existing-thread"), NOW - 1) }
        val client = RecordingChatGateway()

        val session = service(store, client).resumeOrStart(USER_ID)

        assertEquals(ChatId("existing-thread"), session?.chatId)
        assertEquals(NOW, session?.lastActiveAt)
        assertEquals(emptyList(), client.createdThreadIds)
    }

    @Test
    fun `starts a new chat when the active session expires before it is renewed`() {
        val store = RecordingSessionStore(expireOnRenewal = true).apply {
            saveActive(USER_ID, ChatId("existing-thread"), NOW - 1)
        }
        val client = RecordingChatGateway()

        val session = service(store, client).resumeOrStart(USER_ID)

        assertEquals(ChatId("new-thread-1"), session?.chatId)
    }

    @Test
    fun `ends an idle session's chat before starting a replacement`() {
        val store = RecordingSessionStore().apply {
            saveActive(USER_ID, ChatId("expired-thread"), NOW - ChatSessionService.IDLE_TIMEOUT_MILLIS)
        }
        val client = RecordingChatGateway()

        val session = service(store, client).resumeOrStart(USER_ID)

        assertEquals(listOf("expired-thread"), client.endedThreadIds)
        assertEquals(ChatId("new-thread-1"), session?.chatId)
    }

    @Test
    fun `ends a created chat when its session cannot be stored`() {
        val store = RecordingSessionStore(failStart = true)
        val client = RecordingChatGateway()

        assertNull(service(store, client).resumeOrStart(USER_ID))

        assertEquals(listOf("new-thread-1"), client.endedThreadIds)
        assertNull(store.findActiveByUser(USER_ID))
    }

    @Test
    fun `expires every session idle for ten minutes and ends its chat`() {
        val store = RecordingSessionStore().apply {
            saveActive(UserId("user-a"), ChatId("thread-a"), NOW - TIMEOUT)
            saveActive(UserId("user-b"), ChatId("thread-b"), NOW - TIMEOUT - 1)
            saveActive(UserId("user-c"), ChatId("thread-c"), NOW - TIMEOUT + 1)
        }
        val client = RecordingChatGateway()

        assertEquals(2, service(store, client).execute())

        assertEquals(listOf("thread-a", "thread-b"), client.endedThreadIds)
        assertEquals(ChatId("thread-c"), store.findActiveByUser(UserId("user-c"))?.chatId)
    }

    @Test
    fun `a new session's chat begins with the user's token`() {
        val grants = ContextGrants(EVERYONE_IN_A_HOUSEHOLD)
        val client = RecordingChatGateway()

        service(RecordingSessionStore(), client, grants).resumeOrStart(USER_ID)

        assertEquals(listOf(USER_ID), client.beginTokens.map(grants::ownerOf))
    }

    @Test
    fun `a session that fails to start revokes the token its chat began with`() {
        val grants = ContextGrants(EVERYONE_IN_A_HOUSEHOLD)
        val client = RecordingChatGateway(createFailure = IllegalStateException("create failed"))

        assertNull(service(RecordingSessionStore(), client, grants).resumeOrStart(USER_ID))

        assertNull(grants.ownerOf(client.beginTokens.single()))
    }

    @Test
    fun `releasing a session revokes its user's token`() {
        val grants = ContextGrants(EVERYONE_IN_A_HOUSEHOLD)
        val service = service(RecordingSessionStore(), RecordingChatGateway(), grants)
        val session = assertNotNull(service.resumeOrStart(USER_ID))
        val token = grants.getOrIssueToken(USER_ID)

        service.release(session)

        assertNull(grants.ownerOf(token))
    }

    @Test
    fun `expiring an idle session revokes its user's token and leaves an active user's token`() {
        val idleUser = UserId("user-a")
        val activeUser = UserId("user-b")
        val store = RecordingSessionStore().apply {
            saveActive(idleUser, ChatId("thread-a"), NOW - TIMEOUT)
            saveActive(activeUser, ChatId("thread-b"), NOW)
        }
        val grants = ContextGrants(EVERYONE_IN_A_HOUSEHOLD)
        val idleToken = grants.getOrIssueToken(idleUser)
        val activeToken = grants.getOrIssueToken(activeUser)

        service(store, RecordingChatGateway(), grants).execute()

        assertNull(grants.ownerOf(idleToken))
        assertEquals(activeUser, grants.ownerOf(activeToken))
    }

    private fun service(
        store: RecordingSessionStore,
        client: RecordingChatGateway,
        grants: ContextGrants = ContextGrants(EVERYONE_IN_A_HOUSEHOLD),
    ) = ChatSessionService(store, client, grants, CLOCK)

    private companion object {
        const val NOW = 1_000_000L
        const val TIMEOUT = ChatSessionService.IDLE_TIMEOUT_MILLIS
        val CLOCK: Clock = Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC)
        val USER_ID = UserId("member-1")
    }
}
