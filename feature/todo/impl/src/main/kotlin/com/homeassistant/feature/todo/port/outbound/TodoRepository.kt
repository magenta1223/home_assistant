package com.homeassistant.feature.todo.port.outbound

import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.domain.DueReminder
import com.homeassistant.feature.todo.domain.Viewer
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.sharedkernel.UserId
import java.time.Instant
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
     * The round that was made when the todo [id] was closed, followed by every subtask under it, in the order they were
     * added; empty when there is none. It is found for every viewer, since who can see it may have changed.
     */
    fun findNextRoundSubtree(id: TodoId): List<Todo>

    /**
     * The todos of every household due on [day] that are neither done nor canceled and for which [reminder] of that day
     * has not been given yet.
     */
    fun findDueUnreminded(day: LocalDate, reminder: DueReminder): List<Todo>

    /**
     * Stores [todo] and returns it with its version raised by one: a todo of version 0 is added, any other replaces
     * the stored todo of that version. [related] changes and [notifications] left to be pushed are kept in the same
     * transaction, exactly when the change is.
     *
     * @throws TodoChangeConflict when a stored todo is no longer of the version it was read as or no longer exists.
     */
    fun save(todo: Todo, notifications: List<Notification>, related: RelatedChanges = RelatedChanges()): Todo

    /**
     * Records that [reminder] of its due [day] was given for the todo [id], leaving [notification] to be pushed in the
     * same transaction.
     */
    fun saveDueReminder(id: TodoId, day: LocalDate, reminder: DueReminder, notification: Notification)

    /**
     * Records that the todo [id] was nudged [at] that moment, leaving [notification] to be pushed in the same
     * transaction. The todo itself is not changed and keeps its version.
     *
     * @throws TodoNudgeConflict when it was last nudged after [unlessNudgedAfter] or no longer exists.
     */
    fun saveNudge(id: TodoId, at: Instant, unlessNudgedAfter: Instant, notification: Notification)

    /** Deletes the todo [id] and every subtask under it. */
    fun deleteSubtree(id: TodoId)
}

/**
 * What changes along with a todo: [saved] is added or replaced as the todo is, a todo before those under it, and
 * [deleted], a todo followed by every subtask under it, is deleted when that is still all there is and none changed.
 */
data class RelatedChanges(
    val saved: List<Todo> = emptyList(),
    val deleted: List<Todo> = emptyList(),
)

/**
 * The todos [viewer] can see that are in one of [statuses], only those assigned to [assignee] when it is given, only
 * those due on or before [dueOnOrBefore] and on or after [dueOnOrAfter] when those are given, only those whose title
 * contains [titleContains] when it is given, and no subtasks when [topLevelOnly].
 */
data class TodoCriteria(
    val viewer: Viewer,
    val statuses: Set<TodoStatus>,
    val assignee: UserId? = null,
    val dueOnOrBefore: LocalDate? = null,
    val dueOnOrAfter: LocalDate? = null,
    val titleContains: String? = null,
    val topLevelOnly: Boolean = false,
)

/** The todo was changed or deleted by someone else since it was read. */
class TodoChangeConflict(id: TodoId) : IllegalStateException("todo changed since it was read: ${id.value}")

/** The todo was nudged too recently to be nudged again, or was deleted. */
class TodoNudgeConflict(id: TodoId) : IllegalStateException("todo nudged a moment ago or deleted: ${id.value}")
