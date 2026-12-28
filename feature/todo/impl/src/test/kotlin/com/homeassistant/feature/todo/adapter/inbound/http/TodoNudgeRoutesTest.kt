package com.homeassistant.feature.todo.adapter.inbound.http

import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.port.inbound.TodoNotFoundException
import com.homeassistant.feature.todo.port.inbound.NudgeUnreachableException
import com.homeassistant.feature.todo.port.inbound.NudgedTooSoonException
import com.homeassistant.feature.todo.port.inbound.TodoNotNudgeableException
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class TodoNudgeRoutesTest {
    @Test
    fun `the caller's nudge of the todo is answered with no body`() {
        val nudges = mutableListOf<Pair<UserId, TodoId>>()

        assertEquals(HttpStatusCode.NoContent, statusOfNudge { requester, id -> nudges += requester to id })
        assertEquals(listOf(OPERATOR to TODO), nudges)
    }

    @Test
    fun `each reason a nudge is refused for has its own status`() {
        listOf(
            TodoNotFoundException(TODO) to HttpStatusCode.NotFound,
            TodoNotNudgeableException(TODO) to HttpStatusCode.Conflict,
            NudgeUnreachableException(TODO) to HttpStatusCode.UnprocessableEntity,
            NudgedTooSoonException(TODO) to HttpStatusCode.TooManyRequests,
        ).forEach { (refusal, status) -> assertEquals(status, statusOfNudge { _, _ -> throw refusal }) }
    }

    private fun statusOfNudge(nudge: (UserId, TodoId) -> Unit): HttpStatusCode {
        lateinit var status: HttpStatusCode
        testApplication {
            application {
                install(ContentNegotiation) { json(JsonSerializer.json) }
                configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR)) { null }
                routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { todoNudgeRoutes(nudge) } }
            }
            status = client.post("/api/todos/${TODO.value}/nudges") { bearerAuth(API_TOKEN) }.status
        }
        return status
    }

    private companion object {
        const val API_TOKEN = "test-token"
        val OPERATOR = UserId("operator")
        val TODO = TodoId("todo-1")
    }
}
