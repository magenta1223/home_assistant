package com.homeassistant.adapter.outbound.persistence.repo.todo

import com.homeassistant.adapter.outbound.persistence.repo.RepositoryFactory
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.domain.access.AccessControl
import com.homeassistant.domain.household.HouseholdId
import com.homeassistant.domain.household.HouseholdRole
import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.todo.Todo
import com.homeassistant.domain.todo.TodoId
import com.homeassistant.domain.todo.TodoPlacement
import com.homeassistant.domain.todo.TodoPriority
import com.homeassistant.domain.todo.TodoStatus
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.todo.port.outbound.TodoChangeConflict
import com.homeassistant.feature.todo.port.outbound.TodoCriteria
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TodoRepositoryTest {
    @Test
    fun `a todo shared with the household is found by its members only`() = withStores { stores ->
        val saved = stores.todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD))

        assertEquals(1, saved.version)
        assertEquals(saved, stores.todos.findVisible(saved.id, SEUNGMIN))
        assertNull(stores.todos.findVisible(saved.id, GUEST))
    }

    @Test
    fun `a restricted todo and its subtasks are found only by the members it names`() = withStores { stores ->
        val top = stores.todos.save(topLevel("todo-1", AccessControl.restricted(listOf(DONGHOON))))
        val subtask = stores.todos.save(subtask("todo-2", parent = top.id, root = top.id))

        assertEquals(listOf(top, subtask), stores.todos.findVisibleSubtree(top.id, DONGHOON))
        assertTrue(stores.todos.findVisibleSubtree(top.id, SEUNGMIN).isEmpty())
        assertNull(stores.todos.findVisible(subtask.id, SEUNGMIN))
    }

    @Test
    fun `a subtree holds every level under the todo and nothing beside it`() = withStores { stores ->
        val top = stores.todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD))
        val middle = stores.todos.save(subtask("todo-2", parent = top.id, root = top.id))
        val bottom = stores.todos.save(subtask("todo-3", parent = middle.id, root = top.id))
        stores.todos.save(subtask("todo-4", parent = top.id, root = top.id))

        assertEquals(listOf(middle, bottom), stores.todos.findVisibleSubtree(middle.id, SEUNGMIN))
    }

    @Test
    fun `todos are matched by status, assignee, due day and title, the soonest due first`() = withStores { stores ->
        val later = stores.todos.save(
            topLevel("todo-1", AccessControl.HOUSEHOLD).copy(title = "장보기", due = LocalDate.of(2026, 12, 9), assignee = SEUNGMIN),
        )
        val sooner = stores.todos.save(
            topLevel("todo-2", AccessControl.HOUSEHOLD).copy(title = "장보기 목록", due = LocalDate.of(2026, 12, 8), assignee = SEUNGMIN),
        )
        stores.todos.save(topLevel("todo-3", AccessControl.HOUSEHOLD).copy(title = "장보기 100%", assignee = DONGHOON))

        assertEquals(
            listOf(sooner, later),
            stores.todos.findVisibleMatching(
                TodoCriteria(
                    reader = DONGHOON,
                    statuses = setOf(TodoStatus.TODO),
                    assignee = SEUNGMIN,
                    dueOnOrBefore = LocalDate.of(2026, 12, 9),
                    titleContains = "장보기",
                ),
            ),
        )
        assertTrue(
            stores.todos.findVisibleMatching(TodoCriteria(DONGHOON, setOf(TodoStatus.TODO), titleContains = "_")).isEmpty(),
        )
    }

    @Test
    fun `saving a todo read before someone else saved it is refused`() = withStores { stores ->
        val read = stores.todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD))
        stores.todos.save(read.copy(title = "먼저 고침"))

        assertFailsWith<TodoChangeConflict> { stores.todos.save(read.copy(title = "나중에 고침")) }
        assertEquals("먼저 고침", stores.todos.findVisible(read.id, DONGHOON)?.title)
    }

    @Test
    fun `narrowing who can see a todo is stored`() = withStores { stores ->
        val saved = stores.todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD))

        stores.todos.save(saved.copy(placement = TodoPlacement.TopLevel(AccessControl.restricted(listOf(DONGHOON)))))

        assertNull(stores.todos.findVisible(saved.id, SEUNGMIN))
    }

    @Test
    fun `deleting a todo deletes its subtree only`() = withStores { stores ->
        val top = stores.todos.save(topLevel("todo-1", AccessControl.HOUSEHOLD))
        val middle = stores.todos.save(subtask("todo-2", parent = top.id, root = top.id))
        stores.todos.save(subtask("todo-3", parent = middle.id, root = top.id))

        stores.todos.deleteSubtree(middle.id)

        assertEquals(listOf(top), stores.todos.findVisibleSubtree(top.id, DONGHOON))
    }

    private fun topLevel(id: String, access: AccessControl) = Todo(
        id = TodoId(id),
        household = HOME,
        placement = TodoPlacement.TopLevel(access),
        title = "분리수거",
        description = "",
        status = TodoStatus.TODO,
        priority = TodoPriority.NONE,
        due = null,
        assignee = null,
        createdBy = DONGHOON,
        createdAt = CREATED,
        completedAt = null,
        version = 0,
    )

    private fun subtask(id: String, parent: TodoId, root: TodoId) =
        topLevel(id, AccessControl.HOUSEHOLD).copy(placement = TodoPlacement.Subtask(parent, root))

    private fun withStores(test: (RepositoryStores) -> Unit) {
        val path = Files.createTempFile("todos", ".db")
        try {
            val stores = RepositoryFactory.create(path.toString())
            stores.households.save(HouseholdMembership(HOME, DONGHOON, 1, HouseholdRole.ADMIN))
            stores.households.save(HouseholdMembership(HOME, SEUNGMIN, 2, HouseholdRole.MEMBER))
            stores.households.save(HouseholdMembership(OTHER_HOME, GUEST, 3, HouseholdRole.ADMIN))
            test(stores)
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val HOME = HouseholdId("home")
        val OTHER_HOME = HouseholdId("other")
        val DONGHOON = UserId("donghoon")
        val SEUNGMIN = UserId("seungmin")
        val GUEST = UserId("guest")
        val CREATED: Instant = Instant.parse("2026-12-07T00:00:00Z")
    }
}
