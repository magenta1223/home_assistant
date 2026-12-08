package com.homeassistant.feature.todo.api.domain

import com.homeassistant.sharedkernel.UserId
import java.time.LocalDate

/** One edit to a todo's content, which anyone who can see the todo may make. */
sealed interface TodoChange {
    data class Rename(val title: String) : TodoChange

    data class Describe(val description: String) : TodoChange

    data class ChangeStatus(val status: TodoStatus) : TodoChange

    data class Reprioritize(val priority: TodoPriority) : TodoChange

    data class Assign(val assignee: UserId) : TodoChange

    data object Unassign : TodoChange

    data class Reschedule(val due: LocalDate) : TodoChange

    data object ClearDue : TodoChange
}
