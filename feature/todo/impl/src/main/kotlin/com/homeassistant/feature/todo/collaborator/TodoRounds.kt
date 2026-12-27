package com.homeassistant.feature.todo.collaborator

import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPlacement
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.domain.Viewer
import com.homeassistant.feature.todo.port.outbound.RelatedChanges
import com.homeassistant.feature.todo.port.outbound.TodoRepository
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Takes a repeating todo of [todos] from round to round: closing one makes the next, and reopening it takes that back.
 * A todo is closed on the day it is in [zone].
 */
internal class TodoRounds(private val todos: TodoRepository, private val zone: ZoneId) {

    /** What has to change along with [current], which [viewer] can see, becoming [changed] [at] that moment. */
    fun changesAfter(current: Todo, changed: Todo, viewer: Viewer, at: Instant): RelatedChanges {
        val subtasks by lazy { todos.findVisibleSubtree(current.id, viewer).drop(1) }
        return when {
            current.placement is TodoPlacement.Subtask -> RelatedChanges()
            current.status.isOpen && !changed.status.isOpen && changed.occurrence != null ->
                RelatedChanges(saved = cancelOpen(subtasks) + nextRoundUnlessMade(changed, subtasks, at))
            !current.status.isOpen && changed.status.isOpen ->
                RelatedChanges(
                    saved = reopenCanceledWithParent(subtasks),
                    deleted = nextRoundAsMade(current.id, subtasks),
                )
            else -> RelatedChanges()
        }
    }

    private fun cancelOpen(subtasks: List<Todo>): List<Todo> =
        subtasks.filter { it.status.isOpen }.map(Todo::cancelWithParent)

    private fun reopenCanceledWithParent(subtasks: List<Todo>): List<Todo> =
        subtasks.filter(Todo::canceledWithParent).map(Todo::reopenWithParent)

    private fun nextRoundUnlessMade(closed: Todo, subtasks: List<Todo>, at: Instant): List<Todo> =
        if (todos.findNextRoundSubtree(closed.id).isEmpty()) nextRound(closed, subtasks, at) else emptyList()

    /** The round after [closed], followed by copies of its [subtasks] due as many days later as it is. */
    private fun nextRound(closed: Todo, subtasks: List<Todo>, at: Instant): List<Todo> {
        val due = checkNotNull(closed.due)
        val occurrence = checkNotNull(closed.occurrence).next(due, closedOn = at.atZone(zone).toLocalDate())
        val top = closed.toDoAgain(at).copy(due = occurrence.originalDue, occurrence = occurrence)
        val daysLater = ChronoUnit.DAYS.between(due, occurrence.originalDue)
        val copies = linkedMapOf(closed.id to top)
        repeated(closed.id, subtasks).forEachIndexed { index, subtask ->
            // Subtasks are listed by when they were added, so each copy is a moment later than the one before it.
            copies[subtask.id] = subtask.toDoAgain(at.plusMillis(index + 1L)).copy(
                placement = TodoPlacement.Subtask(copies.getValue(parentOf(subtask)).id, top.id),
                due = subtask.due?.plusDays(daysLater),
            )
        }
        return copies.values.toList()
    }

    /** The round made when the todo [id] was closed, when it is still what was made from [subtasks]; else nothing. */
    private fun nextRoundAsMade(id: TodoId, subtasks: List<Todo>): List<Todo> {
        val next = todos.findNextRoundSubtree(id)
        val madeFrom = listOf(id) + repeated(id, subtasks).map(Todo::id)
        return next.takeIf { it.map(Todo::previous) == madeFrom && it.all(::isAsMade) }.orEmpty()
    }

    /**
     * The [subtasks] of [top] that come back with it: all but those someone canceled and what is under them. A subtask
     * is added after its parent, so in [subtasks] too it comes after it.
     */
    private fun repeated(top: TodoId, subtasks: List<Todo>): List<Todo> {
        val dropped = subtasks.filter { it.status == TodoStatus.CANCELED && !it.canceledWithParent }.toSet()
        return (subtasks - dropped).fold(emptyList()) { kept, subtask ->
            val parent = parentOf(subtask)
            if (parent == top || kept.any { it.id == parent }) kept + subtask else kept
        }
    }

    private fun isAsMade(todo: Todo): Boolean = todo.version == VERSION_AS_MADE

    private fun parentOf(subtask: Todo): TodoId = (subtask.placement as TodoPlacement.Subtask).parent

    /** A new todo, added [at] that moment, with everything of this one still to do. */
    private fun Todo.toDoAgain(at: Instant): Todo = copy(
        id = TodoId.next(),
        status = TodoStatus.TODO,
        createdAt = at,
        completedAt = null,
        version = 0,
        previous = id,
        canceledWithParent = false,
    )

    private companion object {
        const val VERSION_AS_MADE = 1L
    }
}
