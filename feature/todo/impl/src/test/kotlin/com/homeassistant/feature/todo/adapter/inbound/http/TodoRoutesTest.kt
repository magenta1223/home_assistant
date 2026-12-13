package com.homeassistant.feature.todo.adapter.inbound.http

import com.homeassistant.feature.todo.adapter.inbound.todoRoutes
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoChange
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPlacement
import com.homeassistant.feature.todo.api.domain.TodoPriority
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.api.port.inbound.NewTodoPlacement
import com.homeassistant.feature.todo.api.port.inbound.TodoDraft
import com.homeassistant.feature.todo.api.port.inbound.TodoNotFoundException
import com.homeassistant.feature.todo.api.port.inbound.TodoSearch
import com.homeassistant.feature.todo.api.port.inbound.Todos
import com.homeassistant.platform.config.AppConfig
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.patch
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
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.jsonObject
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TodoRoutesTest {
    @Test
    fun `a top-level todo is created with who can see it`() = testApplication {
        val todos = RecordingTodos()
        configure(todos)

        val response = client.post(AppConfig.ROUTE_TODOS) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody("""{"title":"분리수거","access":{"visibility":"HOUSEHOLD"},"priority":"HIGH","due":"2026-12-09"}""")
        }

        assertEquals(HttpStatusCode.Created, response.status)
        assertEquals(
            TodoDraft(
                title = "분리수거",
                placement = NewTodoPlacement.TopLevel(AccessControl.HOUSEHOLD),
                priority = TodoPriority.HIGH,
                due = LocalDate.of(2026, 12, 9),
            ),
            todos.drafts.single(),
        )
        assertEquals(
            JsonSerializer.json.parseToJsonElement("""{"visibility":"HOUSEHOLD","allowedUserIds":[]}"""),
            JsonSerializer.json.parseToJsonElement(response.bodyAsText()).jsonObject["access"],
        )
    }

    @Test
    fun `a todo with neither access nor a parent is a bad request`() = testApplication {
        val todos = RecordingTodos()
        configure(todos)

        val response = client.post(AppConfig.ROUTE_TODOS) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody("""{"title":"분리수거"}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertTrue(todos.drafts.isEmpty())
    }

    @Test
    fun `changes are passed in order`() = testApplication {
        val todos = RecordingTodos()
        configure(todos)

        val response = client.patch("/api/todos/todo-1") {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody("""{"changes":[{"type":"assign","assigneeId":"seungmin"},{"type":"status","status":"DONE"},{"type":"clear-due"}]}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(
            listOf(TodoChange.Assign(UserId("seungmin")), TodoChange.ChangeStatus(TodoStatus.DONE), TodoChange.ClearDue),
            todos.changes.single(),
        )
    }

    @Test
    fun `the list is searched by status and the caller as assignee`() = testApplication {
        val todos = RecordingTodos()
        configure(todos)

        val response = client.get("${AppConfig.ROUTE_TODOS}?status=TODO,IN_PROGRESS&assignee=me") { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(
            TodoSearch(statuses = setOf(TodoStatus.TODO, TodoStatus.IN_PROGRESS), assignee = OPERATOR),
            todos.searches.single(),
        )
    }

    @Test
    fun `a todo the caller cannot see is not found`() = testApplication {
        configure(RecordingTodos())

        assertEquals(HttpStatusCode.NotFound, client.get("/api/todos/hidden") { bearerAuth(API_TOKEN) }.status)
    }

    private fun ApplicationTestBuilder.configure(todos: Todos) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR)) { null }
            routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { todoRoutes(todos) } }
        }
    }

    /** Keeps what it was asked; only the todo `hidden` cannot be seen. */
    private class RecordingTodos : Todos {
        val drafts = mutableListOf<TodoDraft>()
        val changes = mutableListOf<List<TodoChange>>()
        val searches = mutableListOf<TodoSearch>()

        override fun create(requester: UserId, draft: TodoDraft): Todo {
            drafts += draft
            return todo(TodoId("todo-1"))
        }

        override fun find(requester: UserId, search: TodoSearch): List<Todo> {
            searches += search
            return listOf(todo(TodoId("todo-1")))
        }

        override fun findWithSubtasks(requester: UserId, id: TodoId): List<Todo> =
            if (id == HIDDEN) throw TodoNotFoundException(id) else listOf(todo(id))

        override fun update(requester: UserId, id: TodoId, changes: List<TodoChange>): Todo {
            this.changes += changes
            return todo(id)
        }

        override fun changeAccess(requester: UserId, id: TodoId, access: AccessControl): Todo = error("unused")

        override fun delete(requester: UserId, id: TodoId) = error("unused")

        override fun findAssignableMembers(requester: UserId) = error("unused")

        private fun todo(id: TodoId) = Todo(
            id = id,
            household = HouseholdId("home"),
            placement = TodoPlacement.TopLevel(AccessControl.HOUSEHOLD),
            title = "분리수거",
            description = "",
            status = TodoStatus.TODO,
            priority = TodoPriority.NONE,
            due = null,
            assignee = null,
            createdBy = OPERATOR,
            createdAt = Instant.parse("2026-12-07T00:00:00Z"),
            completedAt = null,
            version = 1,
        )
    }

    private companion object {
        const val API_TOKEN = "test-token"
        val OPERATOR = UserId("operator")
        val HIDDEN = TodoId("hidden")
    }
}
