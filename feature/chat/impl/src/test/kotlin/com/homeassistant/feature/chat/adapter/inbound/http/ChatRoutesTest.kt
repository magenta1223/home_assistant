package com.homeassistant.feature.chat.adapter.inbound.http

import com.homeassistant.feature.chat.api.port.inbound.Chat
import com.homeassistant.feature.chat.api.port.inbound.ChatExchange
import com.homeassistant.feature.chat.api.port.inbound.ChatRequest
import com.homeassistant.feature.chat.api.port.inbound.ChatResult
import com.homeassistant.feature.chat.api.port.inbound.ChatSessionResult
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChatRoutesTest {
    @Test
    fun `authenticated user owns the HTTP conversation identity`() = testApplication {
        val conversation = RecordingChat(ChatResult.AnswerReady("기억 기반 답변"))
        application {
            configureTestRoutes(conversation)
        }

        val response = client.post(ROUTE_EPISODE_CONVERSATION) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody(
                """{
                  "question":" 무엇을 기억하고 있어? ",
                  "userId":"intruder"
                }""".trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("기억 기반 답변"))
        val captured = conversation.requests.single()
        assertEquals(UserId("member-1"), captured.userId)
        assertEquals("무엇을 기억하고 있어?", captured.question)
    }

    @Test
    fun `different bearer tokens create different chat users`() = testApplication {
        val conversation = RecordingChat(ChatResult.AnswerReady("answer"))
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(
                mapOf(
                    HttpApiKeyConfig.hash(API_TOKEN) to UserId("member-1"),
                    HttpApiKeyConfig.hash(SECOND_API_TOKEN) to UserId("member-2"),
                ),
            ) { null }
            routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { chatRoutes(conversation) } }
        }

        postConversation(API_TOKEN)
        postConversation(SECOND_API_TOKEN)

        assertEquals(listOf(UserId("member-1"), UserId("member-2")), conversation.requests.map { it.userId })
    }

    @Test
    fun `episode conversation requires authentication`() = testApplication {
        application {
            configureTestRoutes(RecordingChat(ChatResult.AnswerReady("unused")))
        }

        assertEquals(
            HttpStatusCode.Unauthorized,
            client.post(ROUTE_EPISODE_CONVERSATION) {
                contentType(ContentType.Application.Json)
                setBody("""{"question":"질문"}""")
            }.status,
        )
    }

    @Test
    fun `failed conversation returns service unavailable`() = testApplication {
        application {
            configureTestRoutes(RecordingChat(ChatResult.Failed))
        }

        assertEquals(HttpStatusCode.ServiceUnavailable, postConversation(API_TOKEN).status)
    }

    @Test
    fun `blank question is rejected before conversation`() = testApplication {
        val conversation = RecordingChat(ChatResult.AnswerReady("unused"))
        application {
            configureTestRoutes(conversation)
        }

        val response = client.post(ROUTE_EPISODE_CONVERSATION) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody("""{"question":"  "}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertTrue(conversation.requests.isEmpty())
    }

    @Test
    fun `preparing the conversation answers what was said in the authenticated user's session`() = testApplication {
        val conversation = RecordingChat(
            ChatResult.AnswerReady("unused"),
            ChatSessionResult.Ready(listOf(ChatExchange("질문", "답"))),
        )
        application {
            configureTestRoutes(conversation)
        }

        val response = client.post(ROUTE_EPISODE_CONVERSATION_SESSION) { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(
            JsonSerializer.json.parseToJsonElement("""{"exchanges":[{"question":"질문","answer":"답"}]}"""),
            JsonSerializer.json.parseToJsonElement(response.bodyAsText()),
        )
        assertEquals(listOf(UserId("member-1")), conversation.preparedUsers)
    }

    @Test
    fun `a conversation that cannot be prepared returns service unavailable`() = testApplication {
        application {
            configureTestRoutes(RecordingChat(ChatResult.AnswerReady("unused"), ChatSessionResult.Unavailable))
        }

        val response = client.post(ROUTE_EPISODE_CONVERSATION_SESSION) { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
    }

    private fun io.ktor.server.application.Application.configureTestRoutes(
        chat: Chat,
    ) {
        install(ContentNegotiation) { json(JsonSerializer.json) }
        configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to UserId("member-1"))) { null }
        routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { chatRoutes(chat) } }
    }

    private suspend fun io.ktor.server.testing.ApplicationTestBuilder.postConversation(
        token: String,
    ) =
        client.post(ROUTE_EPISODE_CONVERSATION) {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody("""{"question":"질문"}""")
        }

    private class RecordingChat(
        private val result: ChatResult,
        private val sessionResult: ChatSessionResult = ChatSessionResult.Ready(emptyList()),
    ) : Chat {
        val requests = mutableListOf<ChatRequest>()
        val preparedUsers = mutableListOf<UserId>()

        override fun prepareSession(userId: UserId): ChatSessionResult {
            preparedUsers += userId
            return sessionResult
        }

        override fun answer(request: ChatRequest): ChatResult {
            requests += request
            return result
        }

    }


    private companion object {
        const val API_TOKEN = "test-token"
        const val SECOND_API_TOKEN = "second-test-token"
    }
}
