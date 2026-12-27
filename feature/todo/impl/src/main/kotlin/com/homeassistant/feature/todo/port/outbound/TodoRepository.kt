package com.homeassistant.feature.todo.port.outbound

import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.domain.Viewer
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.sharedkernel.UserId
import java.time.LocalDate

/**
 * Stores todos. Every read takes the viewer and returns only the todos they can see now: those of their household
 * whose top-level todo is shared with the household or with them.
 */
interface TodoRepository {
    /** The todo [id] when [viewer] can see it. */
    fun findVisible(id: TodoId, viewer: Viewer): Todo?

    /** The todos matching [criteria], the soonest due first and undated last. */
    fun findVisibleMatching(criteria: TodoCriteria): List<Todo>

    /**
     * The todo [id] followed by every subtask under it, in the order they were added; empty when [viewer] cannot
     * see it.
     */
    fun findVisibleSubtree(id: TodoId, viewer: Viewer): List<Todo>

    /** The progress of each todo in [ids] that [viewer] can see and that has a subtask not canceled. */
    fun findVisibleSubtaskProgress(ids: Set<TodoId>, viewer: Viewer): Map<TodoId, SubtaskProgress>

    /** The title of each todo in [ids] that [viewer] can see. */
    fun findVisibleTitles(ids: Set<TodoId>, viewer: Viewer): Map<TodoId, String>

    /**
     * The todos of every household due on [day] that are neither done nor canceled and whose due day has not been
     * reminded of yet.
     */
    fun findDueUnreminded(day: LocalDate): List<Todo>

    /**
     * Stores [todo] and returns it with its version raised by one: a todo of version 0 is added, any other replaces
     * the stored todo of that version. [notifications] are left to be pushed in the same transaction, so they are kept
     * exactly when the change is.
     *
     * @throws TodoChangeConflict when the stored todo is no longer of [todo]'s version or no longer exists.
     */
    fun save(todo: Todo, notifications: List<Notification>): Todo

    /** Records that the todo [id] was reminded of its due [day], leaving [notification] to be pushed in the same transaction. */
    fun saveDueReminder(id: TodoId, day: LocalDate, notification: Notification)

    /** Deletes the todo [id] and every subtask under it. */
    fun deleteSubtree(id: TodoId)
}

/**
 * The todos [viewer] can see that are in one of [statuses], only those assigned to [assignee] when it is given, only
 * those due on or before [dueOnOrBefore] when it is given, only those whose title contains [titleContains] when it is
 * given, and no subtasks when [topLevelOnly].
 */
data class TodoCriteria(
    val viewer: Viewer,
    val statuses: Set<TodoStatus>,
    val assignee: UserId? = null,
    val dueOnOrBefore: LocalDate? = null,
    val titleContains: String? = null,
    val topLevelOnly: Boolean = false,
)

/** The todo was changed or deleted by someone else since it was read. */
class TodoChangeConflict(id: TodoId) : IllegalStateException("todo changed since it was read: ${id.value}")
