package com.homeassistant.feature.todo.usecase

import com.homeassistant.feature.todo.api.domain.Recurrence
import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoChange
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPlacement
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.api.port.inbound.AssigneeCannotSeeTodoException
import com.homeassistant.feature.todo.api.port.inbound.InvalidTodoAccessException
import com.homeassistant.feature.todo.api.port.inbound.NewTodoPlacement
import com.homeassistant.feature.todo.api.port.inbound.TodoChangedConcurrentlyException
import com.homeassistant.feature.todo.api.port.inbound.TodoDraft
import com.homeassistant.feature.todo.api.port.inbound.TodoNotFoundException
import com.homeassistant.feature.todo.api.port.inbound.TodoSearch
import com.homeassistant.feature.todo.domain.DueReminder
import com.homeassistant.feature.todo.domain.Viewer
import com.homeassistant.feature.todo.port.outbound.HouseholdMembers
import com.homeassistant.feature.todo.port.outbound.PermissionPolicy
import com.homeassistant.feature.todo.port.outbound.RelatedChanges
import com.homeassistant.feature.todo.port.outbound.TodoChangeConflict
import com.homeassistant.feature.todo.port.outbound.TodoCriteria
import com.homeassistant.feature.todo.port.outbound.TodoRepository
import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TodosServiceTest {
    private val todos = InMemoryTodos(HOUSEHOLDS)
    private val toldOfTodos = mutableListOf<Set<UserId>>()
    private val service = TodosService(
        todos,
        HOUSEHOLDS,
        AdminsOnly(setOf(DONGHOON)),
        { topic, viewers -> if (topic == LiveUpdateTopic("todos")) toldOfTodos += viewers },
        ZoneId.of("Asia/Seoul"),
        Clock.fixed(NOW, ZoneOffset.UTC),
    )

    @Test
    fun `a todo shared with the household is seen by its members and by no one else`() {
        val todo = service.create(SEUNGMIN, topLevel("분리수거", AccessControl.HOUSEHOLD))

        assertEquals(listOf(todo), service.find(DONGHOON, TodoSearch()))
        assertTrue(service.find(GUEST, TodoSearch()).isEmpty())
        assertFailsWith<TodoNotFoundException> { service.findWithSubtasks(GUEST, todo.id) }
    }

    @Test
    fun `a restricted todo is seen only by the members it names`() {
        val todo = service.create(SEUNGMIN, topLevel("선물 준비", AccessControl.restricted(listOf(SEUNGMIN))))

        assertEquals(listOf(todo), service.find(SEUNGMIN, TodoSearch()))
        assertTrue(service.find(DONGHOON, TodoSearch()).isEmpty())
    }

    @Test
    fun `a subtask is seen by whoever can see its top-level todo`() {
        val top = service.create(SEUNGMIN, topLevel("이사", AccessControl.restricted(listOf(SEUNGMIN, DONGHOON))))
        val middle = service.create(DONGHOON, under(top.id, "짐 싸기"))
        val bottom = service.create(SEUNGMIN, under(middle.id, "옷장"))

        assertEquals(TodoPlacement.Subtask(middle.id, top.id), bottom.placement)
        assertEquals(listOf(top, middle, bottom), service.findWithSubtasks(DONGHOON, top.id))
        assertFailsWith<TodoNotFoundException> { service.create(GUEST, under(top.id, "남의 일")) }
    }

    @Test
    fun `a todo cannot be assigned to someone who cannot see it`() {
        val todo = service.create(SEUNGMIN, topLevel("선물 준비", AccessControl.restricted(listOf(SEUNGMIN))))

        assertFailsWith<AssigneeCannotSeeTodoException> {
            service.update(SEUNGMIN, todo.id, todo.version, listOf(TodoChange.Assign(DONGHOON)))
        }
        assertFailsWith<AssigneeCannotSeeTodoException> {
            service.create(SEUNGMIN, topLevel("청소", AccessControl.HOUSEHOLD).copy(assignee = GUEST))
        }
    }

    @Test
    fun `changes are made in order and completing records when`() {
        val todo = service.create(SEUNGMIN, topLevel("분리수거", AccessControl.HOUSEHOLD))

        val done = service.update(
            DONGHOON,
            todo.id,
            todo.version,
            listOf(TodoChange.Assign(DONGHOON), TodoChange.ChangeStatus(TodoStatus.DONE)),
        )

        assertEquals(DONGHOON, done.assignee)
        assertEquals(NOW, done.completedAt)
        assertEquals(listOf(done), service.find(SEUNGMIN, TodoSearch(statuses = setOf(TodoStatus.DONE))))
    }

    @Test
    fun `only the creator or an admin changes who can see a todo or deletes it`() {
        val todo = service.create(SEUNGMIN, topLevel("분리수거", AccessControl.HOUSEHOLD))
        val byOther = service.create(DONGHOON, topLevel("장보기", AccessControl.HOUSEHOLD))

        assertFailsWith<PermissionDeniedException> { service.delete(SEUNGMIN, byOther.id) }
        service.update(
            DONGHOON,
            todo.id,
            todo.version,
            listOf(TodoChange.ChangeAccess(AccessControl.restricted(listOf(DONGHOON, SEUNGMIN)))),
        )
        assertFailsWith<PermissionDeniedException> {
            service.update(SEUNGMIN, byOther.id, byOther.version, listOf(TodoChange.ChangeAccess(ONLY_SEUNGMIN)))
        }
        service.delete(SEUNGMIN, todo.id)

        assertEquals(listOf(byOther), service.find(SEUNGMIN, TodoSearch()))
    }

    @Test
    fun `access cannot be narrowed past someone assigned to a subtask`() {
        val top = service.create(SEUNGMIN, topLevel("이사", AccessControl.HOUSEHOLD))
        service.create(SEUNGMIN, under(top.id, "짐 싸기").copy(assignee = DONGHOON))

        assertFailsWith<AssigneeCannotSeeTodoException> {
            service.update(SEUNGMIN, top.id, top.version, listOf(TodoChange.ChangeAccess(ONLY_SEUNGMIN)))
        }
    }

    @Test
    fun `narrowing access and taking the todo from whoever could no longer see it are one change`() {
        val todo = service.create(SEUNGMIN, topLevel("선물 준비", AccessControl.HOUSEHOLD).copy(assignee = DONGHOON))

        val narrowed = service.update(
            SEUNGMIN,
            todo.id,
            todo.version,
            listOf(TodoChange.ChangeAccess(ONLY_SEUNGMIN), TodoChange.Assign(SEUNGMIN)),
        )

        assertEquals(TodoPlacement.TopLevel(ONLY_SEUNGMIN), narrowed.placement)
        assertEquals(SEUNGMIN, narrowed.assignee)
    }

    @Test
    fun `a refused access change leaves the other changes unmade`() {
        val todo = service.create(DONGHOON, topLevel("장보기", AccessControl.HOUSEHOLD))

        assertFailsWith<PermissionDeniedException> {
            service.update(
                SEUNGMIN,
                todo.id,
                todo.version,
                listOf(TodoChange.Rename("장보기 목록"), TodoChange.ChangeAccess(ONLY_SEUNGMIN)),
            )
        }

        assertEquals(listOf(todo), service.find(DONGHOON, TodoSearch()))
    }

    @Test
    fun `a subtask has no access of its own to change`() {
        val top = service.create(SEUNGMIN, topLevel("이사", AccessControl.HOUSEHOLD))
        val subtask = service.create(SEUNGMIN, under(top.id, "짐 싸기"))

        assertFailsWith<InvalidTodoAccessException> {
            service.update(SEUNGMIN, subtask.id, subtask.version, listOf(TodoChange.ChangeAccess(ONLY_SEUNGMIN)))
        }
    }

    @Test
    fun `a change decided on an older version does not overwrite what was changed meanwhile`() {
        val read = service.create(SEUNGMIN, topLevel("분리수거", AccessControl.HOUSEHOLD))
        val changedMeanwhile = service.update(DONGHOON, read.id, read.version, listOf(TodoChange.Rename("분리수거 하기")))

        assertFailsWith<TodoChangedConcurrentlyException> {
            service.update(SEUNGMIN, read.id, read.version, listOf(TodoChange.Rename("재활용")))
        }

        assertEquals(listOf(changedMeanwhile), service.find(SEUNGMIN, TodoSearch()))
    }

    @Test
    fun `a restricted todo must include its requester and only household members`() {
        assertFailsWith<InvalidTodoAccessException> {
            service.create(SEUNGMIN, topLevel("선물 준비", AccessControl.restricted(listOf(DONGHOON))))
        }
        assertFailsWith<InvalidTodoAccessException> {
            service.create(SEUNGMIN, topLevel("선물 준비", AccessControl.restricted(listOf(SEUNGMIN, GUEST))))
        }
    }

    @Test
    fun `a member handed a todo by someone else is notified, and no one is for a todo they took themselves`() {
        val todo = service.create(SEUNGMIN, topLevel("분리수거", AccessControl.HOUSEHOLD).copy(assignee = DONGHOON))
        val renamed = service.update(DONGHOON, todo.id, todo.version, listOf(TodoChange.Rename("분리수거 하기")))
        service.update(SEUNGMIN, todo.id, renamed.version, listOf(TodoChange.Assign(SEUNGMIN)))

        assertEquals(
            listOf(Notification(DONGHOON, "할 일이 맡겨졌어요", "분리수거", "/todo?id=${todo.id.value}")),
            todos.notifications,
        )
    }

    @Test
    fun `deleting a todo deletes its subtasks`() {
        val top = service.create(SEUNGMIN, topLevel("이사", AccessControl.HOUSEHOLD))
        val subtask = service.create(SEUNGMIN, under(top.id, "짐 싸기"))

        service.delete(SEUNGMIN, top.id)

        assertFailsWith<TodoNotFoundException> { service.findWithSubtasks(SEUNGMIN, subtask.id) }
    }

    @Test
    fun `a todo can be assigned only within the requester's household`() {
        assertEquals(listOf(DONGHOON, SEUNGMIN), service.findAssignableMembers(DONGHOON).map(RegisteredUser::userId))
    }

    @Test
    fun `finishing or canceling a repeating todo makes its next round, telling no one it was handed to them`() {
        val todo = service.create(SEUNGMIN, repeating("분리수거").copy(assignee = SEUNGMIN))

        val done = changeStatus(todo, TodoStatus.DONE, by = DONGHOON)

        val next = openTodos().single()
        assertEquals(DUE.plusDays(1), next.due)
        assertEquals(done.title, next.title)
        assertEquals(done.assignee, next.assignee)
        assertEquals(done.createdBy, next.createdBy)
        changeStatus(next, TodoStatus.CANCELED)
        assertEquals(DUE.plusDays(2), openTodos().single().due)
        assertEquals(listOf("만든 할 일이 완료됐어요"), todos.notifications.map(Notification::title))
    }

    @Test
    fun `the creator is told once that someone else finished their todo or its subtask`() {
        val top = service.create(SEUNGMIN, topLevel("이사", AccessControl.HOUSEHOLD))
        val subtask = service.create(SEUNGMIN, under(top.id, "짐 싸기"))

        changeStatus(changeStatus(subtask, TodoStatus.DONE, by = DONGHOON), TodoStatus.DONE, by = DONGHOON)
        changeStatus(top, TodoStatus.DONE, by = DONGHOON)

        assertEquals(
            listOf(subtask, top).map {
                Notification(SEUNGMIN, "만든 할 일이 완료됐어요", it.title, "/todo?id=${it.id.value}")
            },
            todos.notifications,
        )
    }

    @Test
    fun `no one is told of a todo that was canceled, that its creator finished or that its creator cannot see now`() {
        val canceled = service.create(SEUNGMIN, topLevel("이사", AccessControl.HOUSEHOLD))
        val finished = service.create(SEUNGMIN, topLevel("장보기", AccessControl.HOUSEHOLD))
        val hidden = service.create(SEUNGMIN, topLevel("선물 준비", AccessControl.HOUSEHOLD))
        val hiding = listOf(TodoChange.ChangeAccess(AccessControl.restricted(listOf(DONGHOON))))

        changeStatus(canceled, TodoStatus.CANCELED, by = DONGHOON)
        changeStatus(finished, TodoStatus.DONE)
        changeStatus(service.update(DONGHOON, hidden.id, hidden.version, hiding), TodoStatus.DONE, by = DONGHOON)

        assertTrue(todos.notifications.isEmpty())
    }

    @Test
    fun `the next round has the subtasks to do again as many days later, but for the canceled ones`() {
        val top = service.create(SEUNGMIN, repeating("청소"))
        val room = service.create(SEUNGMIN, under(top.id, "방").copy(due = DUE.minusDays(1)))
        val bed = service.create(SEUNGMIN, under(room.id, "침대"))
        val yard = service.create(SEUNGMIN, under(top.id, "마당"))
        service.create(SEUNGMIN, under(yard.id, "잔디"))
        changeStatus(bed, TodoStatus.DONE)
        changeStatus(yard, TodoStatus.CANCELED)

        changeStatus(top, TodoStatus.DONE)

        assertEquals(
            listOf("청소" to DUE.plusDays(1), "방" to DUE, "침대" to null),
            openTodos().map { it.title to it.due },
        )
        assertEquals(
            listOf(TodoStatus.DONE, TodoStatus.CANCELED, TodoStatus.DONE, TodoStatus.CANCELED, TodoStatus.CANCELED),
            service.findWithSubtasks(SEUNGMIN, top.id).map(Todo::status),
        )
    }

    @Test
    fun `reopening a round takes back its next one and the subtasks canceled with it only`() {
        val top = service.create(SEUNGMIN, repeating("청소"))
        service.create(SEUNGMIN, under(top.id, "방"))
        changeStatus(service.create(SEUNGMIN, under(top.id, "마당")), TodoStatus.CANCELED)
        val done = changeStatus(top, TodoStatus.DONE)

        changeStatus(done, TodoStatus.TODO)

        assertEquals(listOf("청소", "방"), openTodos().map(Todo::title))
        assertEquals(listOf("마당"), service.find(SEUNGMIN, TodoSearch(setOf(TodoStatus.CANCELED))).map(Todo::title))
    }

    @Test
    fun `reopening a round keeps a next one that was changed since, and closing it again makes no other`() {
        listOf<(Todo) -> Unit>(
            { service.update(SEUNGMIN, it.id, it.version, listOf(TodoChange.Rename("대청소"))) },
            { service.create(SEUNGMIN, under(it.id, "창문")) },
        ).forEach { change ->
            val done = changeStatus(service.create(SEUNGMIN, repeating("청소")), TodoStatus.DONE)
            val next = openTodos().single { it.previous == done.id }
            change(next)

            val reopened = changeStatus(done, TodoStatus.TODO)
            changeStatus(reopened, TodoStatus.DONE)

            assertEquals(listOf(next.id), openTodos().filter { it.previous == done.id }.map(Todo::id))
        }
    }

    @Test
    fun `a closed round turned from done to canceled, and a reopened subtask, leave the next round as it is`() {
        val top = service.create(SEUNGMIN, repeating("청소"))
        val room = changeStatus(service.create(SEUNGMIN, under(top.id, "방")), TodoStatus.DONE)
        val done = changeStatus(top, TodoStatus.DONE)
        val next = openTodos()

        changeStatus(done, TodoStatus.CANCELED)
        val reopened = changeStatus(room, TodoStatus.TODO)

        assertEquals(next.toSet() + reopened, openTodos().toSet())
    }

    @Test
    fun `the open pages of the household are told of a todo that was added, changed or deleted`() {
        val todo = service.create(SEUNGMIN, topLevel("분리수거", AccessControl.HOUSEHOLD))
        assertEquals(listOf(setOf(SEUNGMIN, DONGHOON)), toldOfTodos)

        service.update(DONGHOON, todo.id, todo.version, listOf(TodoChange.Rename("분리수거 하기")))
        assertEquals(2, toldOfTodos.size)

        service.delete(SEUNGMIN, todo.id)
        assertEquals(3, toldOfTodos.size)
    }

    @Test
    fun `whoever can no longer see a todo is told too, so that it leaves their page`() {
        val todo = service.create(SEUNGMIN, topLevel("선물 준비", AccessControl.HOUSEHOLD))

        service.update(SEUNGMIN, todo.id, todo.version, listOf(TodoChange.ChangeAccess(ONLY_SEUNGMIN)))

        assertEquals(setOf(SEUNGMIN, DONGHOON), toldOfTodos.last())
    }

    @Test
    fun `no page is told of a change that was refused`() {
        val todo = service.create(DONGHOON, topLevel("장보기", AccessControl.HOUSEHOLD))
        val toldBefore = toldOfTodos.toList()

        assertFailsWith<TodoChangedConcurrentlyException> {
            service.update(SEUNGMIN, todo.id, todo.version + 1, listOf(TodoChange.Rename("장보기 하기")))
        }
        assertFailsWith<PermissionDeniedException> { service.delete(SEUNGMIN, todo.id) }

        assertEquals(toldBefore, toldOfTodos)
    }

    private fun openTodos(): List<Todo> =
        service.find(SEUNGMIN, TodoSearch(setOf(TodoStatus.TODO, TodoStatus.IN_PROGRESS)))

    private fun changeStatus(todo: Todo, status: TodoStatus, by: UserId = SEUNGMIN): Todo =
        service.update(by, todo.id, todo.version, listOf(TodoChange.ChangeStatus(status)))

    /** A todo of the household that is due on [DUE] and every day after. */
    private fun repeating(title: String) =
        topLevel(title, AccessControl.HOUSEHOLD)
            .copy(due = DUE, recurrence = Recurrence.OnSchedule(RecurrenceSchedule.Daily(interval = 1)))

    private fun topLevel(title: String, access: AccessControl) = TodoDraft(title, NewTodoPlacement.TopLevel(access))

    private fun under(parent: TodoId, title: String) = TodoDraft(title, NewTodoPlacement.Under(parent))

    /**
     * Keeps todos, showing a viewer those of their household whose top-level todo's access lets them see it, and the
     * notifications left with them.
     */
    private class InMemoryTodos(private val households: Households) : TodoRepository {
        private val stored = linkedMapOf<TodoId, Todo>()
        val notifications = mutableListOf<Notification>()

        override fun findVisible(id: TodoId, viewer: Viewer): Todo? = stored[id]?.takeIf { isVisible(it, viewer) }

        override fun findVisibleMatching(criteria: TodoCriteria): List<Todo> =
            stored.values.filter { isVisible(it, criteria.viewer) && it.status in criteria.statuses }

        override fun findVisibleSubtree(id: TodoId, viewer: Viewer): List<Todo> {
            val top = findVisible(id, viewer) ?: return emptyList()
            return listOf(top) + stored.values.filter { it.placement is TodoPlacement.Subtask && isUnder(it, id) }
        }

        override fun findVisibleSubtaskProgress(ids: Set<TodoId>, viewer: Viewer): Map<TodoId, SubtaskProgress> =
            error("unused")

        override fun findVisibleTitles(ids: Set<TodoId>, viewer: Viewer): Map<TodoId, String> = error("unused")

        override fun findDueUnreminded(day: LocalDate, reminder: DueReminder): List<Todo> = error("unused")

        override fun findNextRoundSubtree(id: TodoId): List<Todo> {
            val next = stored.values.find { it.previous == id } ?: return emptyList()
            return listOf(next) + stored.values.filter { isUnder(it, next.id) }
        }

        override fun save(todo: Todo, notifications: List<Notification>, related: RelatedChanges): Todo {
            this.notifications += notifications
            related.saved.forEach(::store)
            related.deleted.forEach { stored.remove(it.id) }
            return store(todo)
        }

        private fun store(todo: Todo): Todo {
            if (todo.version != 0L && stored[todo.id]?.version != todo.version) throw TodoChangeConflict(todo.id)
            return todo.copy(version = todo.version + 1).also { stored[it.id] = it }
        }

        override fun saveDueReminder(id: TodoId, day: LocalDate, reminder: DueReminder, notification: Notification) =
            error("unused")

        override fun saveNudge(id: TodoId, at: Instant, unlessNudgedAfter: Instant, notification: Notification) =
            error("unused")

        override fun deleteSubtree(id: TodoId) {
            stored.values.filter { it.id == id || isUnder(it, id) }.map(Todo::id).forEach { stored.remove(it) }
        }

        private fun isUnder(todo: Todo, ancestor: TodoId): Boolean {
            val placement = todo.placement as? TodoPlacement.Subtask ?: return false
            return placement.parent == ancestor || stored[placement.parent]?.let { isUnder(it, ancestor) } == true
        }

        private fun isVisible(todo: Todo, viewer: Viewer): Boolean {
            val top = stored.getValue(todo.root).placement as TodoPlacement.TopLevel
            val members = households.findMembersOf(viewer.userId).mapTo(hashSetOf(), RegisteredUser::userId)
            return viewer.household == todo.household && top.access.isVisibleTo(viewer.userId, members)
        }
    }

    /** Two households, read as they are now. */
    private class Households(private val householdOf: Map<UserId, HouseholdId>) : HouseholdMembers {
        override fun findMembersOf(userId: UserId): List<RegisteredUser> {
            val household = householdOf[userId] ?: return emptyList()
            return householdOf.filterValues { it == household }.keys.map { RegisteredUser(it, it.value) }
        }

        override fun findHouseholdOf(userId: UserId): HouseholdId? = householdOf[userId]
    }

    private class AdminsOnly(private val admins: Set<UserId>) : PermissionPolicy {
        override fun canManageTodos(userId: UserId): Boolean = userId in admins
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-12-07T10:00:00Z")
        val DUE: LocalDate = LocalDate.of(2026, 12, 7)
        val DONGHOON = UserId("donghoon")
        val SEUNGMIN = UserId("seungmin")
        val GUEST = UserId("guest")
        val ONLY_SEUNGMIN = AccessControl.restricted(listOf(SEUNGMIN))
        val HOUSEHOLDS = Households(
            mapOf(
                DONGHOON to HouseholdId("home"),
                SEUNGMIN to HouseholdId("home"),
                GUEST to HouseholdId("other"),
            ),
        )
    }
}
