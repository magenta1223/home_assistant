package com.homeassistant.feature.todo.adapter.inbound.http

import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.port.inbound.TodoNotFoundException
import com.homeassistant.feature.todo.port.inbound.NudgeTodo
import com.homeassistant.feature.todo.port.inbound.NudgeUnreachableException
import com.homeassistant.feature.todo.port.inbound.NudgedTooSoonException
import com.homeassistant.feature.todo.port.inbound.TodoNotNudgeableException
import com.homeassistant.platform.web.authenticatedUserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.util.getOrFail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val ROUTE_TODO_NUDGES = "/api/todos/{todoId}/nudges"

/**
 * Lets the authenticated user nudge whoever is responsible for a todo. It is answered with 409 when the todo is closed,
 * the user's own to do, or hidden from whoever is responsible, with 422 when whoever is responsible receives no
 * notifications, and with 429 when the todo was nudged a moment ago.
 */
fun Route.todoNudgeRoutes(nudgeTodo: NudgeTodo) {
    post(ROUTE_TODO_NUDGES) {
        val userId = call.authenticatedUserId()
        val todoId = TodoId(call.parameters.getOrFail("todoId"))
        call.answeringNudgeRefusals {
            withContext(Dispatchers.IO) { nudgeTodo.nudge(userId, todoId) }
            call.respond(HttpStatusCode.NoContent)
        }
    }
}

/** Runs [handle], answering each reason a nudge is refused for with its own status. */
private suspend fun ApplicationCall.answeringNudgeRefusals(handle: suspend () -> Unit) {
    try {
        handle()
    } catch (error: TodoNotFoundException) {
        respond(HttpStatusCode.NotFound, mapOf("error" to error.message))
    } catch (error: TodoNotNudgeableException) {
        respond(HttpStatusCode.Conflict, mapOf("error" to error.message))
    } catch (error: NudgeUnreachableException) {
        respond(HttpStatusCode.UnprocessableEntity, mapOf("error" to error.message))
    } catch (error: NudgedTooSoonException) {
        respond(HttpStatusCode.TooManyRequests, mapOf("error" to error.message))
    }
}
