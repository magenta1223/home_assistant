package com.homeassistant.feature.todo.adapter.inbound.mcp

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
import com.homeassistant.feature.todo.api.port.inbound.TodoDraft
import com.homeassistant.feature.todo.api.port.inbound.TodoSearch
import com.homeassistant.feature.todo.api.port.inbound.Todos
import com.homeassistant.platform.llm.mcp.callTool
import com.homeassistant.platform.llm.mcp.isToolError
import com.homeassistant.platform.llm.mcp.serveContextTools
import com.homeassistant.platform.llm.mcp.text
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RecurrenceFrequency
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import io.ktor.server.testing.testApplication
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TodoMcpToolsTest {
    @Test
    fun `find_todos finds the owner's open todos assigned to them and names the assignee`() = testApplication {
        val todos = RecordingTodos()
        application { serveContextTools(OWNER, TodoMcpTools(todos)) }

        val result = callTool("find_todos", """{"assignee":"me","due_by":"2026-12-13"}""")

        assertEquals(
            listOf(TodoSearch(setOf(TodoStatus.TODO, TodoStatus.IN_PROGRESS), OWNER, LocalDate.of(2026, 12, 13))),
            todos.searches,
        )
        assertEquals(
            """
            1 todos found.
            - todo-1 | 분리수거 | TODO | NONE | due 2026-12-09 | does not repeat | 동훈 | top-level | version 1
            """.trimIndent(),
            result.text(),
        )
    }
    @Test
    fun `create_todo shares a top-level todo with the members it names`() = testApplication {
        val todos = RecordingTodos()
        application { serveContextTools(OWNER, TodoMcpTools(todos)) }

        callTool("create_todo", """{"title":"선물 준비","visibility":"동훈, 승민","assignee":"승민"}""")

        assertEquals(
            TodoDraft(
                title = "선물 준비",
                placement = NewTodoPlacement.TopLevel(AccessControl.restricted(listOf(OWNER, PARTNER))),
                assignee = PARTNER,
            ),
            todos.drafts.single(),
        )
    }
    @Test
    fun `create_todo without visibility asks the agent to ask the user`() = testApplication {
        val todos = RecordingTodos()
        application { serveContextTools(OWNER, TodoMcpTools(todos)) }

        val result = callTool("create_todo", """{"title":"분리수거"}""")

        assertEquals(true, result.isToolError())
        assertTrue(result.text().contains("ask the user"))
        assertTrue(todos.drafts.isEmpty())
    }
    @Test
    fun `update_todo makes the asked changes to the version it names`() = testApplication {
        val todos = RecordingTodos()
        application { serveContextTools(OWNER, TodoMcpTools(todos)) }

        callTool("update_todo", """{"id":"todo-1","version":"1","status":"done","assignee":"none"}""")

        assertEquals(listOf(listOf(TodoChange.ChangeStatus(TodoStatus.DONE), TodoChange.Unassign)), todos.changes)
        assertEquals(listOf(1L), todos.expectedVersions)
    }

    @Test
    fun `create_todo reads a rule on each basis and answers with it`() = testApplication {
        val todos = RecordingTodos()
        application { serveContextTools(OWNER, TodoMcpTools(todos)) }
        listOf(
            Triple("FREQ=DAILY;INTERVAL=2", "schedule", Recurrence.OnSchedule(RecurrenceSchedule.Daily(2))),
            Triple(
                "FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TH",
                "schedule",
                Recurrence.OnSchedule(RecurrenceSchedule.Weekly(1, setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))),
            ),
            Triple(
                "FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=31",
                "schedule",
                Recurrence.OnSchedule(RecurrenceSchedule.Monthly(1, dayOfMonth = 31)),
            ),
            Triple(
                "FREQ=YEARLY;INTERVAL=1;BYMONTH=2;BYMONTHDAY=29",
                "schedule",
                Recurrence.OnSchedule(RecurrenceSchedule.Yearly(1, MonthDay.of(2, 29))),
            ),
            Triple(
                "FREQ=MONTHLY;INTERVAL=3",
                "completion",
                Recurrence.AfterCompletion(RecurrenceFrequency.MONTHLY, interval = 3),
            ),
        ).forEach { (rule, basis, recurrence) ->
            val result = callTool(
                "create_todo",
                """{"title":"분리수거","visibility":"household","due":"2026-12-10","repeat":"$rule",""" +
                    """"repeat_basis":"$basis"}""",
            )

            assertEquals(recurrence, todos.drafts.last().recurrence)
            assertTrue(result.text().contains("repeats $rule"))
        }
    }

    @Test
    fun `a rule that lacks a part, or has one not taken, is refused`() = testApplication {
        val todos = RecordingTodos()
        application { serveContextTools(OWNER, TodoMcpTools(todos)) }

        listOf(
            "매주 월요일",
            "FREQ=WEEKLY",
            "FREQ=DAILY;COUNT=3",
            "FREQ=DAILY;FREQ=WEEKLY;BYDAY=MO",
            "FREQ=MONTHLY;BYDAY=2TU",
            "FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=30",
        ).forEach { rule ->
            val result = callTool("update_todo", """{"id":"todo-1","version":"1","repeat":"$rule"}""")

            assertEquals(true, result.isToolError())
        }
        assertTrue(todos.changes.isEmpty())
    }

    @Test
    fun `update_todo ends the repeating`() = testApplication {
        val todos = RecordingTodos()
        application { serveContextTools(OWNER, TodoMcpTools(todos)) }

        callTool("update_todo", """{"id":"todo-1","version":"1","repeat":"none"}""")

        assertEquals(listOf(listOf<TodoChange>(TodoChange.StopRepeating)), todos.changes)
    }

    /** Keeps what it was asked and finds one todo assigned to the owner. */
    private class RecordingTodos : Todos {
        val drafts = mutableListOf<TodoDraft>()
        val searches = mutableListOf<TodoSearch>()
        val changes = mutableListOf<List<TodoChange>>()
        val expectedVersions = mutableListOf<Long>()

        override fun create(requester: UserId, draft: TodoDraft): Todo {
            drafts += draft
            return ASSIGNED_TODO.copy(due = draft.due, occurrence = draft.recurrence?.startingOn(draft.due))
        }

        override fun find(requester: UserId, search: TodoSearch): List<Todo> {
            searches += search
            return listOf(ASSIGNED_TODO)
        }

        override fun findWithSubtasks(requester: UserId, id: TodoId): List<Todo> = error("unused")

        override fun findSubtaskProgress(requester: UserId, ids: Set<TodoId>): Map<TodoId, SubtaskProgress> =
            error("unused")

        override fun findTitles(requester: UserId, ids: Set<TodoId>): Map<TodoId, String> = error("unused")

        override fun update(requester: UserId, id: TodoId, expectedVersion: Long, changes: List<TodoChange>): Todo {
            expectedVersions += expectedVersion
            this.changes += changes
            return ASSIGNED_TODO
        }

        override fun delete(requester: UserId, id: TodoId) = error("unused")

        override fun findAssignableMembers(requester: UserId): List<RegisteredUser> = MEMBERS
    }


    private companion object {
        val OWNER = UserId("member-1")
        val PARTNER = UserId("member-2")
        val MEMBERS = listOf(
            RegisteredUser(OWNER, "동훈"),
            RegisteredUser(PARTNER, "승민"),
        )
        val ASSIGNED_TODO = Todo(
            id = TodoId("todo-1"),
            household = HouseholdId("home"),
            placement = TodoPlacement.TopLevel(AccessControl.HOUSEHOLD),
            title = "분리수거",
            description = "",
            status = TodoStatus.TODO,
            priority = TodoPriority.NONE,
            due = LocalDate.of(2026, 12, 9),
            assignee = OWNER,
            createdBy = OWNER,
            createdAt = Instant.parse("2026-12-07T00:00:00Z"),
            completedAt = null,
            version = 1,
        )
    }
}
