package com.homeassistant.feature.chat.usecase

import com.homeassistant.domain.identity.UserId
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatSessionStart
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChatSessionServiceTest {
    @Test
    fun `resumes the user's active session within its idle lease`() {
        val store = RecordingSessionStore().apply { save(ChatSessionStart(USER_ID, ChatId("existing-thread"), NOW - 1)) }
        val client = RecordingChatGateway()

        val session = ChatSessionService(store, client, CLOCK).resumeOrStart(USER_ID)

        assertEquals(ChatId("existing-thread"), session?.chatId)
        assertEquals(NOW, session?.lastActiveAt)
        assertEquals(emptyList(), client.createdThreadIds)
    }

    @Test
    fun `starts a new chat when the active session expires before it is renewed`() {
        val store = RecordingSessionStore(expireOnRenewal = true).apply {
            save(ChatSessionStart(USER_ID, ChatId("existing-thread"), NOW - 1))
        }
        val client = RecordingChatGateway()

        val session = ChatSessionService(store, client, CLOCK).resumeOrStart(USER_ID)

        assertEquals(ChatId("new-thread-1"), session?.chatId)
    }

    @Test
    fun `ends an idle session's chat before starting a replacement`() {
        val store = RecordingSessionStore().apply {
            save(ChatSessionStart(USER_ID, ChatId("expired-thread"), NOW - ChatSessionService.IDLE_TIMEOUT_MILLIS))
        }
        val client = RecordingChatGateway()

        val session = ChatSessionService(store, client, CLOCK).resumeOrStart(USER_ID)

        assertEquals(listOf("expired-thread"), client.endedThreadIds)
        assertEquals(ChatId("new-thread-1"), session?.chatId)
    }

    @Test
    fun `ends a created chat when its session cannot be stored`() {
        val store = RecordingSessionStore(failStart = true)
        val client = RecordingChatGateway()

        assertNull(ChatSessionService(store, client, CLOCK).resumeOrStart(USER_ID))

        assertEquals(listOf("new-thread-1"), client.endedThreadIds)
        assertNull(store.findActiveByUser(USER_ID))
    }

    @Test
    fun `expires every session idle for ten minutes and ends its chat`() {
        val store = RecordingSessionStore().apply {
            save(ChatSessionStart(UserId("user-a"), ChatId("thread-a"), NOW - TIMEOUT))
            save(ChatSessionStart(UserId("user-b"), ChatId("thread-b"), NOW - TIMEOUT - 1))
            save(ChatSessionStart(UserId("user-c"), ChatId("thread-c"), NOW - TIMEOUT + 1))
        }
        val client = RecordingChatGateway()

        assertEquals(2, ChatSessionService(store, client, CLOCK).execute())

        assertEquals(listOf("thread-a", "thread-b"), client.endedThreadIds)
        assertEquals(ChatId("thread-c"), store.findActiveByUser(UserId("user-c"))?.chatId)
    }

    private companion object {
        const val NOW = 1_000_000L
        const val TIMEOUT = ChatSessionService.IDLE_TIMEOUT_MILLIS
        val CLOCK: Clock = Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC)
        val USER_ID = UserId("member-1")
    }
}
