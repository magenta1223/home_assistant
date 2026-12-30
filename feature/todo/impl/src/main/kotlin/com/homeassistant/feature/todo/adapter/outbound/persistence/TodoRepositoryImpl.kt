package com.homeassistant.feature.todo.adapter.outbound.persistence

import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPlacement
import com.homeassistant.feature.todo.api.domain.TodoPriority
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.domain.DueReminder
import com.homeassistant.feature.todo.domain.Viewer
import com.homeassistant.feature.todo.port.outbound.RelatedChanges
import com.homeassistant.feature.todo.port.outbound.TodoChangeConflict
import com.homeassistant.feature.todo.port.outbound.TodoCriteria
import com.homeassistant.feature.todo.port.outbound.TodoNudgeConflict
import com.homeassistant.feature.todo.port.outbound.TodoRepository
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.port.inbound.EnqueueNotifications
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import org.jetbrains.exposed.v1.core.Case
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.IntegerColumnType
import org.jetbrains.exposed.v1.core.LikePattern
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Sum
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.intLiteral
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.jdbc.Query
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import java.time.Instant
import java.time.LocalDate

/** Keeps the todos in [db], leaving the notifications of each change to [enqueueNotifications] in its transaction. */
class TodoRepositoryImpl(
    private val db: SqliteDatabases,
    private val enqueueNotifications: EnqueueNotifications,
) : TodoRepository {

    override fun findVisible(id: TodoId, viewer: Viewer): Todo? = db.read {
        toTodos(TodoTable.selectAll().where { (TodoTable.id eq id.value) and visibleTo(viewer) }).singleOrNull()
    }

    override fun findVisibleMatching(criteria: TodoCriteria): List<Todo> = db.read {
        toTodos(
            TodoTable.selectAll()
                .where(matching(criteria))
                .orderBy(
                    TodoTable.dueDate.isNull() to SortOrder.ASC,
                    TodoTable.dueDate to SortOrder.ASC,
                    TodoTable.createdAt to SortOrder.ASC,
                ),
        )
    }

    override fun findVisibleSubtree(id: TodoId, viewer: Viewer): List<Todo> = db.read {
        subtreeOf((TodoTable.id eq id.value) and visibleTo(viewer))
    }

    override fun findNextRoundSubtree(id: TodoId): List<Todo> = db.read { subtreeOf(TodoTable.previousId eq id.value) }

    override fun findVisibleSubtaskProgress(ids: Set<TodoId>, viewer: Viewer): Map<TodoId, SubtaskProgress> = db.read {
        val isDone = Case().When(TodoTable.status eq TodoStatus.DONE.name, intLiteral(1)).Else(intLiteral(0))
        val done = Sum(isDone, IntegerColumnType())
        val total = TodoTable.id.count()
        TodoTable.select(TodoTable.parentId, done, total)
            .where {
                (TodoTable.parentId inList ids.map(TodoId::value)) and
                    (TodoTable.status neq TodoStatus.CANCELED.name) and
                    visibleTo(viewer)
            }
            .groupBy(TodoTable.parentId)
            .associate {
                TodoId(checkNotNull(it[TodoTable.parentId])) to
                    SubtaskProgress(done = checkNotNull(it[done]), total = it[total].toInt())
            }
    }

    override fun findVisibleTitles(ids: Set<TodoId>, viewer: Viewer): Map<TodoId, String> = db.read {
        TodoTable.select(TodoTable.id, TodoTable.title)
            .where { (TodoTable.id inList ids.map(TodoId::value)) and visibleTo(viewer) }
            .associate { TodoId(it[TodoTable.id]) to it[TodoTable.title] }
    }

    override fun findDueUnreminded(day: LocalDate, reminder: DueReminder): List<Todo> = db.read {
        val remindedOn = remindedOnOf(reminder)
        toTodos(
            TodoTable.selectAll()
                .where {
                    (TodoTable.dueDate eq day.toString()) and
                        (TodoTable.status inList OPEN_STATUSES) and
                        (remindedOn.isNull() or (remindedOn neq day.toString()))
                }
                .orderBy(TodoTable.createdAt),
        )
    }

    override fun save(todo: Todo, notifications: List<Notification>, related: RelatedChanges): Todo = db.write {
        (listOf(todo) + related.saved).forEach(::store)
        deleteUnchanged(related.deleted)
        enqueueNotifications.enqueue(notifications)
        todo.copy(version = todo.version + 1)
    }

    override fun saveDueReminder(id: TodoId, day: LocalDate, reminder: DueReminder, notification: Notification) {
        db.write {
            TodoTable.update({ TodoTable.id eq id.value }) { it[remindedOnOf(reminder)] = day.toString() }
            enqueueNotifications.enqueue(listOf(notification))
        }
    }

    override fun saveNudge(id: TodoId, at: Instant, unlessNudgedAfter: Instant, notification: Notification) {
        db.write {
            val mayBeNudged = TodoTable.lastNudgedAt.isNull() or
                (TodoTable.lastNudgedAt lessEq unlessNudgedAfter.toEpochMilli())
            val nudged = TodoTable.update({ (TodoTable.id eq id.value) and mayBeNudged }) {
                it[lastNudgedAt] = at.toEpochMilli()
            }
            if (nudged == 0) throw TodoNudgeConflict(id)
            enqueueNotifications.enqueue(listOf(notification))
        }
    }

    override fun deleteSubtree(id: TodoId) {
        db.write {
            val path = pathWhere(TodoTable.id eq id.value) ?: return@write
            deletePath(id, path)
        }
    }

    /** The column that keeps the due day [reminder] was last given for. */
    private fun remindedOnOf(reminder: DueReminder): Column<String?> = when (reminder) {
        DueReminder.DUE -> TodoTable.dueRemindedOn
        DueReminder.OVERDUE -> TodoTable.overdueRemindedOn
    }

    /** The todo that meets [condition] followed by every subtask under it, or nothing when none does. */
    private fun subtreeOf(condition: Op<Boolean>): List<Todo> {
        val path = pathWhere(condition) ?: return emptyList()
        return toTodos(
            TodoTable.selectAll()
                .where { TodoTable.path like startingWith(path) }
                .orderBy(TodoTable.createdAt to SortOrder.ASC, TodoTable.path to SortOrder.ASC),
        )
    }

    private fun pathWhere(condition: Op<Boolean>): String? =
        TodoTable.select(TodoTable.path).where(condition).singleOrNull()?.get(TodoTable.path)

    /** Deletes the todo [id], which is at [path], and every subtask under it. */
    private fun deletePath(id: TodoId, path: String) {
        TodoAllowedUserTable.deleteWhere { TodoAllowedUserTable.todoId eq id.value }
        TodoTable.deleteWhere { TodoTable.path like startingWith(path) }
    }

    /** Deletes [subtree], or throws [TodoChangeConflict] when a todo in it was changed, added or deleted since. */
    private fun deleteUnchanged(subtree: List<Todo>) {
        val top = subtree.firstOrNull() ?: return
        val path = pathWhere(TodoTable.id eq top.id.value) ?: throw TodoChangeConflict(top.id)
        val storedVersions = TodoTable.select(TodoTable.id, TodoTable.version)
            .where { TodoTable.path like startingWith(path) }
            .associate { TodoId(it[TodoTable.id]) to it[TodoTable.version] }
        if (storedVersions != subtree.associate { it.id to it.version }) throw TodoChangeConflict(top.id)
        deletePath(top.id, path)
    }

    private fun store(todo: Todo) {
        if (todo.version == 0L) add(todo) else replace(todo)
        replaceAllowedUsers(todo)
    }

    private fun add(todo: Todo) {
        val path = when (val placement = todo.placement) {
            is TodoPlacement.TopLevel -> "/${todo.id.value}/"
            is TodoPlacement.Subtask -> pathOf(placement.parent) + "${todo.id.value}/"
        }
        TodoTable.insert {
            it[id] = todo.id.value
            it[householdId] = todo.household.value
            it[parentId] = (todo.placement as? TodoPlacement.Subtask)?.parent?.value
            it[rootId] = todo.root.value
            it[TodoTable.path] = path
            it[createdBy] = todo.createdBy.value
            it[createdAt] = todo.createdAt.toEpochMilli()
            it[previousId] = todo.previous?.value
            it.setContent(todo)
        }
    }

    /** Replaces the stored todo of [todo]'s version, or throws [TodoChangeConflict] when none is stored any more. */
    private fun replace(todo: Todo) {
        val updated = TodoTable.update({ (TodoTable.id eq todo.id.value) and (TodoTable.version eq todo.version) }) {
            it.setContent(todo)
        }
        if (updated == 0) throw TodoChangeConflict(todo.id)
    }

    /** Sets what a todo may change after it is created, and the version it is saved as. */
    private fun UpdateBuilder<*>.setContent(todo: Todo) {
        this[TodoTable.title] = todo.title
        this[TodoTable.description] = todo.description
        this[TodoTable.status] = todo.status.name
        this[TodoTable.priority] = todo.priority.name
        this[TodoTable.dueDate] = todo.due?.toString()
        this[TodoTable.assigneeId] = todo.assignee?.value
        this[TodoTable.completedAt] = todo.completedAt?.toEpochMilli()
        this[TodoTable.visibility] = (todo.placement as? TodoPlacement.TopLevel)?.access?.visibility?.name
        this[TodoTable.canceledWithParent] = todo.canceledWithParent
        this[TodoTable.version] = todo.version + 1
        setOccurrence(todo.occurrence)
    }

    private fun replaceAllowedUsers(todo: Todo) {
        val placement = todo.placement as? TodoPlacement.TopLevel ?: return
        TodoAllowedUserTable.deleteWhere { TodoAllowedUserTable.todoId eq todo.id.value }
        TodoAllowedUserTable.batchInsert(placement.access.allowedUserIds) { userId ->
            this[TodoAllowedUserTable.todoId] = todo.id.value
            this[TodoAllowedUserTable.userId] = userId
        }
    }

    private fun pathOf(id: TodoId): String =
        TodoTable.select(TodoTable.path).where { TodoTable.id eq id.value }.single()[TodoTable.path]

    /** The SQL condition of [criteria]; a criterion that is not given adds no condition. */
    private fun matching(criteria: TodoCriteria): Op<Boolean> =
        listOfNotNull(
            visibleTo(criteria.viewer),
            TodoTable.status inList criteria.statuses.map(TodoStatus::name),
            criteria.assignee?.let { TodoTable.assigneeId eq it.value },
            criteria.dueOnOrAfter?.let { TodoTable.dueDate greaterEq it.toString() },
            criteria.dueOnOrBefore?.let { TodoTable.dueDate lessEq it.toString() },
            criteria.titleContains?.let { TodoTable.title like containing(it) },
            if (criteria.topLevelOnly) TodoTable.parentId.isNull() else null,
        ).reduce(Op<Boolean>::and)

    /**
     * Todos [viewer] can see now, as [AccessControl.isVisibleTo] decides for the top-level todo each one sits under:
     * one of [viewer]'s household that is shared with the household or names [viewer]; none when [viewer] is in no
     * household.
     */
    private fun visibleTo(viewer: Viewer): Op<Boolean> =
        viewer.household?.let { household -> visibleIn(household, viewer.userId) } ?: Op.FALSE

    /** Todos of [household] whose top-level todo is shared with the household or names [viewer]. */
    private fun visibleIn(household: HouseholdId, viewer: UserId): Op<Boolean> =
        TodoTable.rootId inSubQuery TodoTable.select(TodoTable.id).where {
            TodoTable.parentId.isNull() and
                (TodoTable.householdId eq household.value) and
                (
                    (TodoTable.visibility eq Visibility.HOUSEHOLD.name) or
                        (TodoTable.id inSubQuery allowedTodoIdsOf(viewer))
                    )
        }

    private fun allowedTodoIdsOf(viewer: UserId): Query =
        TodoAllowedUserTable.select(TodoAllowedUserTable.todoId).where { TodoAllowedUserTable.userId eq viewer.value }

    /** The todos of [rows], with the members each restricted top-level one is shared with. */
    private fun toTodos(rows: Query): List<Todo> {
        val found = rows.toList()
        val allowed = allowedUsersOf(found.filter { it[TodoTable.visibility] == Visibility.RESTRICTED.name })
        return found.map { it.toTodo(allowed[it[TodoTable.id]].orEmpty()) }
    }

    private fun allowedUsersOf(rows: List<ResultRow>): Map<String, List<String>> {
        if (rows.isEmpty()) return emptyMap()
        return TodoAllowedUserTable.selectAll()
            .where { TodoAllowedUserTable.todoId inList rows.map { it[TodoTable.id] } }
            .map { it[TodoAllowedUserTable.todoId] to it[TodoAllowedUserTable.userId] }
            .groupBy({ it.first }, { it.second })
    }

    private fun ResultRow.toTodo(allowedUserIds: List<String>): Todo = Todo(
        id = TodoId(this[TodoTable.id]),
        household = HouseholdId(this[TodoTable.householdId]),
        placement = placement(allowedUserIds),
        title = this[TodoTable.title],
        description = this[TodoTable.description],
        status = TodoStatus.valueOf(this[TodoTable.status]),
        priority = TodoPriority.valueOf(this[TodoTable.priority]),
        due = this[TodoTable.dueDate]?.let(LocalDate::parse),
        assignee = this[TodoTable.assigneeId]?.let(::UserId),
        createdBy = UserId(this[TodoTable.createdBy]),
        createdAt = Instant.ofEpochMilli(this[TodoTable.createdAt]),
        completedAt = this[TodoTable.completedAt]?.let(Instant::ofEpochMilli),
        version = this[TodoTable.version],
        occurrence = toOccurrence(),
        previous = this[TodoTable.previousId]?.let(::TodoId),
        canceledWithParent = this[TodoTable.canceledWithParent],
    )

    private fun ResultRow.placement(allowedUserIds: List<String>): TodoPlacement =
        when (val parent = this[TodoTable.parentId]) {
            null -> TodoPlacement.TopLevel(
                AccessControl(Visibility.valueOf(checkNotNull(this[TodoTable.visibility])), allowedUserIds.toSet()),
            )
            else -> TodoPlacement.Subtask(TodoId(parent), TodoId(this[TodoTable.rootId]))
        }

    /** Matches text that starts with [prefix], with the wildcards in [prefix] taken literally. */
    private fun startingWith(prefix: String): LikePattern = LikePattern.ofLiteral(prefix, ESCAPE) + "%"

    /** Matches text that contains [part] anywhere, with the wildcards in [part] taken literally. */
    private fun containing(part: String): LikePattern =
        LikePattern("%", ESCAPE) + LikePattern.ofLiteral(part, ESCAPE) + "%"

    private companion object {
        const val ESCAPE = '\\'
        val OPEN_STATUSES = TodoStatus.entries.filter(TodoStatus::isOpen).map(TodoStatus::name)
    }
}
