package com.homeassistant.feature.chat.usecase

import com.homeassistant.feature.chat.api.port.inbound.ChatRequest
import com.homeassistant.feature.chat.api.port.inbound.ChatResult
import com.homeassistant.feature.chat.port.outbound.ChatGatewayResult
import com.homeassistant.feature.chat.port.outbound.ChatId
import com.homeassistant.feature.chat.port.outbound.ChatSessionStart
import com.homeassistant.feature.chat.port.outbound.HouseholdMembership
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Duration
import java.time.Instant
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
            save(ChatSessionStart(USER_ID, ChatId("existing-thread"), NOW - 1))
        }
        val client = RecordingChatGateway(turnResult = ChatGatewayResult.Failure)
        val handler = handler(store, client)

        assertEquals(ChatResult.Failed, handler.answer(REQUEST))

        assertEquals(emptyList(), client.createdThreadIds)
        assertEquals(listOf("existing-thread"), client.endedThreadIds)
        assertNull(store.findActiveByUser(USER_ID))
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
    fun `the provider gets a token for the user that ends with the turn`() {
        val grants = ContextGrants(Duration.ofMinutes(10), EVERYONE_IN_A_HOUSEHOLD, FIXED_CLOCK)
        val ownersDuringTurn = mutableListOf<UserId>()
        val client = RecordingChatGateway(
            onTurn = { turn -> ownersDuringTurn += grants.ownerOf(turn.contextToken)!! },
        )
        val handler = ChatService(ChatSessionService(RecordingSessionStore(), client, FIXED_CLOCK), grants, client)

        assertEquals(ChatResult.AnswerReady("grounded answer"), handler.answer(REQUEST))

        val turn = assertNotNull(client.executedTurn)
        assertEquals(listOf(USER_ID), ownersDuringTurn)
        assertTrue(turn.prompt.contains("question"))
        assertNull(grants.ownerOf(turn.contextToken))
    }

    @Test
    fun `a failed turn still ends the token`() {
        val grants = ContextGrants(Duration.ofMinutes(10), EVERYONE_IN_A_HOUSEHOLD, FIXED_CLOCK)
        val client = RecordingChatGateway(turnResult = ChatGatewayResult.Failure)
        val handler = ChatService(ChatSessionService(RecordingSessionStore(), client, FIXED_CLOCK), grants, client)

        assertEquals(ChatResult.Failed, handler.answer(REQUEST))

        val token = assertNotNull(client.executedTurn).contextToken
        assertNull(grants.ownerOf(token))
    }

    private fun handler(
        store: RecordingSessionStore,
        client: RecordingChatGateway,
    ) = ChatService(
        sessions = ChatSessionService(store, client, FIXED_CLOCK),
        grants = ContextGrants(Duration.ofMinutes(10), EVERYONE_IN_A_HOUSEHOLD, FIXED_CLOCK),
        chatGateway = client,
    )

    private companion object {
        const val NOW = 1_000_000L
        val FIXED_CLOCK: Clock = Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC)
        val USER_ID = UserId("member-1")
        val REQUEST = ChatRequest(USER_ID, "question")
        val EVERYONE_IN_A_HOUSEHOLD = HouseholdMembership { true }
    }
}
