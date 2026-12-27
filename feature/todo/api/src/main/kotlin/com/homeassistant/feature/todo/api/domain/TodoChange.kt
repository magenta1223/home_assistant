package com.homeassistant.feature.todo.api.domain

import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId
import java.time.LocalDate

/** One edit to a todo. Anyone who can see the todo may make it, except [ChangeAccess]. */
sealed interface TodoChange {
    data class Rename(val title: String) : TodoChange

    data class Describe(val description: String) : TodoChange

    data class ChangeStatus(val status: TodoStatus) : TodoChange

    data class Reprioritize(val priority: TodoPriority) : TodoChange

    data class Assign(val assignee: UserId) : TodoChange

    data object Unassign : TodoChange

    data class Reschedule(val due: LocalDate) : TodoChange

    data object ClearDue : TodoChange

    /** Has the todo come back by [recurrence], the todo as changed being its first round. */
    data class Repeat(val recurrence: Recurrence) : TodoChange

    data object StopRepeating : TodoChange

    /**
     * Lets [access] decide who can see a top-level todo and every subtask under it. Only its creator and those who may
     * manage the household's todos may make it.
     */
    data class ChangeAccess(val access: AccessControl) : TodoChange
}
