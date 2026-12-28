package com.homeassistant.feature.todo.port.inbound

import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.port.inbound.TodoNotFoundException
import com.homeassistant.sharedkernel.UserId

/** Lets a member press whoever is responsible for a todo to do it. */
fun interface NudgeTodo {
    /**
     * Tells whoever is responsible for the todo [id] with a notification that [requester] presses them to do it. The
     * todo itself is not changed.
     *
     * @throws TodoNotFoundException when [requester] cannot see [id]
     * @throws TodoNotNudgeableException when [Todo.canBeNudgedBy] refuses [requester], or whoever is responsible can no
     *   longer see the todo
     * @throws NudgeUnreachableException when whoever is responsible has no device that receives notifications
     * @throws NudgedTooSoonException when anyone nudged the todo a moment ago
     */
    fun nudge(requester: UserId, id: TodoId)
}

/** There is no one to press to do the todo: it is closed, the requester's own to do, or hidden from who is to do it. */
class TodoNotNudgeableException(id: TodoId) : RuntimeException("the todo cannot be nudged: ${id.value}")

/** Whoever is responsible for the todo receives notifications on no device. */
class NudgeUnreachableException(id: TodoId) :
    RuntimeException("whoever is responsible for the todo receives no notifications: ${id.value}")

/** The todo was nudged too recently to be nudged again. */
class NudgedTooSoonException(id: TodoId) : RuntimeException("the todo was nudged a moment ago: ${id.value}")
