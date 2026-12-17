package com.homeassistant.feature.todo.usecase

import com.homeassistant.feature.todo.collaborator.TodoNotifications
import com.homeassistant.feature.todo.port.inbound.RemindDueTodos
import com.homeassistant.feature.todo.port.outbound.TodoRepository
import java.time.Clock
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Reminds of the todos in [todos] due today in [zone], from [remindAt] that day. */
class RemindDueTodosService(
    private val todos: TodoRepository,
    private val zone: ZoneId,
    private val remindAt: LocalTime,
    private val clock: Clock = Clock.systemUTC(),
) : RemindDueTodos {

    override fun remindDueToday() {
        val now = ZonedDateTime.now(clock.withZone(zone))
        if (now.toLocalTime().isBefore(remindAt)) return
        val today = now.toLocalDate()
        todos.findDueUnreminded(today).forEach { todos.saveDueReminder(it.id, today, TodoNotifications.dueToday(it)) }
    }
}
