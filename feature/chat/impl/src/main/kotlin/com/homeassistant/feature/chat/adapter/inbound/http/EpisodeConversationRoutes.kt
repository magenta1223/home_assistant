package com.homeassistant.feature.chat.adapter.inbound.http

import com.homeassistant.feature.chat.api.port.inbound.Chat
import com.homeassistant.feature.chat.api.port.inbound.ChatRequest
import com.homeassistant.feature.chat.api.port.inbound.ChatResult
import com.homeassistant.feature.chat.api.port.inbound.ChatSessionResult
import com.homeassistant.platform.web.authenticatedUserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val ROUTE_EPISODE_CONVERSATION = "/api/episode/conversation"
internal const val ROUTE_EPISODE_CONVERSATION_SESSION = "/api/episode/conversation/session"

/**
 * Answers the authenticated user's question with [episodeChat]. An empty or overlong question is rejected with 400,
 * and a chat that cannot answer is reported with 503. [ROUTE_EPISODE_CONVERSATION_SESSION] readies the user's
 * conversation before the first question and answers with what was said in it, or 503 when it cannot be started.
 */
fun Route.chatRoutes(
    episodeChat: Chat,
) {
    post(ROUTE_EPISODE_CONVERSATION_SESSION) {
        val userId = call.authenticatedUserId()
        when (val session = withContext(Dispatchers.IO) { episodeChat.prepareSession(userId) }) {
            is ChatSessionResult.Ready -> call.respond(
                HttpStatusCode.OK,
                HttpChatSessionResponse(session.exchanges.map { HttpChatExchange(it.question, it.answer) }),
            )
            ChatSessionResult.Unavailable -> call.respondConversationUnavailable()
        }
    }

    post(ROUTE_EPISODE_CONVERSATION) {
        val userId = call.authenticatedUserId()
        val request = try {
            call.receive<HttpChatRequest>()
        } catch (_: Exception) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid request"))
            return@post
        }
        val question = request.question.trim()
        if (question.isEmpty() || question.length > MAX_QUESTION_LENGTH) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "question is required"))
            return@post
        }

        val result = withContext(Dispatchers.IO) {
            episodeChat.answer(
                ChatRequest(
                    userId = userId,
                    question = question,
                ),
            )
        }
        when (result) {
            is ChatResult.AnswerReady -> call.respond(
                HttpStatusCode.OK,
                HttpChatResponse(answer = result.answer),
            )
            ChatResult.Failed -> call.respondConversationUnavailable()
        }
    }
}

/** Answers 503: the conversation cannot be started or answer now. */
private suspend fun ApplicationCall.respondConversationUnavailable() =
    respond(HttpStatusCode.ServiceUnavailable, mapOf("error" to "episode conversation unavailable"))

@Serializable
internal data class HttpChatRequest(
    val question: String,
)

@Serializable
internal data class HttpChatResponse(
    val answer: String,
)

@Serializable
internal data class HttpChatSessionResponse(
    val exchanges: List<HttpChatExchange>,
)

@Serializable
internal data class HttpChatExchange(
    val question: String,
    val answer: String,
)

private const val MAX_QUESTION_LENGTH = 10_000
