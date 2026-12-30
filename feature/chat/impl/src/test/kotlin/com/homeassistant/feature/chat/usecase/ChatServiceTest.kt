package com.homeassistant.feature.chat.usecase

import com.homeassistant.feature.chat.api.port.inbound.ChatExchange
import com.homeassistant.feature.chat.api.port.inbound.ChatRequest
import com.homeassistant.feature.chat.api.port.inbound.ChatResult
import com.homeassistant.feature.chat.api.port.inbound.ChatSessionResult
import com.homeassistant.feature.chat.port.outbound.ChatGatewayResult
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatServiceTest {
    @Test
    fun `answers the question in a new provider chat`() {
        val events = mutableListOf<String>()
        val store = RecordingSessionStore(events = events)
        val client = RecordingChatGateway(events = events)

        val result = handler(store, client).answer(REQUEST)

        assertEquals(ChatResult.AnswerReady("grounded answer"), result)
        assertTrue(client.executedPrompt.orEmpty().contains("question"))
        assertEquals(listOf("begin", "start", "continue"), events)
    }

    @Test
    fun `early in the morning in Korea, still yesterday in UTC, the provider is told the day in Korea`() {
        val client = RecordingChatGateway()
        val earlyInKorea = Clock.fixed(Instant.parse("2026-12-29T22:30:00Z"), ZoneOffset.UTC)

        handler(RecordingSessionStore(), client, clock = earlyInKorea).answer(REQUEST)

        assertTrue(client.executedPrompt.orEmpty().contains("Current time is Wed, 30 Dec 2026 07:30:00 +0900."))
    }

    @Test
    fun `a prepared session answers the first question without starting another chat`() {
        val store = RecordingSessionStore()
        val client = RecordingChatGateway()
        val handler = handler(store, client)

        assertEquals(ChatSessionResult.Ready(emptyList()), handler.prepareSession(USER_ID))
        handler.answer(REQUEST)

        assertEquals(listOf("new-thread-1"), client.createdThreadIds)
        assertEquals(listOf("new-thread-1"), client.executedThreadIds)
    }

    @Test
    fun `preparing keeps the user's active session`() {
        val store = RecordingSessionStore().apply {
            saveActive(USER_ID, ChatId("existing-thread"), NOW - 1)
        }
        val client = RecordingChatGateway()

        assertEquals(ChatSessionResult.Ready(emptyList()), handler(store, client).prepareSession(USER_ID))

        assertEquals(emptyList(), client.createdThreadIds)
        assertEquals(NOW, store.findActiveByUser(USER_ID)?.lastActiveAt)
    }

    @Test
    fun `preparing again returns what was said in the session, oldest first`() {
        val handler = handler(RecordingSessionStore(), RecordingChatGateway())
        handler.answer(REQUEST)
        handler.answer(ChatRequest(USER_ID, "follow up"))

        assertEquals(
            ChatSessionResult.Ready(
                listOf(ChatExchange("question", "grounded answer"), ChatExchange("follow up", "grounded answer")),
            ),
            handler.prepareSession(USER_ID),
        )
    }

    @Test
    fun `an answer that comes after its session expired is still given`() {
        val store = RecordingSessionStore(expireOnRenewal = true)

        assertEquals(ChatResult.AnswerReady("grounded answer"), handler(store, RecordingChatGateway()).answer(REQUEST))
    }

    @Test
    fun `a session that cannot be started is unavailable`() {
        val client = RecordingChatGateway(createFailure = IllegalStateException("create failed"))

        assertEquals(ChatSessionResult.Unavailable, handler(RecordingSessionStore(), client).prepareSession(USER_ID))
    }

    @Test
    fun `keeps different users on different conversation threads`() {
        val store = RecordingSessionStore()
        val client = RecordingChatGateway()
        val handler = handler(store, client)
        val secondUser = UserId("member-2")

        handler.answer(REQUEST)
        handler.answer(
            ChatRequest(
                secondUser,
                "question",
            ),
        )
        handler.answer(
            ChatRequest(
                USER_ID,
                "follow up",
            ),
        )
        handler.answer(
            ChatRequest(
                secondUser,
                "follow up",
            ),
        )

        assertEquals(
            listOf("new-thread-1", "new-thread-2", "new-thread-1", "new-thread-2"),
            client.executedThreadIds,
        )
    }

    @Test
    fun `ends a newly created thread when its turn fails`() {
        val store = RecordingSessionStore()
        val client = RecordingChatGateway(turnResult = ChatGatewayResult.Failure)
        val handler = handler(store, client)

        assertEquals(ChatResult.Failed, handler.answer(REQUEST))

        assertEquals(listOf("new-thread-1"), client.endedThreadIds)
        assertNull(store.findActiveByUser(USER_ID))
    }

    @Test
    fun `ends an active thread when its turn fails`() {
        val store = RecordingSessionStore().apply {
            saveActive(USER_ID, ChatId("existing-thread"), NOW - 1)
        }
        val client = RecordingChatGateway(turnResult = ChatGatewayResult.Failure)
        val handler = handler(store, client)

        assertEquals(ChatResult.Failed, handler.answer(REQUEST))

        assertEquals(emptyList(), client.createdThreadIds)
        assertEquals(listOf("existing-thread"), client.endedThreadIds)
        assertNull(store.findActiveByUser(USER_ID))
    }

    @Test
    fun `a turn refused while the chat answers an earlier one keeps the session`() {
        val store = RecordingSessionStore().apply {
            saveActive(USER_ID, ChatId("existing-thread"), NOW - 1)
        }
        val client = RecordingChatGateway(turnResult = ChatGatewayResult.Busy)

        assertEquals(ChatResult.Failed, handler(store, client).answer(REQUEST))

        assertEquals(emptyList(), client.endedThreadIds)
        assertEquals(ChatId("existing-thread"), store.findActiveByUser(USER_ID)?.chatId)
    }

    @Test
    fun `does not execute a turn when thread creation fails`() {
        val store = RecordingSessionStore()
        val client = RecordingChatGateway(createFailure = IllegalStateException("create failed"))
        val handler = handler(store, client)

        assertEquals(ChatResult.Failed, handler.answer(REQUEST))

        assertEquals(null, client.executedThreadId)
    }

    @Test
    fun `every turn of a session gets the user's token, which outlasts the turns`() {
        val grants = ContextGrants(EVERYONE_IN_A_HOUSEHOLD)
        val client = RecordingChatGateway()
        val handler = handler(RecordingSessionStore(), client, grants)

        handler.answer(REQUEST)
        val firstToken = assertNotNull(client.executedTurn).contextToken
        handler.answer(ChatRequest(USER_ID, "follow up"))
        val secondToken = assertNotNull(client.executedTurn).contextToken

        assertEquals(firstToken, secondToken)
        assertEquals(USER_ID, grants.ownerOf(secondToken))
    }

    @Test
    fun `a failed turn ends the session and its token`() {
        val grants = ContextGrants(EVERYONE_IN_A_HOUSEHOLD)
        val client = RecordingChatGateway(turnResult = ChatGatewayResult.Failure)
        val handler = handler(RecordingSessionStore(), client, grants)

        assertEquals(ChatResult.Failed, handler.answer(REQUEST))

        val token = assertNotNull(client.executedTurn).contextToken
        assertNull(grants.ownerOf(token))
    }

    private fun handler(
        store: RecordingSessionStore,
        client: RecordingChatGateway,
        grants: ContextGrants = ContextGrants(EVERYONE_IN_A_HOUSEHOLD),
        clock: Clock = FIXED_CLOCK,
    ) = ChatService(
        sessions = ChatSessionService(store, client, grants, clock),
        grants = grants,
        chatGateway = client,
        zone = ZoneId.of("Asia/Seoul"),
        clock = clock,
    )

    private companion object {
        const val NOW = 1_000_000L
        val FIXED_CLOCK: Clock = Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC)
        val USER_ID = UserId("member-1")
        val REQUEST = ChatRequest(USER_ID, "question")
    }
}
