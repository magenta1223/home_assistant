package com.homeassistant.feature.todo.usecase

import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPlacement
import com.homeassistant.feature.todo.api.domain.TodoPriority
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.domain.DueReminder
import com.homeassistant.feature.todo.domain.Viewer
import com.homeassistant.feature.todo.port.outbound.RelatedChanges
import com.homeassistant.feature.todo.port.outbound.TodoCriteria
import com.homeassistant.feature.todo.port.outbound.TodoRepository
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RemindDueTodosServiceTest {
    @Test
    fun `nothing is reminded of before the reminder time`() {
        val todos = DueTodos(listOf(ASSIGNED))

        remindAt("2026-12-09T08:59:00+09:00", todos)

        assertTrue(todos.reminders.isEmpty())
    }

    @Test
    fun `from the reminder time the assignee, or else the creator, is reminded of each todo due that day`() {
        val todos = DueTodos(listOf(ASSIGNED, UNASSIGNED))

        remindAt("2026-12-09T09:00:00+09:00", todos)

        assertEquals(
            listOf(
                reminder(DueReminder.DUE, ASSIGNED, SEUNGMIN, "오늘 마감인 할 일"),
                reminder(DueReminder.DUE, UNASSIGNED, DONGHOON, "오늘 마감인 할 일"),
            ),
            todos.reminders,
        )
    }

    @Test
    fun `the day after, the assignee or else the creator is told of each todo still open, and later no more`() {
        val todos = DueTodos(listOf(ASSIGNED, UNASSIGNED))

        remindAt("2026-12-10T09:00:00+09:00", todos)
        remindAt("2026-12-11T09:00:00+09:00", todos)

        assertEquals(
            listOf(
                reminder(DueReminder.OVERDUE, ASSIGNED, SEUNGMIN, "마감이 지난 할 일"),
                reminder(DueReminder.OVERDUE, UNASSIGNED, DONGHOON, "마감이 지난 할 일"),
            ),
            todos.reminders,
        )
    }

    private fun remindAt(time: String, todos: TodoRepository) {
        val clock = Clock.fixed(OffsetDateTime.parse(time).toInstant(), ZONE)
        RemindDueTodosService(todos, ZONE, LocalTime.of(9, 0), clock).remindDueAndOverdue()
    }

    private fun reminder(reminder: DueReminder, todo: Todo, recipient: UserId, title: String) =
        Reminder(todo.id, DUE, reminder, Notification(recipient, title, todo.title, "/todo?id=${todo.id.value}"))

    private data class Reminder(
        val id: TodoId,
        val day: LocalDate,
        val reminder: DueReminder,
        val notification: Notification,
    )

    /** Finds [due] for the day [DUE] and keeps the reminders recorded. */
    private class DueTodos(private val due: List<Todo>) : TodoRepository {
        val reminders = mutableListOf<Reminder>()

        override fun findDueUnreminded(day: LocalDate, reminder: DueReminder): List<Todo> =
            if (day == DUE) due else emptyList()

        override fun saveDueReminder(id: TodoId, day: LocalDate, reminder: DueReminder, notification: Notification) {
            reminders += Reminder(id, day, reminder, notification)
        }

        override fun findVisible(id: TodoId, viewer: Viewer): Todo? = error("unused")
        override fun findVisibleMatching(criteria: TodoCriteria): List<Todo> = error("unused")
        override fun findVisibleSubtree(id: TodoId, viewer: Viewer): List<Todo> = error("unused")
        override fun findVisibleSubtaskProgress(ids: Set<TodoId>, viewer: Viewer): Map<TodoId, SubtaskProgress> =
            error("unused")
        override fun findVisibleTitles(ids: Set<TodoId>, viewer: Viewer): Map<TodoId, String> = error("unused")
        override fun findNextRoundSubtree(id: TodoId): List<Todo> = error("unused")
        override fun save(todo: Todo, notifications: List<Notification>, related: RelatedChanges): Todo =
            error("unused")
        override fun saveNudge(id: TodoId, at: Instant, unlessNudgedAfter: Instant, notification: Notification) =
            error("unused")
        override fun deleteSubtree(id: TodoId) = error("unused")
    }

    private companion object {
        val ZONE: ZoneId = ZoneId.of("Asia/Seoul")
        val DUE: LocalDate = LocalDate.of(2026, 12, 9)
        val DONGHOON = UserId("donghoon")
        val SEUNGMIN = UserId("seungmin")
        val ASSIGNED = Todo(
            id = TodoId("todo-1"),
            household = HouseholdId("home"),
            placement = TodoPlacement.TopLevel(AccessControl.HOUSEHOLD),
            title = "분리수거",
            description = "",
            status = TodoStatus.TODO,
            priority = TodoPriority.NONE,
            due = DUE,
            assignee = SEUNGMIN,
            createdBy = DONGHOON,
            createdAt = Instant.parse("2026-12-07T00:00:00Z"),
            completedAt = null,
            version = 1,
        )
        val UNASSIGNED = ASSIGNED.copy(id = TodoId("todo-2"), title = "장보기", assignee = null)
    }
}
