package com.homeassistant.feature.todo.adapter.inbound.http

import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoChange
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPlacement
import com.homeassistant.feature.todo.api.domain.TodoPriority
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.api.port.inbound.AssigneeCannotSeeTodoException
import com.homeassistant.feature.todo.api.port.inbound.InvalidTodoAccessException
import com.homeassistant.feature.todo.api.port.inbound.NewTodoPlacement
import com.homeassistant.feature.todo.api.port.inbound.TodoChangedConcurrentlyException
import com.homeassistant.feature.todo.api.port.inbound.TodoDraft
import com.homeassistant.feature.todo.api.port.inbound.TodoNotFoundException
import com.homeassistant.feature.todo.api.port.inbound.TodoSearch
import com.homeassistant.feature.todo.api.port.inbound.Todos
import com.homeassistant.platform.web.authenticatedUserId
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.util.getOrFail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.DateTimeException
import java.time.LocalDate

internal const val ROUTE_TODOS = "/api/todos"
internal const val ROUTE_TODO = "/api/todos/{todoId}"

/**
 * Lets the authenticated user list, create, change and delete the todos of their household they can see, and open a
 * todo with its subtasks. A change names the version it was decided on in `If-Match`; it is answered with 412 when the
 * todo has another version by now, and with 428 when it names none.
 */
fun Route.todoRoutes(todos: Todos) {
    get(ROUTE_TODOS) {
        val userId = call.authenticatedUserId()
        call.answeringTodoFailures {
            val search = call.request.queryParameters.toTodoSearch(userId)
            val found = withContext(Dispatchers.IO) { todos.withRelatives(userId, todos.find(userId, search)) }
            call.respond(HttpStatusCode.OK, TodosResponse(found))
        }
    }
    post(ROUTE_TODOS) {
        val userId = call.authenticatedUserId()
        call.answeringTodoFailures {
            val draft = call.receive<NewTodoRequest>().toDraft()
            val created = withContext(Dispatchers.IO) {
                todos.withRelatives(userId, listOf(todos.create(userId, draft))).single()
            }
            call.respond(HttpStatusCode.Created, created)
        }
    }
    get(ROUTE_TODO) {
        val userId = call.authenticatedUserId()
        call.answeringTodoFailures {
            val tree = withContext(Dispatchers.IO) {
                todos.withRelatives(userId, todos.findWithSubtasks(userId, call.todoId()))
            }
            call.respond(HttpStatusCode.OK, TodosResponse(tree))
        }
    }
    patch(ROUTE_TODO) {
        val userId = call.authenticatedUserId()
        call.answeringTodoFailures {
            val expectedVersion = call.expectedVersion()
            if (expectedVersion == null) {
                call.respond(PRECONDITION_REQUIRED, mapOf("error" to "If-Match is required"))
                return@answeringTodoFailures
            }
            val changes = call.receive<TodoChangesRequest>().changes.map { it.toChange() }
            val changed = withContext(Dispatchers.IO) {
                val updated = todos.update(userId, call.todoId(), expectedVersion, changes)
                todos.withRelatives(userId, listOf(updated)).single()
            }
            call.respond(HttpStatusCode.OK, changed)
        }
    }
    delete(ROUTE_TODO) {
        val userId = call.authenticatedUserId()
        call.answeringTodoFailures {
            withContext(Dispatchers.IO) { todos.delete(userId, call.todoId()) }
            call.respond(HttpStatusCode.NoContent)
        }
    }
}

/** Runs [handle], answering a malformed request and each expected todo failure with its own status. */
private suspend fun ApplicationCall.answeringTodoFailures(handle: suspend () -> Unit) {
    try {
        handle()
    } catch (error: TodoNotFoundException) {
        respond(HttpStatusCode.NotFound, mapOf("error" to error.message))
    } catch (_: PermissionDeniedException) {
        respond(HttpStatusCode.Forbidden, mapOf("error" to "only its creator or a household admin may do this"))
    } catch (error: TodoChangedConcurrentlyException) {
        respond(HttpStatusCode.PreconditionFailed, mapOf("error" to error.message))
    } catch (error: InvalidTodoAccessException) {
        respondBadRequest(error)
    } catch (error: AssigneeCannotSeeTodoException) {
        respondBadRequest(error)
    } catch (error: BadRequestException) {
        respondBadRequest(error)
    } catch (error: IllegalArgumentException) {
        respondBadRequest(error)
    } catch (error: DateTimeException) {
        respondBadRequest(error)
    }
}

private suspend fun ApplicationCall.respondBadRequest(error: Exception) =
    respond(HttpStatusCode.BadRequest, mapOf("error" to (error.message ?: "invalid request")))

private fun ApplicationCall.todoId() = TodoId(parameters.getOrFail("todoId"))

/** The todo version the request's `If-Match` names, as `"3"`, or null without the header; other values are refused. */
private fun ApplicationCall.expectedVersion(): Long? = request.headers[HttpHeaders.IfMatch]?.let { ifMatch ->
    requireNotNull(ifMatch.removeSurrounding("\"").toLongOrNull()) { "If-Match must be a todo version in quotes" }
}

/**
 * The search the query of a todo list request describes: `status` as comma-separated statuses, `assignee` as `me` or a
 * user id, `dueFrom` and `due` as the first and the last due day, `q` as text in the title, and `top` as `true` to
 * leave out subtasks.
 */
private fun Parameters.toTodoSearch(requester: UserId): TodoSearch = TodoSearch(
    statuses = get("status")?.split(',')?.mapTo(linkedSetOf()) { TodoStatus.valueOf(it.trim()) }
        ?: TodoStatus.entries.toSet(),
    assignee = get("assignee")?.let { if (it == ME) requester else UserId(it) },
    dueOnOrAfter = get("dueFrom")?.let(LocalDate::parse),
    dueOnOrBefore = get("due")?.let(LocalDate::parse),
    titleContains = get("q")?.trim()?.takeIf(String::isNotEmpty),
    topLevelOnly = get("top")?.toBooleanStrict() ?: false,
)

private fun NewTodoRequest.toDraft() = TodoDraft(
    title = title,
    placement = when {
        parentId != null -> NewTodoPlacement.Under(TodoId(parentId))
        access != null -> NewTodoPlacement.TopLevel(access.toAccess())
        else -> throw IllegalArgumentException("a top-level todo needs access, a subtask its parentId")
    },
    description = description,
    priority = priority,
    due = due?.let(LocalDate::parse),
    assignee = assigneeId?.let(::UserId),
    recurrence = recurrence?.toRecurrence(),
)

private fun TodoAccessMessage.toAccess() = AccessControl(visibility, allowedUserIds.toSet())

private fun TodoChangeMessage.toChange(): TodoChange = when (this) {
    is TodoChangeMessage.Rename -> TodoChange.Rename(title)
    is TodoChangeMessage.Describe -> TodoChange.Describe(description)
    is TodoChangeMessage.ChangeStatus -> TodoChange.ChangeStatus(status)
    is TodoChangeMessage.Reprioritize -> TodoChange.Reprioritize(priority)
    is TodoChangeMessage.Assign -> TodoChange.Assign(UserId(assigneeId))
    TodoChangeMessage.Unassign -> TodoChange.Unassign
    is TodoChangeMessage.Reschedule -> TodoChange.Reschedule(LocalDate.parse(due))
    TodoChangeMessage.ClearDue -> TodoChange.ClearDue
    is TodoChangeMessage.ChangeAccess -> TodoChange.ChangeAccess(access.toAccess())
    is TodoChangeMessage.Repeat -> TodoChange.Repeat(recurrence.toRecurrence())
    TodoChangeMessage.StopRepeating -> TodoChange.StopRepeating
}

/** The answers for [found], each with its parent's title and its subtasks' progress, looked up for [requester]. */
private fun Todos.withRelatives(requester: UserId, found: List<Todo>): List<TodoResponse> {
    val progress = findSubtaskProgress(requester, found.mapTo(hashSetOf(), Todo::id))
    val titles = findTitles(requester, found.mapNotNullTo(hashSetOf()) { it.parent })
    return found.map { it.toResponse(requester, titles[it.parent], progress[it.id] ?: SubtaskProgress.NONE) }
}

private val Todo.parent: TodoId?
    get() = (placement as? TodoPlacement.Subtask)?.parent

private fun Todo.toResponse(requester: UserId, parentTitle: String?, subtasks: SubtaskProgress) = TodoResponse(
    id = id.value,
    parentId = parent?.value,
    parentTitle = parentTitle,
    rootId = root.value,
    title = title,
    description = description,
    status = status,
    priority = priority,
    due = due?.toString(),
    recurrence = occurrence?.recurrence?.toMessage(),
    assigneeId = assignee?.value,
    createdBy = createdBy.value,
    responsibleId = responsible.value,
    createdAt = createdAt.toString(),
    completedAt = completedAt?.toString(),
    access = (placement as? TodoPlacement.TopLevel)?.access?.let {
        TodoAccessMessage(it.visibility, it.allowedUserIds.toList())
    },
    nudgeable = canBeNudgedBy(requester),
    version = version,
    subtasks = SubtaskProgressMessage(subtasks.done, subtasks.total),
)

private const val ME = "me"
private val PRECONDITION_REQUIRED = HttpStatusCode(value = 428, description = "Precondition Required")

@Serializable
private data class NewTodoRequest(
    val title: String,
    val description: String = "",
    val parentId: String? = null,
    val access: TodoAccessMessage? = null,
    val priority: TodoPriority = TodoPriority.NONE,
    val due: String? = null,
    val assigneeId: String? = null,
    val recurrence: RecurrenceMessage? = null,
)

@Serializable
private data class TodoAccessMessage(val visibility: Visibility, val allowedUserIds: List<String> = emptyList())

@Serializable
private data class TodoChangesRequest(val changes: List<TodoChangeMessage>)

/** One change of a todo, told apart by its `type`. */
@Serializable
private sealed interface TodoChangeMessage {
    @Serializable
    @SerialName("rename")
    data class Rename(val title: String) : TodoChangeMessage

    @Serializable
    @SerialName("describe")
    data class Describe(val description: String) : TodoChangeMessage

    @Serializable
    @SerialName("status")
    data class ChangeStatus(val status: TodoStatus) : TodoChangeMessage

    @Serializable
    @SerialName("priority")
    data class Reprioritize(val priority: TodoPriority) : TodoChangeMessage

    @Serializable
    @SerialName("assign")
    data class Assign(val assigneeId: String) : TodoChangeMessage

    @Serializable
    @SerialName("unassign")
    data object Unassign : TodoChangeMessage

    @Serializable
    @SerialName("reschedule")
    data class Reschedule(val due: String) : TodoChangeMessage

    @Serializable
    @SerialName("clear-due")
    data object ClearDue : TodoChangeMessage

    @Serializable
    @SerialName("access")
    data class ChangeAccess(val access: TodoAccessMessage) : TodoChangeMessage

    @Serializable
    @SerialName("repeat")
    data class Repeat(val recurrence: RecurrenceMessage) : TodoChangeMessage

    @Serializable
    @SerialName("stop-repeating")
    data object StopRepeating : TodoChangeMessage
}

@Serializable
private data class TodosResponse(val todos: List<TodoResponse>)

/** How many of the todo's direct subtasks are done, out of those not canceled. */
@Serializable
private data class SubtaskProgressMessage(val done: Int, val total: Int)

@Serializable
private data class TodoResponse(
    val id: String,
    val parentId: String? = null,
    val parentTitle: String? = null,
    val rootId: String,
    val title: String,
    val description: String,
    val status: TodoStatus,
    val priority: TodoPriority,
    val due: String? = null,
    val recurrence: RecurrenceMessage? = null,
    val assigneeId: String? = null,
    val createdBy: String,
    val responsibleId: String,
    val createdAt: String,
    val completedAt: String? = null,
    val access: TodoAccessMessage? = null,
    val nudgeable: Boolean,
    val version: Long,
    val subtasks: SubtaskProgressMessage,
)
