package com.homeassistant.feature.todo.port.outbound

import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.todo.Todo
import com.homeassistant.domain.todo.TodoId
import com.homeassistant.domain.todo.TodoStatus
import java.time.LocalDate

/**
 * Stores todos. Every read takes the reader and returns only the todos they can see now: those of their household
 * whose top-level todo is shared with the household or with them.
 */
interface TodoRepository {
    /** The todo [id] when [reader] can see it. */
    fun findVisible(id: TodoId, reader: UserId): Todo?

    /** The todos matching [criteria], at any depth, the soonest due first and undated last. */
    fun findVisibleMatching(criteria: TodoCriteria): List<Todo>

    /** The todo [id] followed by every subtask under it, parents before their subtasks; empty when [reader] cannot see it. */
    fun findVisibleSubtree(id: TodoId, reader: UserId): List<Todo>

    /**
     * Stores [todo] and returns it with its version raised by one: a todo of version 0 is added, any other replaces
     * the stored todo of that version.
     *
     * @throws TodoChangeConflict when the stored todo is no longer of [todo]'s version or no longer exists.
     */
    fun save(todo: Todo): Todo

    /** Deletes the todo [id] and every subtask under it. */
    fun deleteSubtree(id: TodoId)
}

/**
 * The todos [reader] can see that are in one of [statuses], only those assigned to [assignee] when it is given, only
 * those due on or before [dueOnOrBefore] when it is given, and only those whose title contains [titleContains] when it
 * is given.
 */
data class TodoCriteria(
    val reader: UserId,
    val statuses: Set<TodoStatus>,
    val assignee: UserId? = null,
    val dueOnOrBefore: LocalDate? = null,
    val titleContains: String? = null,
)

/** The todo was changed or deleted by someone else since it was read. */
class TodoChangeConflict(id: TodoId) : IllegalStateException("todo changed since it was read: ${id.value}")
