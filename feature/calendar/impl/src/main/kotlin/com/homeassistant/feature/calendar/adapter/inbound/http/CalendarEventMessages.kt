package com.homeassistant.feature.calendar.adapter.inbound.http

import com.homeassistant.feature.calendar.api.domain.CalendarEvent
import com.homeassistant.feature.calendar.api.domain.CalendarEventDetails
import com.homeassistant.feature.calendar.api.domain.EventOccurrence
import com.homeassistant.feature.calendar.api.domain.EventRecurrence
import com.homeassistant.feature.calendar.api.domain.EventTime
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.RecurrenceSchedule
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.MonthDay

/** What an event is about, as requests and answers carry it. */
@Serializable
internal data class EventDetailsMessage(
    val title: String,
    val time: EventTimeMessage,
    val place: String = "",
    val memo: String = "",
    val participantIds: List<String> = emptyList(),
    val access: EventAccessMessage,
    val recurrence: EventRecurrenceMessage? = null,
)

/** When an event is, told apart by its `type`: local date times without an offset, or days. */
@Serializable
internal sealed interface EventTimeMessage {
    @Serializable
    @SerialName("timed")
    data class Timed(val start: String, val end: String) : EventTimeMessage

    @Serializable
    @SerialName("all-day")
    data class AllDay(val firstDay: String, val lastDay: String) : EventTimeMessage
}

@Serializable
internal data class EventAccessMessage(val visibility: Visibility, val allowedUserIds: List<String> = emptyList())

@Serializable
internal data class EventRecurrenceMessage(val schedule: ScheduleMessage, val until: String? = null)

/** The days an event comes back on, told apart by its `type`. */
@Serializable
internal sealed interface ScheduleMessage {
    @Serializable
    @SerialName("daily")
    data class Daily(val interval: Int) : ScheduleMessage

    @Serializable
    @SerialName("weekly")
    data class Weekly(val interval: Int, val daysOfWeek: List<DayOfWeek>) : ScheduleMessage

    @Serializable
    @SerialName("monthly")
    data class Monthly(val interval: Int, val dayOfMonth: Int) : ScheduleMessage

    @Serializable
    @SerialName("yearly")
    data class Yearly(val interval: Int, val month: Int, val dayOfMonth: Int) : ScheduleMessage
}

@Serializable
internal data class EventResponse(
    val id: String,
    val details: EventDetailsMessage,
    val createdBy: String,
    val version: Long,
)

@Serializable
internal data class OccurrencesResponse(val occurrences: List<OccurrenceResponse>)

/** One time [event] takes place; the time in its details is that of the first one. */
@Serializable
internal data class OccurrenceResponse(val time: EventTimeMessage, val event: EventResponse)

/** The details this message describes. */
internal fun EventDetailsMessage.toDetails() = CalendarEventDetails(
    title = title,
    time = time.toTime(),
    place = place,
    memo = memo,
    participants = participantIds.mapTo(linkedSetOf(), ::UserId),
    access = AccessControl(access.visibility, access.allowedUserIds.toSet()),
    recurrence = recurrence?.let { EventRecurrence(it.schedule.toSchedule(), it.until?.let(LocalDate::parse)) },
)

/** This event as an answer carries it. */
internal fun CalendarEvent.toResponse() = EventResponse(id.value, details.toMessage(), createdBy.value, version)

/** This occurrence as an answer carries it. */
internal fun EventOccurrence.toResponse() = OccurrenceResponse(time.toMessage(), event.toResponse())

private fun EventTimeMessage.toTime(): EventTime = when (this) {
    is EventTimeMessage.Timed -> EventTime.Timed(LocalDateTime.parse(start), LocalDateTime.parse(end))
    is EventTimeMessage.AllDay -> EventTime.AllDay(LocalDate.parse(firstDay), LocalDate.parse(lastDay))
}

private fun ScheduleMessage.toSchedule(): RecurrenceSchedule = when (this) {
    is ScheduleMessage.Daily -> RecurrenceSchedule.Daily(interval)
    is ScheduleMessage.Weekly -> RecurrenceSchedule.Weekly(interval, daysOfWeek.toSet())
    is ScheduleMessage.Monthly -> RecurrenceSchedule.Monthly(interval, dayOfMonth)
    is ScheduleMessage.Yearly -> RecurrenceSchedule.Yearly(interval, MonthDay.of(month, dayOfMonth))
}

private fun CalendarEventDetails.toMessage() = EventDetailsMessage(
    title = title,
    time = time.toMessage(),
    place = place,
    memo = memo,
    participantIds = participants.map(UserId::value),
    access = EventAccessMessage(access.visibility, access.allowedUserIds.toList()),
    recurrence = recurrence?.let { EventRecurrenceMessage(it.schedule.toMessage(), it.until?.toString()) },
)

private fun EventTime.toMessage(): EventTimeMessage = when (this) {
    is EventTime.Timed -> EventTimeMessage.Timed(start.toString(), end.toString())
    is EventTime.AllDay -> EventTimeMessage.AllDay(firstDay.toString(), lastDay.toString())
}

private fun RecurrenceSchedule.toMessage(): ScheduleMessage = when (this) {
    is RecurrenceSchedule.Daily -> ScheduleMessage.Daily(interval)
    is RecurrenceSchedule.Weekly -> ScheduleMessage.Weekly(interval, daysOfWeek.sorted())
    is RecurrenceSchedule.Monthly -> ScheduleMessage.Monthly(interval, dayOfMonth)
    is RecurrenceSchedule.Yearly -> ScheduleMessage.Yearly(interval, day.monthValue, day.dayOfMonth)
}
