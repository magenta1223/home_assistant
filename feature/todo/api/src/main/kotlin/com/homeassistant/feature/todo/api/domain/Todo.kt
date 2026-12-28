package com.homeassistant.feature.todo.api.domain

import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import java.time.Instant
import java.time.LocalDate

/**
 * A piece of work in [household], optionally handed to [assignee] and due on [due]. It belongs for good to the
 * household it was created in.
 *
 * @property completedAt when it last became [TodoStatus.DONE]; null while it is not done.
 * @property occurrence the round of its recurrence this is; null when it does not repeat. Only a top-level todo with a
 *   due day may.
 * @property previous the todo this one was made from when the round before was closed; null when it was not made so.
 * @property canceledWithParent whether it was canceled only because the repeating todo it is under was closed.
 * @property version how many times it was saved, compared on save so one edit cannot silently overwrite another.
 */
data class Todo(
    val id: TodoId,
    val household: HouseholdId,
    val placement: TodoPlacement,
    val title: String,
    val description: String,
    val status: TodoStatus,
    val priority: TodoPriority,
    val due: LocalDate?,
    val assignee: UserId?,
    val createdBy: UserId,
    val createdAt: Instant,
    val completedAt: Instant?,
    val version: Long,
    val occurrence: Occurrence? = null,
    val previous: TodoId? = null,
    val canceledWithParent: Boolean = false,
) {
    init {
        require(title.isNotBlank()) { "title is required" }
        require(title.length <= MAX_TITLE_LENGTH) { "title must be at most $MAX_TITLE_LENGTH characters" }
        require(description.length <= MAX_DESCRIPTION_LENGTH) {
            "description must be at most $MAX_DESCRIPTION_LENGTH characters"
        }
        require((status == TodoStatus.DONE) == (completedAt != null)) { "only a done todo has a completion time" }
        require(occurrence == null || (due != null && placement is TodoPlacement.TopLevel)) {
            "only a top-level todo with a due day repeats"
        }
        require(!canceledWithParent || status == TodoStatus.CANCELED) {
            "only a canceled todo was canceled with its parent"
        }
    }

    /** The top-level todo whose access decides who can see this one: itself when it has no parent. */
    val root: TodoId
        get() = when (placement) {
            is TodoPlacement.TopLevel -> id
            is TodoPlacement.Subtask -> placement.root
        }

    /** Who is to do this todo: its assignee, or else its creator. */
    val responsible: UserId
        get() = assignee ?: createdBy

    /** Whether [userId] may press whoever is responsible for this todo to do it: it is open and not theirs to do. */
    fun canBeNudgedBy(userId: UserId): Boolean = status.isOpen && responsible != userId

    /**
     * This todo with [changes] made in order [at] that moment; becoming done records [at] as its completion time. What
     * they come to must be a valid todo, not each step on the way: a due day may be cleared before the recurrence that
     * needs it stops.
     */
    fun with(changes: List<TodoChange>, at: Instant): Todo {
        val withoutRecurrence = changes.fold(copy(occurrence = null)) { todo, change -> todo.with(change, at) }
        return withoutRecurrence.copy(occurrence = occurrenceAfter(changes, withoutRecurrence.due))
    }

    /** This open subtask canceled because the repeating todo above it was closed. */
    fun cancelWithParent(): Todo = copy(status = TodoStatus.CANCELED, canceledWithParent = true)

    /** This subtask, canceled with its parent, to do again because its parent is. */
    fun reopenWithParent(): Todo = copy(status = TodoStatus.TODO, canceledWithParent = false)

    private fun with(change: TodoChange, at: Instant): Todo = when (change) {
        is TodoChange.Rename -> copy(title = change.title.trim())
        is TodoChange.Describe -> copy(description = change.description.trim())
        is TodoChange.ChangeStatus -> withStatus(change.status, at)
        is TodoChange.Reprioritize -> copy(priority = change.priority)
        is TodoChange.Assign -> copy(assignee = change.assignee)
        TodoChange.Unassign -> copy(assignee = null)
        is TodoChange.Reschedule -> copy(due = change.due)
        TodoChange.ClearDue -> copy(due = null)
        is TodoChange.ChangeAccess -> withAccess(change.access)
        is TodoChange.Repeat, TodoChange.StopRepeating -> this
    }

    /** The round this todo is after [changes]: the one it was, or the first of a new recurrence, given by [due]. */
    private fun occurrenceAfter(changes: List<TodoChange>, due: LocalDate?): Occurrence? {
        val recurrence = changes.fold(occurrence?.recurrence) { current, change ->
            when (change) {
                is TodoChange.Repeat -> change.recurrence
                TodoChange.StopRepeating -> null
                else -> current
            }
        }
        return if (recurrence == occurrence?.recurrence) occurrence else recurrence?.startingOn(due)
    }

    private fun withStatus(next: TodoStatus, at: Instant): Todo = when {
        next == status -> this
        next == TodoStatus.DONE -> copy(status = next, completedAt = at, canceledWithParent = false)
        else -> copy(status = next, completedAt = null, canceledWithParent = false)
    }

    private fun withAccess(access: AccessControl): Todo {
        require(placement is TodoPlacement.TopLevel) { "only a top-level todo has an access of its own" }
        return copy(placement = TodoPlacement.TopLevel(access))
    }

    companion object {
        const val MAX_TITLE_LENGTH = 200
        const val MAX_DESCRIPTION_LENGTH = 4_000
    }
}
