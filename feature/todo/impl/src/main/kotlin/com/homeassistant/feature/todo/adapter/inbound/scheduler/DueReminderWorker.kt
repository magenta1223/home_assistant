package com.homeassistant.feature.todo.adapter.inbound.scheduler

import com.homeassistant.feature.todo.port.inbound.RemindDueTodos
import com.homeassistant.platform.runtime.ScheduledWorker

/** Runs [RemindDueTodos] every [intervalSeconds], so a day's reminders go out within that long of their time. */
class DueReminderWorker(
    private val remindDueTodos: RemindDueTodos,
    intervalSeconds: Long = DEFAULT_INTERVAL_SECONDS,
) : ScheduledWorker("due-reminder", intervalSeconds) {
    override fun execute() {
        remindDueTodos.remindDueAndOverdue()
    }

    private companion object {
        const val DEFAULT_INTERVAL_SECONDS = 300L
    }
}
