package com.homeassistant.feature.todo.usecase

import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPlacement
import com.homeassistant.feature.todo.api.domain.TodoPriority
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.api.port.inbound.TodoNotFoundException
import com.homeassistant.feature.todo.domain.DueReminder
import com.homeassistant.feature.todo.domain.Viewer
import com.homeassistant.feature.todo.port.inbound.NudgeUnreachableException
import com.homeassistant.feature.todo.port.inbound.NudgedTooSoonException
import com.homeassistant.feature.todo.port.inbound.TodoNotNudgeableException
import com.homeassistant.feature.todo.port.outbound.HouseholdMembers
import com.homeassistant.feature.todo.port.outbound.RelatedChanges
import com.homeassistant.feature.todo.port.outbound.TodoCriteria
import com.homeassistant.feature.todo.port.outbound.TodoNudgeConflict
import com.homeassistant.feature.todo.port.outbound.TodoRepository
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NudgeTodoServiceTest {
    @Test
    fun `the assignee, or else the creator, is told who nudged them`() {
        assertEquals(listOf(nudgeOf(ASSIGNED, to = SEUNGMIN)), nudged(ASSIGNED, by = JIWOO))
        assertEquals(listOf(nudgeOf(UNASSIGNED, to = DONGHOON)), nudged(UNASSIGNED, by = JIWOO))
    }

    @Test
    fun `a todo the nudger cannot see is not found`() {
        assertRefused<TodoNotFoundException>(ASSIGNED, by = GUEST)
    }

    @Test
    fun `a closed todo and one's own are not nudged`() {
        assertRefused<TodoNotNudgeableException>(ASSIGNED.copy(status = TodoStatus.CANCELED), by = JIWOO)
        assertRefused<TodoNotNudgeableException>(ASSIGNED, by = SEUNGMIN)
    }

    @Test
    fun `an assignee who left the household is not nudged`() {
        assertRefused<TodoNotNudgeableException>(ASSIGNED.copy(assignee = GUEST), by = JIWOO)
    }

    @Test
    fun `a creator the todo is no longer shared with is not nudged`() {
        val narrowed = UNASSIGNED.copy(
            placement = TodoPlacement.TopLevel(AccessControl.restricted(listOf(SEUNGMIN, JIWOO))),
        )

        assertRefused<TodoNotNudgeableException>(narrowed, by = JIWOO)
    }

    @Test
    fun `a todo deleted while it is nudged is not found`() {
        val todos = DeletedMeanwhile(OneTodo(ASSIGNED))

        assertFailsWith<TodoNotFoundException> { serviceAt(NOW, todos).nudge(JIWOO, ASSIGNED.id) }
    }

    @Test
    fun `someone who receives notifications on no device is not nudged`() {
        assertRefused<NudgeUnreachableException>(ASSIGNED.copy(assignee = JIWOO), by = SEUNGMIN)
    }

    @Test
    fun `a todo is nudged once in five seconds, whoever nudges it`() {
        val todos = OneTodo(ASSIGNED)

        serviceAt(NOW, todos).nudge(JIWOO, ASSIGNED.id)
        assertFailsWith<NudgedTooSoonException> { serviceAt(NOW.plusSeconds(4), todos).nudge(DONGHOON, ASSIGNED.id) }
        serviceAt(NOW.plusSeconds(5), todos).nudge(DONGHOON, ASSIGNED.id)

        assertEquals(2, todos.notifications.size)
    }

    private fun nudged(todo: Todo, by: UserId): List<Notification> {
        val todos = OneTodo(todo)
        serviceAt(NOW, todos).nudge(by, todo.id)
        return todos.notifications
    }

    private inline fun <reified T : Throwable> assertRefused(todo: Todo, by: UserId) {
        val todos = OneTodo(todo)
        assertFailsWith<T> { serviceAt(NOW, todos).nudge(by, todo.id) }
        assertTrue(todos.notifications.isEmpty())
    }

    /** Every member but [JIWOO] receives notifications. */
    private fun serviceAt(time: Instant, todos: TodoRepository) =
        NudgeTodoService(todos, Home, { it != JIWOO }, Clock.fixed(time, ZoneOffset.UTC))

    private fun nudgeOf(todo: Todo, to: UserId) =
        Notification(to, "지우님이 재촉했어요", todo.title, "/todo?id=${todo.id.value}")

    /** Holds the top-level [todo], seen by those its access names, and the notifications of its nudges. */
    private class OneTodo(private val todo: Todo) : TodoRepository {
        private val access = (todo.placement as TodoPlacement.TopLevel).access
        val notifications = mutableListOf<Notification>()
        private var lastNudgedAt = Instant.MIN

        override fun findVisible(id: TodoId, viewer: Viewer): Todo? =
            todo.takeIf { viewer.household == it.household && access.isVisibleTo(viewer.userId, Home.memberIds) }

        override fun saveNudge(id: TodoId, at: Instant, unlessNudgedAfter: Instant, notification: Notification) {
            if (lastNudgedAt > unlessNudgedAfter) throw TodoNudgeConflict(id)
            lastNudgedAt = at
            notifications += notification
        }

        override fun findVisibleMatching(criteria: TodoCriteria): List<Todo> = error("unused")
        override fun findVisibleSubtree(id: TodoId, viewer: Viewer): List<Todo> = error("unused")
        override fun findVisibleSubtaskProgress(ids: Set<TodoId>, viewer: Viewer): Map<TodoId, SubtaskProgress> =
            error("unused")
        override fun findVisibleTitles(ids: Set<TodoId>, viewer: Viewer): Map<TodoId, String> = error("unused")
        override fun findNextRoundSubtree(id: TodoId): List<Todo> = error("unused")
        override fun findDueUnreminded(day: LocalDate, reminder: DueReminder): List<Todo> = error("unused")
        override fun save(todo: Todo, notifications: List<Notification>, related: RelatedChanges): Todo =
            error("unused")
        override fun saveDueReminder(id: TodoId, day: LocalDate, reminder: DueReminder, notification: Notification) =
            error("unused")
        override fun deleteSubtree(id: TodoId) = error("unused")
    }

    /** Holds the todo of [stored] until it is nudged, when it turns out to be deleted. */
    private class DeletedMeanwhile(private val stored: OneTodo) : TodoRepository by stored {
        private var deleted = false

        override fun findVisible(id: TodoId, viewer: Viewer): Todo? =
            if (deleted) null else stored.findVisible(id, viewer)

        override fun saveNudge(id: TodoId, at: Instant, unlessNudgedAfter: Instant, notification: Notification) {
            deleted = true
            throw TodoNudgeConflict(id)
        }
    }

    /** One household of three; [GUEST] is in none. */
    private object Home : HouseholdMembers {
        private val members =
            listOf(RegisteredUser(DONGHOON, "동훈"), RegisteredUser(SEUNGMIN, "승민"), RegisteredUser(JIWOO, "지우"))
        val memberIds = members.mapTo(hashSetOf(), RegisteredUser::userId)

        override fun findMembersOf(userId: UserId): List<RegisteredUser> =
            if (findHouseholdOf(userId) == null) emptyList() else members

        override fun findHouseholdOf(userId: UserId): HouseholdId? =
            HOME.takeIf { userId in memberIds }
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-12-28T10:00:00Z")
        val HOME = HouseholdId("home")
        val DONGHOON = UserId("donghoon")
        val SEUNGMIN = UserId("seungmin")
        val JIWOO = UserId("jiwoo")
        val GUEST = UserId("guest")
        val ASSIGNED = Todo(
            id = TodoId("todo-1"),
            household = HOME,
            placement = TodoPlacement.TopLevel(AccessControl.HOUSEHOLD),
            title = "분리수거",
            description = "",
            status = TodoStatus.TODO,
            priority = TodoPriority.NONE,
            due = null,
            assignee = SEUNGMIN,
            createdBy = DONGHOON,
            createdAt = NOW,
            completedAt = null,
            version = 1,
        )
        val UNASSIGNED = ASSIGNED.copy(assignee = null)
    }
}
