package com.homeassistant.feature.todo.adapter.outbound.persistence

import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPlacement
import com.homeassistant.feature.todo.api.domain.TodoPriority
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.domain.Viewer
import com.homeassistant.feature.todo.port.outbound.TodoChangeConflict
import com.homeassistant.feature.todo.port.outbound.TodoCriteria
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.port.inbound.EnqueueNotifications
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TodoRepositoryTest {
    @Test
    fun `a todo shared with the household is found by its members only`() = withTodos { todos ->
        val saved = todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD), emptyList())

        assertEquals(1, saved.version)
        assertEquals(saved, todos.findVisible(saved.id, viewerOf(SEUNGMIN)))
        assertNull(todos.findVisible(saved.id, viewerOf(GUEST)))
    }

    @Test
    fun `a restricted todo and its subtasks are found only by the members it names`() = withTodos { todos ->
        val top = todos.save(topLevel("todo-1", AccessControl.restricted(listOf(DONGHOON))), emptyList())
        val subtask = todos.save(subtask("todo-2", parent = top.id, root = top.id), emptyList())

        assertEquals(listOf(top, subtask), todos.findVisibleSubtree(top.id, viewerOf(DONGHOON)))
        assertTrue(todos.findVisibleSubtree(top.id, viewerOf(SEUNGMIN)).isEmpty())
        assertNull(todos.findVisible(subtask.id, viewerOf(SEUNGMIN)))
    }

    @Test
    fun `a subtree holds every level under the todo and nothing beside it`() = withTodos { todos ->
        val top = todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD), emptyList())
        val middle = todos.save(subtask("todo-2", parent = top.id, root = top.id), emptyList())
        val bottom = todos.save(subtask("todo-3", parent = middle.id, root = top.id), emptyList())
        todos.save(subtask("todo-4", parent = top.id, root = top.id), emptyList())

        assertEquals(listOf(middle, bottom), todos.findVisibleSubtree(middle.id, viewerOf(SEUNGMIN)))
    }

    @Test
    fun `a subtree lists subtasks in the order they were added`() = withTodos { todos ->
        val top = todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD), emptyList())
        val added = listOf("todo-3", "todo-2").mapIndexed { index, id ->
            val subtask = subtask(id, parent = top.id, root = top.id)
            todos.save(subtask.copy(createdAt = CREATED.plusSeconds(index + 1L)), emptyList())
        }

        assertEquals(listOf(top) + added, todos.findVisibleSubtree(top.id, viewerOf(DONGHOON)))
    }

    @Test
    fun `progress counts the direct subtasks that are not canceled`() = withTodos { todos ->
        val top = todos.save(topLevel("todo-1", AccessControl.restricted(listOf(DONGHOON))), emptyList())
        val open = todos.save(subtask("todo-2", parent = top.id, root = top.id), emptyList())
        todos.save(done(subtask("todo-3", parent = top.id, root = top.id)), emptyList())
        todos.save(subtask("todo-4", parent = top.id, root = top.id).copy(status = TodoStatus.CANCELED), emptyList())
        val nested = todos.save(done(subtask("todo-5", parent = open.id, root = top.id)), emptyList())

        val ids = setOf(top.id, open.id, nested.id)
        assertEquals(
            mapOf(top.id to SubtaskProgress(done = 1, total = 2), open.id to SubtaskProgress(done = 1, total = 1)),
            todos.findVisibleSubtaskProgress(ids, viewerOf(DONGHOON)),
        )
        assertTrue(todos.findVisibleSubtaskProgress(ids, viewerOf(SEUNGMIN)).isEmpty())
    }

    @Test
    fun `titles are found only by the members who can see the todos`() = withTodos { todos ->
        val shared = todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD).copy(title = "이사"), emptyList())
        val hidden = todos.save(topLevel("todo-2", AccessControl.restricted(listOf(DONGHOON))), emptyList())

        assertEquals(
            mapOf(shared.id to "이사"),
            todos.findVisibleTitles(setOf(shared.id, hidden.id), viewerOf(SEUNGMIN)),
        )
    }

    @Test
    fun `todos are matched by status, assignee, due day and title, the soonest due first`() = withTodos { todos ->
        val later = todos.save(
            topLevel("todo-1", AccessControl.HOUSEHOLD).copy(title = "장보기", due = LocalDate.of(2026, 12, 9), assignee = SEUNGMIN),
            emptyList(),
        )
        val sooner = todos.save(
            topLevel("todo-2", AccessControl.HOUSEHOLD).copy(title = "장보기 목록", due = LocalDate.of(2026, 12, 8), assignee = SEUNGMIN),
            emptyList(),
        )
        todos.save(topLevel("todo-3", AccessControl.HOUSEHOLD).copy(title = "장보기 100%", assignee = DONGHOON), emptyList())

        assertEquals(
            listOf(sooner, later),
            todos.findVisibleMatching(
                TodoCriteria(
                    viewer = viewerOf(DONGHOON),
                    statuses = setOf(TodoStatus.TODO),
                    assignee = SEUNGMIN,
                    dueOnOrBefore = LocalDate.of(2026, 12, 9),
                    titleContains = "장보기",
                ),
            ),
        )
        assertTrue(
            todos.findVisibleMatching(TodoCriteria(viewerOf(DONGHOON), setOf(TodoStatus.TODO), titleContains = "_")).isEmpty(),
        )
    }

    @Test
    fun `subtasks are left out when only top-level todos are asked for`() = withTodos { todos ->
        val top = todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD), emptyList())
        todos.save(subtask("todo-2", parent = top.id, root = top.id), emptyList())

        val topLevelTodos = TodoCriteria(viewerOf(DONGHOON), setOf(TodoStatus.TODO), topLevelOnly = true)

        assertEquals(listOf(top), todos.findVisibleMatching(topLevelTodos))
    }

    @Test
    fun `saving a todo read before someone else saved it is refused`() = withTodos { todos ->
        val read = todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD), emptyList())
        todos.save(read.copy(title = "먼저 고침"), emptyList())

        assertFailsWith<TodoChangeConflict> { todos.save(read.copy(title = "나중에 고침"), emptyList()) }
        assertEquals("먼저 고침", todos.findVisible(read.id, viewerOf(DONGHOON))?.title)
    }

    @Test
    fun `narrowing who can see a todo is stored`() = withTodos { todos ->
        val saved = todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD), emptyList())

        todos.save(
            saved.copy(placement = TodoPlacement.TopLevel(AccessControl.restricted(listOf(DONGHOON)))),
            emptyList(),
        )

        assertNull(todos.findVisible(saved.id, viewerOf(SEUNGMIN)))
    }

    @Test
    fun `deleting a todo deletes its subtree only`() = withTodos { todos ->
        val top = todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD), emptyList())
        val middle = todos.save(subtask("todo-2", parent = top.id, root = top.id), emptyList())
        todos.save(subtask("todo-3", parent = middle.id, root = top.id), emptyList())

        todos.deleteSubtree(middle.id)

        assertEquals(listOf(top), todos.findVisibleSubtree(top.id, viewerOf(DONGHOON)))
    }

    @Test
    fun `notifications are enqueued with the todo, and a due day is reminded of once`() = withDatabase { db ->
        val notifications = RecordingNotifications()
        val todos = TodoRepositoryImpl(db, notifications)
        val due = LocalDate.of(2026, 12, 9)
        val todo = todos.save(
            topLevel("todo-1", AccessControl.HOUSEHOLD).copy(due = due),
            listOf(Notification(SEUNGMIN, "할 일이 맡겨졌어요", "분리수거", "/todo?id=todo-1")),
        )

        assertEquals(listOf(todo), todos.findDueUnreminded(due))
        todos.saveDueReminder(todo.id, due, Notification(DONGHOON, "오늘 마감인 할 일", "분리수거", "/todo?id=todo-1"))

        assertTrue(todos.findDueUnreminded(due).isEmpty())
        assertEquals(listOf(SEUNGMIN, DONGHOON), notifications.enqueued.map { it.recipient })
    }

    private fun topLevel(id: String, access: AccessControl) = Todo(
        id = TodoId(id),
        household = HOME,
        placement = TodoPlacement.TopLevel(access),
        title = "분리수거",
        description = "",
        status = TodoStatus.TODO,
        priority = TodoPriority.NONE,
        due = null,
        assignee = null,
        createdBy = DONGHOON,
        createdAt = CREATED,
        completedAt = null,
        version = 0,
    )

    private fun subtask(id: String, parent: TodoId, root: TodoId) =
        topLevel(id, AccessControl.HOUSEHOLD).copy(placement = TodoPlacement.Subtask(parent, root))

    private fun done(todo: Todo) = todo.copy(status = TodoStatus.DONE, completedAt = CREATED)

    /** [userId] viewing todos as a member of the household these tests place them in. */
    private fun viewerOf(userId: UserId) = Viewer(userId, HOUSEHOLDS.getValue(userId))

    private fun withTodos(test: (TodoRepositoryImpl) -> Unit) = withDatabase { test(
        TodoRepositoryImpl(
            it,
            RecordingNotifications()
        )
    ) }

    /** Keeps every notification the todos enqueue, in order. */
    private class RecordingNotifications : EnqueueNotifications {
        val enqueued = mutableListOf<Notification>()

        override fun enqueue(notifications: List<Notification>) {
            enqueued += notifications
        }
    }

    private fun withDatabase(test: (SqliteDatabases) -> Unit) {
        val path = Files.createTempFile("todos", ".db")
        try {
            test(DatabaseFactory.init(path.toString()))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val HOME = HouseholdId("home")
        val OTHER_HOME = HouseholdId("other")
        val DONGHOON = UserId("donghoon")
        val SEUNGMIN = UserId("seungmin")
        val GUEST = UserId("guest")
        val HOUSEHOLDS = mapOf(DONGHOON to HOME, SEUNGMIN to HOME, GUEST to OTHER_HOME)
        val CREATED: Instant = Instant.parse("2026-12-07T00:00:00Z")
    }
}
