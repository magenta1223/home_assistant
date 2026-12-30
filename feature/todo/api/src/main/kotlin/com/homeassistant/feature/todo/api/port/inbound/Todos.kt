package com.homeassistant.feature.todo.api.port.inbound

import com.homeassistant.feature.todo.api.domain.Recurrence
import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoChange
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPriority
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.LocalDate

/**
 * Lets the members of a household keep todos, hand them to each other, and break them into subtasks. A member sees
 * only the todos whose top-level todo's access lets them, and a todo they cannot see is answered as one that does not
 * exist.
 */
interface Todos {
    /**
     * Creates a todo from [draft] in the household of [requester], created by them, and returns it.
     *
     * @throws TodoNotFoundException when [draft] goes under a todo [requester] cannot see
     * @throws InvalidTodoAccessException when a top-level [draft]'s access leaves out [requester] or names someone
     *   outside their household
     * @throws AssigneeCannotSeeTodoException when [draft]'s assignee could not see the todo
     */
    fun create(requester: UserId, draft: TodoDraft): Todo

    /** The todos [requester] can see that match [search], the soonest due first and undated last. */
    fun find(requester: UserId, search: TodoSearch): List<Todo>

    /**
     * The todo [id] followed by every subtask under it, at any depth, in the order they were added.
     *
     * @throws TodoNotFoundException when [requester] cannot see [id]
     */
    fun findWithSubtasks(requester: UserId, id: TodoId): List<Todo>

    /** The progress of each todo in [ids] that [requester] can see and that has a subtask not canceled. */
    fun findSubtaskProgress(requester: UserId, ids: Set<TodoId>): Map<TodoId, SubtaskProgress>

    /** The title of each todo in [ids] that [requester] can see. */
    fun findTitles(requester: UserId, ids: Set<TodoId>): Map<TodoId, String>

    /**
     * Makes [changes] to the todo [id] in order, all of them or none, and returns it. [expectedVersion] is the
     * [Todo.version] the changes were decided on.
     *
     * Closing a repeating todo, by finishing or canceling it, also cancels its open subtasks and makes its next round
     * with its subtasks to do again, unless that round is there already. Reopening it takes both back, but keeps a next
     * round that was changed since.
     *
     * @throws TodoNotFoundException when [requester] cannot see [id]
     * @throws TodoChangedConcurrentlyException when the todo is no longer of [expectedVersion]
     * @throws PermissionDeniedException when [changes] change its access and [requester] neither created it nor may
     *   manage the household's todos
     * @throws InvalidTodoAccessException when [changes] change the access of a subtask, or to one that leaves out
     *   [requester] or names someone outside their household
     * @throws AssigneeCannotSeeTodoException when [changes] assign it to someone who cannot see it, or change its
     *   access so that someone assigned to it or to a subtask under it no longer can
     */
    fun update(requester: UserId, id: TodoId, expectedVersion: Long, changes: List<TodoChange>): Todo

    /**
     * Deletes the todo [id] and every subtask under it.
     *
     * @throws TodoNotFoundException when [requester] cannot see [id]
     * @throws PermissionDeniedException when [requester] neither created it nor may manage the household's todos
     */
    fun delete(requester: UserId, id: TodoId)

    /** The members of [requester]'s household a todo can be shared with or assigned to, ordered by name. */
    fun findAssignableMembers(requester: UserId): List<RegisteredUser>
}

/**
 * A todo to create, placed by [placement], with no assignee or due day when those are null. It repeats when
 * [recurrence] is given, which takes a top-level todo with a due day.
 */
data class TodoDraft(
    val title: String,
    val placement: NewTodoPlacement,
    val description: String = "",
    val priority: TodoPriority = TodoPriority.NONE,
    val due: LocalDate? = null,
    val assignee: UserId? = null,
    val recurrence: Recurrence? = null,
)

/** Where a new todo goes. */
sealed interface NewTodoPlacement {
    /** At the top, seen by whoever [access] lets see it. */
    data class TopLevel(val access: AccessControl) : NewTodoPlacement

    /** Under [parent], seen by whoever can see the top-level todo above it. */
    data class Under(val parent: TodoId) : NewTodoPlacement
}

/**
 * Which todos to find: those in one of [statuses], only those assigned to [assignee] when it is given, only those due
 * on or before [dueOnOrBefore] and on or after [dueOnOrAfter] when those are given, only those whose title contains
 * [titleContains] when it is given, and no subtasks when [topLevelOnly].
 */
data class TodoSearch(
    val statuses: Set<TodoStatus> = TodoStatus.entries.toSet(),
    val assignee: UserId? = null,
    val dueOnOrBefore: LocalDate? = null,
    val dueOnOrAfter: LocalDate? = null,
    val titleContains: String? = null,
    val topLevelOnly: Boolean = false,
) {
    init {
        require(statuses.isNotEmpty()) { "at least one status is required" }
    }
}

/** The todo does not exist or the requester cannot see it; the two are not told apart. */
class TodoNotFoundException(id: TodoId) : RuntimeException("todo not found: ${id.value}")

/** The access asked for a todo cannot be given to it. */
class InvalidTodoAccessException(message: String) : RuntimeException(message)

/** The todo would be assigned to, or stay assigned to, someone who cannot see it. */
class AssigneeCannotSeeTodoException(assignee: UserId) :
    RuntimeException("the assignee cannot see the todo: ${assignee.value}")

/** Someone else changed the todo between reading and saving it; reading it again shows their change. */
class TodoChangedConcurrentlyException(id: TodoId) : RuntimeException("the todo was changed meanwhile: ${id.value}")
