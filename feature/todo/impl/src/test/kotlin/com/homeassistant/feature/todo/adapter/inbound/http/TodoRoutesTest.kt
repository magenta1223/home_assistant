package com.homeassistant.feature.todo.adapter.inbound.http

import com.homeassistant.feature.todo.api.domain.Recurrence
import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoChange
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPlacement
import com.homeassistant.feature.todo.api.domain.TodoPriority
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.api.domain.startingOn
import com.homeassistant.feature.todo.api.port.inbound.NewTodoPlacement
import com.homeassistant.feature.todo.api.port.inbound.TodoChangedConcurrentlyException
import com.homeassistant.feature.todo.api.port.inbound.TodoDraft
import com.homeassistant.feature.todo.api.port.inbound.TodoNotFoundException
import com.homeassistant.feature.todo.api.port.inbound.TodoSearch
import com.homeassistant.feature.todo.api.port.inbound.Todos
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RecurrenceFrequency
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TodoRoutesTest {
    @Test
    fun `a top-level todo is created with who can see it`() = testApplication {
        val todos = RecordingTodos()
        configure(todos)

        val response = client.post(ROUTE_TODOS) {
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

        val response = client.post(ROUTE_TODOS) {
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

        val response = change(
            ifMatch = "\"$CURRENT_VERSION\"",
            """{"type":"assign","assigneeId":"seungmin"},{"type":"status","status":"DONE"},{"type":"clear-due"},""" +
                """{"type":"repeat","recurrence":{"type":"daily","interval":1}},{"type":"stop-repeating"},""" +
                """{"type":"access","access":{"visibility":"RESTRICTED","allowedUserIds":["operator"]}}""",
        )

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(
            listOf(
                TodoChange.Assign(UserId("seungmin")),
                TodoChange.ChangeStatus(TodoStatus.DONE),
                TodoChange.ClearDue,
                TodoChange.Repeat(Recurrence.OnSchedule(RecurrenceSchedule.Daily(interval = 1))),
                TodoChange.StopRepeating,
                TodoChange.ChangeAccess(AccessControl.restricted(listOf(OPERATOR))),
            ),
            todos.changes.single(),
        )
    }

    @Test
    fun `how a todo repeats is asked for and answered alike`() = testApplication {
        val todos = RecordingTodos()
        configure(todos)

        listOf(
            """{"type":"daily","interval":2}""" to Recurrence.OnSchedule(RecurrenceSchedule.Daily(2)),
            """{"type":"weekly","interval":1,"daysOfWeek":["MONDAY","SUNDAY"]}""" to
                Recurrence.OnSchedule(RecurrenceSchedule.Weekly(1, setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY))),
            """{"type":"monthly","interval":1,"dayOfMonth":31}""" to
                Recurrence.OnSchedule(RecurrenceSchedule.Monthly(1, dayOfMonth = 31)),
            """{"type":"yearly","interval":1,"month":2,"dayOfMonth":29}""" to
                Recurrence.OnSchedule(RecurrenceSchedule.Yearly(1, MonthDay.of(2, 29))),
            """{"type":"after-completion","frequency":"MONTHLY","interval":3}""" to
                Recurrence.AfterCompletion(RecurrenceFrequency.MONTHLY, 3),
        ).forEach { (message, recurrence) ->
            val body = client.post(ROUTE_TODOS) {
                bearerAuth(API_TOKEN)
                contentType(ContentType.Application.Json)
                setBody(
                    """{"title":"분리수거","access":{"visibility":"HOUSEHOLD"},"due":"2026-12-31","recurrence":$message}""",
                )
            }.bodyAsText()

            assertEquals(recurrence, todos.drafts.last().recurrence)
            val todo = JsonSerializer.json.parseToJsonElement(body).jsonObject
            assertEquals(JsonSerializer.json.parseToJsonElement(message), todo["recurrence"])
        }
    }

    @Test
    fun `a change decided on an older version fails its precondition`() = testApplication {
        configure(RecordingTodos())

        val response = change("\"${CURRENT_VERSION - 1}\"", """{"type":"clear-due"}""")

        assertEquals(HttpStatusCode.PreconditionFailed, response.status)
    }

    @Test
    fun `a change that names no version is refused`() = testApplication {
        val todos = RecordingTodos()
        configure(todos)

        assertEquals(428, change(ifMatch = null, """{"type":"clear-due"}""").status.value)
        assertTrue(todos.changes.isEmpty())
    }

    @Test
    fun `a change whose If-Match is not a version is a bad request`() = testApplication {
        val todos = RecordingTodos()
        configure(todos)

        assertEquals(HttpStatusCode.BadRequest, change(ifMatch = "*", """{"type":"clear-due"}""").status)
        assertTrue(todos.changes.isEmpty())
    }

    @Test
    fun `a todo comes with the version its changes must name`() = testApplication {
        configure(RecordingTodos())

        val body = client.get("/api/todos/todo-1") { bearerAuth(API_TOKEN) }.bodyAsText()

        val todo = JsonSerializer.json.parseToJsonElement(body).jsonObject.getValue("todos").jsonArray.single()
        assertEquals(CURRENT_VERSION, todo.jsonObject.getValue("version").jsonPrimitive.long)
    }

    @Test
    fun `a todo comes with how many of its subtasks are done`() = testApplication {
        configure(RecordingTodos())

        val body = client.get(ROUTE_TODOS) { bearerAuth(API_TOKEN) }.bodyAsText()

        val todo = JsonSerializer.json.parseToJsonElement(body).jsonObject.getValue("todos").jsonArray.single()
        assertEquals(JsonSerializer.json.parseToJsonElement("""{"done":1,"total":2}"""), todo.jsonObject["subtasks"])
    }

    @Test
    fun `a subtask comes with the title of its parent`() = testApplication {
        configure(RecordingTodos())

        val body = client.get("/api/todos/${SUBTASK.value}") { bearerAuth(API_TOKEN) }.bodyAsText()

        val todo = JsonSerializer.json.parseToJsonElement(body).jsonObject.getValue("todos").jsonArray.single()
        assertEquals("이사", todo.jsonObject.getValue("parentTitle").jsonPrimitive.content)
    }

    @Test
    fun `the list is searched by status and the caller as assignee`() = testApplication {
        val todos = RecordingTodos()
        configure(todos)

        val response = client.get("${ROUTE_TODOS}?status=TODO,IN_PROGRESS&assignee=me") { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(
            TodoSearch(statuses = setOf(TodoStatus.TODO, TodoStatus.IN_PROGRESS), assignee = OPERATOR),
            todos.searches.single(),
        )
    }

    @Test
    fun `the list can be narrowed to the todos due from one day to another`() = testApplication {
        val todos = RecordingTodos()
        configure(todos)

        client.get("${ROUTE_TODOS}?dueFrom=2026-12-28&due=2027-01-31") { bearerAuth(API_TOKEN) }

        assertEquals(
            TodoSearch(dueOnOrAfter = LocalDate.of(2026, 12, 28), dueOnOrBefore = LocalDate.of(2027, 1, 31)),
            todos.searches.single(),
        )
    }

    @Test
    fun `the list can leave out subtasks`() = testApplication {
        val todos = RecordingTodos()
        configure(todos)

        client.get("${ROUTE_TODOS}?status=TODO&top=true") { bearerAuth(API_TOKEN) }

        assertEquals(TodoSearch(statuses = setOf(TodoStatus.TODO), topLevelOnly = true), todos.searches.single())
    }

    @Test
    fun `a todo the caller cannot see is not found`() = testApplication {
        configure(RecordingTodos())

        assertEquals(HttpStatusCode.NotFound, client.get("/api/todos/hidden") { bearerAuth(API_TOKEN) }.status)
    }

    @Test
    fun `a todo tells who is responsible for it and whether the caller may nudge them`() = testApplication {
        configure(RecordingTodos())

        val answers = listOf("todo-1", SUBTASK.value).map { id ->
            val body = client.get("/api/todos/$id") { bearerAuth(API_TOKEN) }.bodyAsText()
            val todos = JsonSerializer.json.parseToJsonElement(body).jsonObject.getValue("todos").jsonArray
            val todo = todos.single().jsonObject
            todo.getValue("responsibleId").jsonPrimitive.content to todo.getValue("nudgeable").jsonPrimitive.boolean
        }

        assertEquals(listOf(OPERATOR.value to false, "seungmin" to true), answers)
    }

    /** Asks for [changes], comma-separated, to the todo `todo-1`, sending [ifMatch] as `If-Match` when it is given. */
    private suspend fun ApplicationTestBuilder.change(ifMatch: String?, changes: String): HttpResponse =
        client.patch("/api/todos/todo-1") {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            ifMatch?.let { header(HttpHeaders.IfMatch, it) }
            setBody("""{"changes":[$changes]}""")
        }

    private fun ApplicationTestBuilder.configure(todos: Todos) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR)) { null }
            routing { authenticate(*HTTP_AUTHENTICATION_NAMES) { todoRoutes(todos) } }
        }
    }

    /**
     * Keeps what it was asked; every todo is of [CURRENT_VERSION] with one of two subtasks done, only [SUBTASK] has a
     * parent and an assignee, and only the todo `hidden` cannot be seen.
     */
    private class RecordingTodos : Todos {
        val drafts = mutableListOf<TodoDraft>()
        val changes = mutableListOf<List<TodoChange>>()
        val searches = mutableListOf<TodoSearch>()

        override fun create(requester: UserId, draft: TodoDraft): Todo {
            drafts += draft
            return todo(TodoId("todo-1")).copy(
                due = draft.due,
                occurrence = draft.recurrence?.startingOn(draft.due),
            )
        }

        override fun find(requester: UserId, search: TodoSearch): List<Todo> {
            searches += search
            return listOf(todo(TodoId("todo-1")))
        }

        override fun findWithSubtasks(requester: UserId, id: TodoId): List<Todo> =
            if (id == HIDDEN) throw TodoNotFoundException(id) else listOf(todo(id))

        override fun findSubtaskProgress(requester: UserId, ids: Set<TodoId>): Map<TodoId, SubtaskProgress> =
            ids.associateWith { SubtaskProgress(done = 1, total = 2) }

        override fun findTitles(requester: UserId, ids: Set<TodoId>): Map<TodoId, String> = ids.associateWith { "이사" }

        override fun update(requester: UserId, id: TodoId, expectedVersion: Long, changes: List<TodoChange>): Todo {
            if (expectedVersion != CURRENT_VERSION) throw TodoChangedConcurrentlyException(id)
            this.changes += changes
            return todo(id)
        }

        override fun delete(requester: UserId, id: TodoId) = error("unused")

        override fun findAssignableMembers(requester: UserId) = error("unused")

        private fun todo(id: TodoId) = Todo(
            id = id,
            household = HouseholdId("home"),
            placement = if (id == SUBTASK) {
                TodoPlacement.Subtask(parent = TodoId("todo-1"), root = TodoId("todo-1"))
            } else {
                TodoPlacement.TopLevel(AccessControl.HOUSEHOLD)
            },
            title = "분리수거",
            description = "",
            status = TodoStatus.TODO,
            priority = TodoPriority.NONE,
            due = null,
            assignee = if (id == SUBTASK) UserId("seungmin") else null,
            createdBy = OPERATOR,
            createdAt = Instant.parse("2026-12-07T00:00:00Z"),
            completedAt = null,
            version = CURRENT_VERSION,
        )
    }

    private companion object {
        const val API_TOKEN = "test-token"
        const val CURRENT_VERSION = 3L
        val OPERATOR = UserId("operator")
        val SUBTASK = TodoId("todo-2")
        val HIDDEN = TodoId("hidden")
    }
}
