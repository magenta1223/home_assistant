package com.homeassistant.feature.todo.adapter.inbound.http

import com.homeassistant.feature.todo.api.domain.Recurrence
import com.homeassistant.sharedkernel.RecurrenceFrequency
import com.homeassistant.sharedkernel.RecurrenceSchedule
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.MonthDay

/** How a todo repeats as requests and answers carry it, told apart by its `type`. */
@Serializable
internal sealed interface RecurrenceMessage {
    @Serializable
    @SerialName("daily")
    data class Daily(val interval: Int) : RecurrenceMessage

    @Serializable
    @SerialName("weekly")
    data class Weekly(val interval: Int, val daysOfWeek: List<DayOfWeek>) : RecurrenceMessage

    @Serializable
    @SerialName("monthly")
    data class Monthly(val interval: Int, val dayOfMonth: Int) : RecurrenceMessage

    @Serializable
    @SerialName("yearly")
    data class Yearly(val interval: Int, val month: Int, val dayOfMonth: Int) : RecurrenceMessage

    @Serializable
    @SerialName("after-completion")
    data class AfterCompletion(val frequency: RecurrenceFrequency, val interval: Int) : RecurrenceMessage
}

/** The recurrence this message asks for. */
internal fun RecurrenceMessage.toRecurrence(): Recurrence = when (this) {
    is RecurrenceMessage.Daily -> Recurrence.OnSchedule(RecurrenceSchedule.Daily(interval))
    is RecurrenceMessage.Weekly -> Recurrence.OnSchedule(RecurrenceSchedule.Weekly(interval, daysOfWeek.toSet()))
    is RecurrenceMessage.Monthly -> Recurrence.OnSchedule(RecurrenceSchedule.Monthly(interval, dayOfMonth))
    is RecurrenceMessage.Yearly ->
        Recurrence.OnSchedule(RecurrenceSchedule.Yearly(interval, MonthDay.of(month, dayOfMonth)))
    is RecurrenceMessage.AfterCompletion -> Recurrence.AfterCompletion(frequency, interval)
}

/** This recurrence as an answer carries it. */
internal fun Recurrence.toMessage(): RecurrenceMessage = when (this) {
    is Recurrence.OnSchedule -> schedule.toMessage()
    is Recurrence.AfterCompletion -> RecurrenceMessage.AfterCompletion(frequency, interval)
}

private fun RecurrenceSchedule.toMessage(): RecurrenceMessage = when (this) {
    is RecurrenceSchedule.Daily -> RecurrenceMessage.Daily(interval)
    is RecurrenceSchedule.Weekly -> RecurrenceMessage.Weekly(interval, daysOfWeek.sorted())
    is RecurrenceSchedule.Monthly -> RecurrenceMessage.Monthly(interval, dayOfMonth)
    is RecurrenceSchedule.Yearly -> RecurrenceMessage.Yearly(interval, day.monthValue, day.dayOfMonth)
}
