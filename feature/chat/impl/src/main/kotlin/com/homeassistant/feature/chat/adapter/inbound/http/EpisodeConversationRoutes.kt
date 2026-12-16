package com.homeassistant.feature.chat.adapter.inbound.http

import com.homeassistant.feature.chat.api.port.inbound.Chat
import com.homeassistant.feature.chat.api.port.inbound.ChatRequest
import com.homeassistant.feature.chat.api.port.inbound.ChatResult
import com.homeassistant.platform.web.authenticatedUserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val ROUTE_EPISODE_CONVERSATION = "/api/episode/conversation"

/**
 * Answers the authenticated user's question with [episodeChat]. An empty or overlong question is rejected with 400,
 * and a chat that cannot answer is reported with 503.
 */
fun Route.chatRoutes(
    episodeChat: Chat,
) {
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
            ChatResult.Failed -> call.respond(
                HttpStatusCode.ServiceUnavailable,
                mapOf("error" to "episode conversation unavailable"),
            )
        }
    }
}

@Serializable
internal data class HttpChatRequest(
    val question: String,
)

@Serializable
internal data class HttpChatResponse(
    val answer: String,
)

private const val MAX_QUESTION_LENGTH = 10_000
