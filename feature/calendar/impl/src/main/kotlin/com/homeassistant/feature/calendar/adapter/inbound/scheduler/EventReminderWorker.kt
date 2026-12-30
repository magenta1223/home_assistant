package com.homeassistant.feature.calendar.adapter.inbound.scheduler

import com.homeassistant.feature.calendar.port.inbound.RemindUpcomingEvents
import com.homeassistant.platform.runtime.ScheduledWorker

/** Runs [RemindUpcomingEvents] every [intervalSeconds], so a reminder goes out within that long of its time. */
class EventReminderWorker(
    private val remindUpcomingEvents: RemindUpcomingEvents,
    intervalSeconds: Long = DEFAULT_INTERVAL_SECONDS,
) : ScheduledWorker("event-reminder", intervalSeconds) {
    override fun execute() {
        remindUpcomingEvents.remind()
    }

    private companion object {
        const val DEFAULT_INTERVAL_SECONDS = 60L
    }
}
