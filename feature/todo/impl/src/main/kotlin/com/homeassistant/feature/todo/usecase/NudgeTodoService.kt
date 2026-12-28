package com.homeassistant.feature.todo.usecase

import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.port.inbound.TodoNotFoundException
import com.homeassistant.feature.todo.collaborator.TodoNotifications
import com.homeassistant.feature.todo.domain.Viewer
import com.homeassistant.feature.todo.port.inbound.NudgeTodo
import com.homeassistant.feature.todo.port.inbound.NudgeUnreachableException
import com.homeassistant.feature.todo.port.inbound.NudgedTooSoonException
import com.homeassistant.feature.todo.port.inbound.TodoNotNudgeableException
import com.homeassistant.feature.todo.port.outbound.HouseholdMembers
import com.homeassistant.feature.todo.port.outbound.NotificationReach
import com.homeassistant.feature.todo.port.outbound.TodoNudgeConflict
import com.homeassistant.feature.todo.port.outbound.TodoRepository
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Duration

/**
 * Nudges whoever is responsible for a todo in [todos], once per [COOLDOWN] for each todo. Who is in a household is read
 * from [householdMembers], and [notificationReach] tells whether the nudge would arrive.
 */
class NudgeTodoService(
    private val todos: TodoRepository,
    private val householdMembers: HouseholdMembers,
    private val notificationReach: NotificationReach,
    private val clock: Clock = Clock.systemUTC(),
) : NudgeTodo {

    override fun nudge(requester: UserId, id: TodoId) {
        val todo = findNudgeable(id, requester)
        if (!notificationReach.canReach(todo.responsible)) throw NudgeUnreachableException(id)
        saveUnlessNudgedJustNow(todo, requester)
    }

    /** The todo [id], which [requester] may nudge and whoever is responsible for it can see. */
    private fun findNudgeable(id: TodoId, requester: UserId): Todo {
        val todo = requireVisible(id, requester)
        val nudgeable = todo.canBeNudgedBy(requester) && findVisible(id, todo.responsible) != null
        return if (nudgeable) todo else throw TodoNotNudgeableException(id)
    }

    private fun requireVisible(id: TodoId, userId: UserId): Todo =
        findVisible(id, userId) ?: throw TodoNotFoundException(id)

    private fun findVisible(id: TodoId, userId: UserId): Todo? =
        todos.findVisible(id, Viewer(userId, householdMembers.findHouseholdOf(userId)))

    private fun nameOf(member: UserId): String =
        householdMembers.findMembersOf(member).first { it.userId == member }.displayName

    private fun saveUnlessNudgedJustNow(todo: Todo, nudger: UserId) {
        val now = clock.instant()
        try {
            todos.saveNudge(todo.id, now, now - COOLDOWN, TodoNotifications.nudged(todo, nameOf(nudger)))
        } catch (_: TodoNudgeConflict) {
            requireVisible(todo.id, nudger) // The conflict may also be that the todo was deleted meanwhile.
            throw NudgedTooSoonException(todo.id)
        }
    }

    private companion object {
        val COOLDOWN: Duration = Duration.ofSeconds(5)
    }
}
