package com.homeassistant.feature.todo.usecase

import com.homeassistant.feature.todo.collaborator.TodoNotifications
import com.homeassistant.feature.todo.domain.DueReminder
import com.homeassistant.feature.todo.port.inbound.RemindDueTodos
import com.homeassistant.feature.todo.port.outbound.TodoRepository
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Reminds of the todos in [todos] due today or yesterday in [zone], from [remindAt] that day. */
class RemindDueTodosService(
    private val todos: TodoRepository,
    private val zone: ZoneId,
    private val remindAt: LocalTime,
    private val clock: Clock = Clock.systemUTC(),
) : RemindDueTodos {

    override fun remindDueAndOverdue() {
        val now = ZonedDateTime.now(clock.withZone(zone))
        if (now.toLocalTime().isBefore(remindAt)) return
        val today = now.toLocalDate()
        remind(DueReminder.DUE, today)
        remind(DueReminder.OVERDUE, today.minusDays(1))
    }

    /** Gives [reminder] for each open todo due on [day] it was not given for yet. */
    private fun remind(reminder: DueReminder, day: LocalDate) {
        todos.findDueUnreminded(day, reminder)
            .forEach { todos.saveDueReminder(it.id, day, reminder, TodoNotifications.due(it, reminder)) }
    }
}
