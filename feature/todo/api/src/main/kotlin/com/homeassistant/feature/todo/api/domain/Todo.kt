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
) {
    init {
        require(title.isNotBlank()) { "title is required" }
        require(title.length <= MAX_TITLE_LENGTH) { "title must be at most $MAX_TITLE_LENGTH characters" }
        require(description.length <= MAX_DESCRIPTION_LENGTH) {
            "description must be at most $MAX_DESCRIPTION_LENGTH characters"
        }
        require((status == TodoStatus.DONE) == (completedAt != null)) { "only a done todo has a completion time" }
    }

    /** The top-level todo whose access decides who can see this one: itself when it has no parent. */
    val root: TodoId
        get() = when (placement) {
            is TodoPlacement.TopLevel -> id
            is TodoPlacement.Subtask -> placement.root
        }

    /** This todo with [change] made [at] that moment; becoming done records [at] as its completion time. */
    fun with(change: TodoChange, at: Instant): Todo = when (change) {
        is TodoChange.Rename -> copy(title = change.title.trim())
        is TodoChange.Describe -> copy(description = change.description.trim())
        is TodoChange.ChangeStatus -> withStatus(change.status, at)
        is TodoChange.Reprioritize -> copy(priority = change.priority)
        is TodoChange.Assign -> copy(assignee = change.assignee)
        TodoChange.Unassign -> copy(assignee = null)
        is TodoChange.Reschedule -> copy(due = change.due)
        TodoChange.ClearDue -> copy(due = null)
        is TodoChange.ChangeAccess -> withAccess(change.access)
    }

    private fun withStatus(next: TodoStatus, at: Instant): Todo = when {
        next == status -> this
        next == TodoStatus.DONE -> copy(status = next, completedAt = at)
        else -> copy(status = next, completedAt = null)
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
