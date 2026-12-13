package com.homeassistant.feature.todo.api.port.inbound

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

    /** The todos [requester] can see that match [search], at any depth, the soonest due first and undated last. */
    fun find(requester: UserId, search: TodoSearch): List<Todo>

    /**
     * The todo [id] followed by every subtask under it, at any depth, parents before their subtasks.
     *
     * @throws TodoNotFoundException when [requester] cannot see [id]
     */
    fun findWithSubtasks(requester: UserId, id: TodoId): List<Todo>

    /**
     * Makes [changes] to the todo [id] in order and returns it.
     *
     * @throws TodoNotFoundException when [requester] cannot see [id]
     * @throws AssigneeCannotSeeTodoException when it would be assigned to someone who cannot see it
     * @throws TodoChangedConcurrentlyException when someone else changed it at the same time
     */
    fun update(requester: UserId, id: TodoId, changes: List<TodoChange>): Todo

    /**
     * Lets [access] decide who can see the top-level todo [id] and every subtask under it, and returns the todo.
     *
     * @throws TodoNotFoundException when [requester] cannot see [id]
     * @throws PermissionDeniedException when [requester] neither created it nor may manage the household's todos
     * @throws InvalidTodoAccessException when [id] is a subtask, or [access] leaves out [requester] or names someone
     *   outside their household
     * @throws AssigneeCannotSeeTodoException when someone assigned to it or to a subtask could no longer see it
     * @throws TodoChangedConcurrentlyException when someone else changed it at the same time
     */
    fun changeAccess(requester: UserId, id: TodoId, access: AccessControl): Todo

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

/** A todo to create, placed by [placement], with no assignee or due day when those are null. */
data class TodoDraft(
    val title: String,
    val placement: NewTodoPlacement,
    val description: String = "",
    val priority: TodoPriority = TodoPriority.NONE,
    val due: LocalDate? = null,
    val assignee: UserId? = null,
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
 * on or before [dueOnOrBefore] when it is given, and only those whose title contains [titleContains] when it is given.
 */
data class TodoSearch(
    val statuses: Set<TodoStatus> = TodoStatus.entries.toSet(),
    val assignee: UserId? = null,
    val dueOnOrBefore: LocalDate? = null,
    val titleContains: String? = null,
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
