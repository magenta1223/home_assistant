package com.homeassistant.feature.todo.api.domain

import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.UserId
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TodoTest {
    @Test
    fun `becoming done records when, and reopening clears it`() {
        val done = TODO.with(listOf(TodoChange.ChangeStatus(TodoStatus.DONE)), LATER)

        assertEquals(LATER, done.completedAt)
        assertNull(done.with(listOf(TodoChange.ChangeStatus(TodoStatus.IN_PROGRESS)), LATER).completedAt)
    }

    @Test
    fun `marking a done todo done again keeps its first completion time`() {
        val done = TODO.with(listOf(TodoChange.ChangeStatus(TodoStatus.DONE)), LATER)

        val doneAgain = done.with(listOf(TodoChange.ChangeStatus(TodoStatus.DONE)), LATER.plusSeconds(60))

        assertEquals(LATER, doneAgain.completedAt)
    }

    @Test
    fun `a blank title is refused`() {
        assertFailsWith<IllegalArgumentException> { TODO.with(listOf(TodoChange.Rename("  ")), LATER) }
    }

    @Test
    fun `changing the access of a subtask is refused`() {
        val subtask = TODO.copy(id = TodoId("todo-2"), placement = TodoPlacement.Subtask(TODO.id, TODO.id))

        assertFailsWith<IllegalArgumentException> {
            subtask.with(listOf(TodoChange.ChangeAccess(AccessControl.restricted(listOf(UserId("member-1"))))), LATER)
        }
    }

    @Test
    fun `a subtask's root is the top-level todo above it, and a top-level todo is its own root`() {
        val subtask = TODO.copy(id = TodoId("todo-2"), placement = TodoPlacement.Subtask(TODO.id, TODO.id))

        assertEquals(TODO.id, TODO.root)
        assertEquals(TODO.id, subtask.root)
    }

    @Test
    fun `a new recurrence starts on the due day the changes come to, and rescheduling leaves that day`() {
        val repeating = TODO.with(listOf(TodoChange.Repeat(DAILY), TodoChange.Reschedule(DUE)), LATER)

        assertEquals(Occurrence(DAILY, DUE), repeating.occurrence)
        val postponed = repeating.with(
            listOf(TodoChange.Reschedule(DUE.plusDays(1)), TodoChange.Repeat(DAILY)),
            LATER,
        )
        assertEquals(Occurrence(DAILY, DUE), postponed.occurrence)
    }

    @Test
    fun `the due day of a repeating todo is cleared only when it stops repeating`() {
        val repeating = TODO.with(listOf(TodoChange.Reschedule(DUE), TodoChange.Repeat(DAILY)), LATER)

        assertFailsWith<IllegalArgumentException> { repeating.with(listOf(TodoChange.ClearDue), LATER) }
        assertNull(repeating.with(listOf(TodoChange.ClearDue, TodoChange.StopRepeating), LATER).occurrence)
    }

    @Test
    fun `a subtask does not repeat`() {
        val subtask = TODO.copy(id = TodoId("todo-2"), placement = TodoPlacement.Subtask(TODO.id, TODO.id), due = DUE)

        assertFailsWith<IllegalArgumentException> { subtask.with(listOf(TodoChange.Repeat(DAILY)), LATER) }
    }

    @Test
    fun `an open todo is nudged by anyone but its assignee, or else its creator`() {
        val creator = TODO.createdBy
        val assignee = UserId("member-2")
        val assigned = TODO.copy(assignee = assignee)

        assertTrue(assigned.canBeNudgedBy(creator))
        assertFalse(assigned.canBeNudgedBy(assignee))
        assertTrue(TODO.canBeNudgedBy(assignee))
        assertFalse(TODO.canBeNudgedBy(creator))
        assertFalse(assigned.copy(status = TodoStatus.CANCELED).canBeNudgedBy(creator))
    }

    private companion object {
        val DUE: LocalDate = LocalDate.of(2026, 12, 9)
        val DAILY = Recurrence.OnSchedule(RecurrenceSchedule.Daily(interval = 1))
        val CREATED = Instant.parse("2026-12-07T00:00:00Z")
        val LATER = Instant.parse("2026-12-08T00:00:00Z")
        val TODO = Todo(
            id = TodoId("todo-1"),
            household = HouseholdId("household-1"),
            placement = TodoPlacement.TopLevel(AccessControl.HOUSEHOLD),
            title = "분리수거",
            description = "",
            status = TodoStatus.TODO,
            priority = TodoPriority.NONE,
            due = null,
            assignee = null,
            createdBy = UserId("member-1"),
            createdAt = CREATED,
            completedAt = null,
            version = 0,
        )
    }
}
