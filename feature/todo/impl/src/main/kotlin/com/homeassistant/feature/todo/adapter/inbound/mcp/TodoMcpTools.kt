package com.homeassistant.feature.todo.adapter.inbound.mcp

import com.homeassistant.feature.todo.api.domain.Recurrence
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
import com.homeassistant.platform.llm.mcp.McpToolProvider
import com.homeassistant.platform.llm.mcp.string
import com.homeassistant.platform.llm.mcp.stringArgument
import com.homeassistant.platform.llm.mcp.textResult
import com.homeassistant.platform.llm.mcp.toolError
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.buildJsonObject
import java.time.DateTimeException
import java.time.LocalDate

/**
 * The tools with which an agent finds, creates and changes household [todos]. The agent names members by their display
 * names, resolved among the members [todos] lets the user it answers for share todos with. Deleting a todo and changing
 * who can see one are left to the todo page.
 */
class TodoMcpTools(private val todos: Todos) : McpToolProvider {
    /** Registers find_todos, create_todo and update_todo on [server], working on the todos [owner] can see as [owner]. */
    override fun register(server: Server, owner: UserId) = with(server) {
        addTool(
            name = FIND_TODOS,
            description = "Lists the household todos the user can see, at any depth, the soonest due first. Each line is " +
                "id | title | status | priority | due | recurrence | assignee | parent id | version.",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    string(STATUS, "Optional. Comma-separated statuses among $STATUS_NAMES. Defaults to TODO,IN_PROGRESS.")
                    string(ASSIGNEE, "Optional. Only todos assigned to this member: $ME or a household member's name.")
                    string(DUE_BY, "Optional. Only todos due on or before this day, as YYYY-MM-DD.")
                    string(QUERY, "Optional. Only todos whose title contains this text.")
                },
            ),
            toolAnnotations = ToolAnnotations(readOnlyHint = true),
        ) { request ->
            answering {
                val members = todos.findAssignableMembers(owner)
                todoReport(todos.find(owner, request.todoSearch(owner, members)), members)
            }
        }
        addTool(
            name = CREATE_TODO,
            description = "Creates a household todo, or a subtask under parent_id, only when the user asks to. A " +
                "top-level todo needs visibility: ask the user who may see it when they have not said. Returns the " +
                "created todo as a find_todos line. $NEXT_ROUND_NOTICE",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    string(TITLE, "What to do, in the user's language.")
                    string(PARENT_ID, "Optional. The id of the todo this is a subtask of; it is seen by whoever sees that one.")
                    string(
                        VISIBILITY,
                        "Required without parent_id. $HOUSEHOLD for the whole household, or comma-separated names of " +
                            "the members who may see it, the user among them.",
                    )
                    string(ASSIGNEE, "Optional. $ME or a household member's name.")
                    string(DUE, "Optional. The due day, as YYYY-MM-DD.")
                    string(REPEAT, "Optional. How a top-level todo with a due day repeats: $RULE_FORMAT.")
                    string(REPEAT_BASIS, REPEAT_BASIS_DESCRIPTION)
                    string(PRIORITY, "Optional. One of $PRIORITY_NAMES. Defaults to NONE.")
                    string(DESCRIPTION, "Optional. Details.")
                },
                required = listOf(TITLE),
            ),
            toolAnnotations = ToolAnnotations(readOnlyHint = false, destructiveHint = false),
        ) { request ->
            answering {
                val members = todos.findAssignableMembers(owner)
                "Created: " + todoLine(todos.create(owner, request.todoDraft(owner, members)), members)
            }
        }
        addTool(
            name = UPDATE_TODO,
            description = "Changes a household todo the user can see, only when the user asks to, and returns it as " +
                "a find_todos line. Refused when someone changed the todo since that version: find it again and " +
                "check the change still fits. $NEXT_ROUND_NOTICE",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    string(ID, "The todo's id from find_todos.")
                    string(VERSION, "The todo's version from find_todos, as a number.")
                    string(TITLE, "Optional. The new title.")
                    string(STATUS, "Optional. One of $STATUS_NAMES.")
                    string(PRIORITY, "Optional. One of $PRIORITY_NAMES.")
                    string(ASSIGNEE, "Optional. $ME, a household member's name, or $NONE to unassign.")
                    string(DUE, "Optional. The due day as YYYY-MM-DD, or $NONE to clear it.")
                    string(
                        REPEAT,
                        "Optional. How a top-level todo with a due day repeats from now on, or $NONE to end it, as " +
                            "when its due day is cleared: $RULE_FORMAT.",
                    )
                    string(REPEAT_BASIS, REPEAT_BASIS_DESCRIPTION)
                },
                required = listOf(ID, VERSION),
            ),
            toolAnnotations = ToolAnnotations(readOnlyHint = false, destructiveHint = false),
        ) { request ->
            answering {
                val members = todos.findAssignableMembers(owner)
                val id = TodoId(requireNotNull(request.stringArgument(ID)) { "$ID is required" })
                val version = requireNotNull(request.stringArgument(VERSION)?.toLongOrNull()) {
                    "$VERSION must be a number"
                }
                todoLine(todos.update(owner, id, version, request.todoChanges(owner, members)), members)
            }
        }
    }
}

/** The text [lookup] returns, or a tool error telling the agent why the request was refused. */
private suspend fun answering(lookup: () -> String): CallToolResult =
    try {
        textResult(lookup)
    } catch (error: IllegalArgumentException) {
        toolError(error.message ?: "invalid arguments")
    } catch (_: DateTimeException) {
        toolError("dates must be given as YYYY-MM-DD")
    } catch (error: TodoNotFoundException) {
        toolError(error.message ?: "todo not found")
    } catch (error: InvalidTodoAccessException) {
        toolError(error.message ?: "invalid visibility")
    } catch (error: AssigneeCannotSeeTodoException) {
        toolError(error.message ?: "the assignee cannot see the todo")
    } catch (error: TodoChangedConcurrentlyException) {
        toolError(error.message ?: "the todo was changed meanwhile")
    } catch (_: PermissionDeniedException) {
        toolError("permission denied")
    }

private fun CallToolRequest.todoSearch(owner: UserId, members: List<RegisteredUser>) = TodoSearch(
    statuses = stringArgument(STATUS)?.let(::statusesOf) ?: setOf(TodoStatus.TODO, TodoStatus.IN_PROGRESS),
    assignee = stringArgument(ASSIGNEE)?.let { memberNamed(it, owner, members) },
    dueOnOrBefore = stringArgument(DUE_BY)?.let(LocalDate::parse),
    titleContains = stringArgument(QUERY),
)

private fun CallToolRequest.todoDraft(owner: UserId, members: List<RegisteredUser>) = TodoDraft(
    title = requireNotNull(stringArgument(TITLE)) { "$TITLE is required" },
    placement = stringArgument(PARENT_ID)?.let { NewTodoPlacement.Under(TodoId(it)) }
        ?: NewTodoPlacement.TopLevel(accessOf(requireNotNull(stringArgument(VISIBILITY)) { VISIBILITY_REQUIRED }, owner, members)),
    description = stringArgument(DESCRIPTION).orEmpty(),
    priority = stringArgument(PRIORITY)?.let { TodoPriority.valueOf(it.uppercase()) } ?: TodoPriority.NONE,
    due = stringArgument(DUE)?.let(LocalDate::parse),
    assignee = stringArgument(ASSIGNEE)?.let { memberNamed(it, owner, members) },
    recurrence = recurrenceArgument(),
)

/** The changes the arguments ask for, in a fixed order. */
private fun CallToolRequest.todoChanges(owner: UserId, members: List<RegisteredUser>): List<TodoChange> {
    val changes = listOfNotNull(
        stringArgument(TITLE)?.let(TodoChange::Rename),
        stringArgument(STATUS)?.let { TodoChange.ChangeStatus(TodoStatus.valueOf(it.uppercase())) },
        stringArgument(PRIORITY)?.let { TodoChange.Reprioritize(TodoPriority.valueOf(it.uppercase())) },
        stringArgument(ASSIGNEE)?.let {
            if (it == NONE) TodoChange.Unassign else TodoChange.Assign(memberNamed(it, owner, members))
        },
        stringArgument(DUE)?.let { if (it == NONE) TodoChange.ClearDue else TodoChange.Reschedule(LocalDate.parse(it)) },
        if (stringArgument(REPEAT) == NONE) TodoChange.StopRepeating else recurrenceArgument()?.let(TodoChange::Repeat),
    )
    require(changes.isNotEmpty()) { "nothing to change" }
    return changes
}

/** The recurrence the arguments name, or null when they name none. */
private fun CallToolRequest.recurrenceArgument(): Recurrence? {
    val rule = stringArgument(REPEAT)
    val basis = stringArgument(REPEAT_BASIS)
    require(rule != null || basis == null) { "$REPEAT_BASIS is given only with a rule to $REPEAT by" }
    return rule?.let { recurrenceOf(it, basis) }
}

private fun statusesOf(names: String): Set<TodoStatus> =
    names.split(',').mapTo(linkedSetOf()) { TodoStatus.valueOf(it.trim().uppercase()) }

/** [HOUSEHOLD] or the members named in [names], comma-separated. */
private fun accessOf(names: String, owner: UserId, members: List<RegisteredUser>): AccessControl =
    if (names == HOUSEHOLD) {
        AccessControl.HOUSEHOLD
    } else {
        AccessControl.restricted(names.split(',').map { memberNamed(it.trim(), owner, members) })
    }

private fun memberNamed(name: String, owner: UserId, members: List<RegisteredUser>): UserId =
    if (name == ME) {
        owner
    } else {
        members.firstOrNull { it.displayName == name }?.userId
            ?: throw IllegalArgumentException("no household member is named $name")
    }

/** [found] written for the agent: how many, then one line each. */
private fun todoReport(found: List<Todo>, members: List<RegisteredUser>): String = buildString {
    appendLine("${found.size} todos found.")
    found.take(MAX_LISTED).forEach { appendLine(todoLine(it, members)) }
    if (found.size > MAX_LISTED) appendLine("(${found.size - MAX_LISTED} more not listed)")
}.trimEnd()

private fun todoLine(todo: Todo, members: List<RegisteredUser>): String =
    listOf(
        todo.id.value,
        todo.title,
        todo.status.name,
        todo.priority.name,
        todo.due?.let { "due $it" } ?: "no due day",
        todo.occurrence?.let { "repeats ${it.recurrence.asRule()}" } ?: "does not repeat",
        todo.assignee?.let { nameOf(it, members) } ?: "unassigned",
        (todo.placement as? TodoPlacement.Subtask)?.let { "under ${it.parent.value}" } ?: "top-level",
        "version ${todo.version}",
    ).joinToString(" | ", prefix = "- ")

private fun nameOf(userId: UserId, members: List<RegisteredUser>): String =
    members.firstOrNull { it.userId == userId }?.displayName ?: userId.value

private const val FIND_TODOS = "find_todos"
private const val CREATE_TODO = "create_todo"
private const val UPDATE_TODO = "update_todo"
private const val ID = "id"
private const val VERSION = "version"
private const val TITLE = "title"
private const val DESCRIPTION = "description"
private const val STATUS = "status"
private const val PRIORITY = "priority"
private const val ASSIGNEE = "assignee"
private const val DUE = "due"
private const val REPEAT = "repeat"
private const val REPEAT_BASIS = "repeat_basis"
private const val DUE_BY = "due_by"
private const val QUERY = "query"
private const val PARENT_ID = "parent_id"
private const val VISIBILITY = "visibility"
private const val HOUSEHOLD = "household"
private const val ME = "me"
private const val NONE = "none"
private const val MAX_LISTED = 200
private const val VISIBILITY_REQUIRED = "$VISIBILITY is required for a top-level todo: ask the user who may see it"
private const val NEXT_ROUND_NOTICE = "When a repeating todo is done or canceled, its next round is made as a new " +
    "todo, so never create that one yourself; to end the repeating, set $REPEAT to $NONE first."
private const val RULE_FORMAT = "an RFC 5545 rule of FREQ and INTERVAL with, on the $SCHEDULE basis, BYDAY for " +
    "FREQ=WEEKLY, BYMONTHDAY for FREQ=MONTHLY, or BYMONTH and BYMONTHDAY for FREQ=YEARLY, such as " +
    "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,TH. No other parts are taken; a day a month lacks falls on its last day"
private const val REPEAT_BASIS_DESCRIPTION = "Optional, with $REPEAT. $SCHEDULE for the days the rule sets, the " +
    "default, or $COMPLETION to count from the day the todo is done, for a rule of FREQ and INTERVAL only."
private val STATUS_NAMES = TodoStatus.entries.joinToString(", ")
private val PRIORITY_NAMES = TodoPriority.entries.joinToString(", ")
