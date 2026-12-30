package com.homeassistant.feature.todo.usecase

import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoChange
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPlacement
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.api.domain.startingOn
import com.homeassistant.feature.todo.api.port.inbound.AssigneeCannotSeeTodoException
import com.homeassistant.feature.todo.api.port.inbound.InvalidTodoAccessException
import com.homeassistant.feature.todo.api.port.inbound.NewTodoPlacement
import com.homeassistant.feature.todo.api.port.inbound.TodoChangedConcurrentlyException
import com.homeassistant.feature.todo.api.port.inbound.TodoDraft
import com.homeassistant.feature.todo.api.port.inbound.TodoNotFoundException
import com.homeassistant.feature.todo.api.port.inbound.TodoSearch
import com.homeassistant.feature.todo.api.port.inbound.Todos
import com.homeassistant.feature.todo.collaborator.TodoNotifications
import com.homeassistant.feature.todo.collaborator.TodoRounds
import com.homeassistant.feature.todo.domain.Viewer
import com.homeassistant.feature.todo.port.outbound.HouseholdMembers
import com.homeassistant.feature.todo.port.outbound.PermissionPolicy
import com.homeassistant.feature.todo.port.outbound.RelatedChanges
import com.homeassistant.feature.todo.port.outbound.TodoChangeConflict
import com.homeassistant.feature.todo.port.outbound.TodoCriteria
import com.homeassistant.feature.todo.port.outbound.TodoRepository
import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserAccessDeniedException
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import java.time.Clock
import java.time.ZoneId

/**
 * Keeps the todos of each household in [todos], telling a member with a notification when someone else hands them a
 * todo or finishes one they created. Who is in a household is read from [householdMembers] when asked, and
 * [permissions] tells who may change the access of, or delete, todos they did not create. A todo is closed on the day
 * it is in [zone]. The household's open pages are told through [publishLiveUpdate] that todos changed, but not which.
 */
class TodosService(
    private val todos: TodoRepository,
    private val householdMembers: HouseholdMembers,
    private val permissions: PermissionPolicy,
    private val publishLiveUpdate: PublishLiveUpdate,
    zone: ZoneId,
    private val clock: Clock = Clock.systemUTC(),
) : Todos {
    private val rounds = TodoRounds(todos, zone)

    override fun create(requester: UserId, draft: TodoDraft): Todo {
        val todo = Todo(
            id = TodoId.next(),
            household = householdOf(requester),
            placement = placementOf(requester, draft.placement),
            title = draft.title.trim(),
            description = draft.description.trim(),
            status = TodoStatus.TODO,
            priority = draft.priority,
            due = draft.due,
            assignee = draft.assignee,
            createdBy = requester,
            createdAt = clock.instant(),
            completedAt = null,
            version = 0,
            occurrence = draft.recurrence?.startingOn(draft.due),
        )
        val members = memberIdsOf(requester)
        draft.assignee?.let { requireCanSee(it, accessOf(todo, requester), members) }
        return todos.save(todo, assignmentNotifications(todo, previousAssignee = null, requester))
            .also { publishLiveUpdate.publish(TODOS, members) }
    }

    override fun find(requester: UserId, search: TodoSearch): List<Todo> =
        todos.findVisibleMatching(
            TodoCriteria(
                viewer = viewerOf(requester),
                statuses = search.statuses,
                assignee = search.assignee,
                dueOnOrAfter = search.dueOnOrAfter,
                dueOnOrBefore = search.dueOnOrBefore,
                titleContains = search.titleContains,
                topLevelOnly = search.topLevelOnly,
            ),
        )

    override fun findWithSubtasks(requester: UserId, id: TodoId): List<Todo> =
        todos.findVisibleSubtree(id, viewerOf(requester)).ifEmpty { throw TodoNotFoundException(id) }

    override fun findSubtaskProgress(requester: UserId, ids: Set<TodoId>): Map<TodoId, SubtaskProgress> =
        todos.findVisibleSubtaskProgress(ids, viewerOf(requester))

    override fun findTitles(requester: UserId, ids: Set<TodoId>): Map<TodoId, String> =
        todos.findVisibleTitles(ids, viewerOf(requester))

    override fun update(requester: UserId, id: TodoId, expectedVersion: Long, changes: List<TodoChange>): Todo {
        val current = requireVisible(id, requester)
        if (current.version != expectedVersion) throw TodoChangedConcurrentlyException(id)
        changes.filterIsInstance<TodoChange.ChangeAccess>()
            .forEach { requireMayChangeAccess(requester, current, it.access) }
        val now = clock.instant()
        val changed = current.with(changes, now)
        val access = accessOf(changed, requester)
        val members = memberIdsOf(requester)
        assigneesAffected(requester, current, changed).forEach { requireCanSee(it, access, members) }
        return saveUnlessChangedMeanwhile(
            changed,
            assignmentNotifications(changed, current.assignee, requester) +
                completionNotifications(current, changed, requester, access, members),
            rounds.changesAfter(current, changed, viewerOf(requester), now),
        ).also { publishLiveUpdate.publish(TODOS, members) }
    }

    override fun delete(requester: UserId, id: TodoId) {
        requireMayManage(requester, requireVisible(id, requester))
        val members = memberIdsOf(requester)
        todos.deleteSubtree(id)
        publishLiveUpdate.publish(TODOS, members)
    }

    override fun findAssignableMembers(requester: UserId): List<RegisteredUser> = householdMembers.findMembersOf(requester)

    /** Where a todo created by [requester] with [placement] goes, checking they can see the todo it goes under. */
    private fun placementOf(requester: UserId, placement: NewTodoPlacement): TodoPlacement = when (placement) {
        is NewTodoPlacement.TopLevel -> {
            requireValidAccess(requester, placement.access, memberIdsOf(requester))
            TodoPlacement.TopLevel(placement.access)
        }
        is NewTodoPlacement.Under -> {
            val parent = requireVisible(placement.parent, requester)
            TodoPlacement.Subtask(parent.id, parent.root)
        }
    }

    /** The access that decides who can see [todo]: its own when it is top-level, else its top-level todo's. */
    private fun accessOf(todo: Todo, viewer: UserId): AccessControl = when (val placement = todo.placement) {
        is TodoPlacement.TopLevel -> placement.access
        is TodoPlacement.Subtask -> accessOf(requireVisible(placement.root, viewer), viewer)
    }

    private fun requireVisible(id: TodoId, viewer: UserId): Todo =
        todos.findVisible(id, viewerOf(viewer)) ?: throw TodoNotFoundException(id)

    /** A todo's access may be changed, and the todo deleted, by whoever created it and by those who manage todos. */
    private fun requireMayManage(requester: UserId, todo: Todo) {
        if (todo.createdBy != requester && !permissions.canManageTodos(requester)) {
            throw PermissionDeniedException()
        }
    }

    private fun requireMayChangeAccess(requester: UserId, todo: Todo, access: AccessControl) {
        requireMayManage(requester, todo)
        if (todo.placement !is TodoPlacement.TopLevel) {
            throw InvalidTodoAccessException("a subtask is seen by whoever can see its top-level todo")
        }
        requireValidAccess(requester, access, memberIdsOf(requester))
    }

    /**
     * Who must be able to see [changed] for it to replace [current]: its new assignee, or everyone assigned to it or to
     * a subtask under it when its access changed.
     */
    private fun assigneesAffected(requester: UserId, current: Todo, changed: Todo): Set<UserId> =
        if (changed.placement == current.placement) {
            setOfNotNull(changed.assignee.takeIf { it != current.assignee })
        } else {
            val subtasks = todos.findVisibleSubtree(current.id, viewerOf(requester)).drop(1)
            (subtasks + changed).mapNotNullTo(linkedSetOf(), Todo::assignee)
        }

    /** A restricted todo is seen only by members of [requester]'s household, [requester] among them. */
    private fun requireValidAccess(requester: UserId, access: AccessControl, members: Set<UserId>) {
        if (access.visibility == Visibility.HOUSEHOLD) return
        val allowed = access.allowedUserIds.mapTo(hashSetOf(), ::UserId)
        if (requester !in allowed) throw InvalidTodoAccessException("a restricted todo must include its requester")
        if (!members.containsAll(allowed)) {
            throw InvalidTodoAccessException("a restricted todo may include only household members")
        }
    }

    private fun requireCanSee(assignee: UserId, access: AccessControl, members: Set<UserId>) {
        if (!canSee(assignee, access, members)) throw AssigneeCannotSeeTodoException(assignee)
    }

    private fun canSee(userId: UserId, access: AccessControl, members: Set<UserId>): Boolean =
        userId in members && access.isVisibleTo(userId, members)

    private fun saveUnlessChangedMeanwhile(
        todo: Todo,
        notifications: List<Notification>,
        related: RelatedChanges,
    ): Todo =
        try {
            todos.save(todo, notifications, related)
        } catch (_: TodoChangeConflict) {
            throw TodoChangedConcurrentlyException(todo.id)
        }

    /** Tells the new assignee of [todo] it was handed to them, unless they took it themselves. */
    private fun assignmentNotifications(todo: Todo, previousAssignee: UserId?, requester: UserId): List<Notification> =
        listOfNotNull(
            todo.assignee
                ?.takeIf { it != previousAssignee && it != requester }
                ?.let { TodoNotifications.assigned(todo, it) },
        )

    /** Tells the creator that [changed] was done, unless they did it themselves or cannot see it now. */
    private fun completionNotifications(
        current: Todo,
        changed: Todo,
        requester: UserId,
        access: AccessControl,
        members: Set<UserId>,
    ): List<Notification> {
        val finished = changed.status == TodoStatus.DONE && current.status != TodoStatus.DONE
        val creatorIsToKnow = changed.createdBy != requester && canSee(changed.createdBy, access, members)
        return if (finished && creatorIsToKnow) listOf(TodoNotifications.completed(changed)) else emptyList()
    }

    /** [userId] reading todos as a member of the household they are in now. */
    private fun viewerOf(userId: UserId): Viewer = Viewer(userId, householdMembers.findHouseholdOf(userId))

    private fun householdOf(userId: UserId): HouseholdId =
        householdMembers.findHouseholdOf(userId) ?: throw UserAccessDeniedException()

    private fun memberIdsOf(userId: UserId): Set<UserId> =
        householdMembers.findMembersOf(userId).mapTo(hashSetOf(), RegisteredUser::userId)

    private companion object {
        val TODOS = LiveUpdateTopic("todos")
    }
}
