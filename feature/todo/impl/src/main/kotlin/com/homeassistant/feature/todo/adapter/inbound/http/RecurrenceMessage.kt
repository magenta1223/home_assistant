package com.homeassistant.feature.todo.adapter.inbound.http

import com.homeassistant.feature.todo.api.domain.Recurrence
import com.homeassistant.feature.todo.api.domain.RecurrenceFrequency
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
    is RecurrenceMessage.Daily -> Recurrence.Daily(interval)
    is RecurrenceMessage.Weekly -> Recurrence.Weekly(interval, daysOfWeek.toSet())
    is RecurrenceMessage.Monthly -> Recurrence.Monthly(interval, dayOfMonth)
    is RecurrenceMessage.Yearly -> Recurrence.Yearly(interval, MonthDay.of(month, dayOfMonth))
    is RecurrenceMessage.AfterCompletion -> Recurrence.AfterCompletion(frequency, interval)
}

/** This recurrence as an answer carries it. */
internal fun Recurrence.toMessage(): RecurrenceMessage = when (this) {
    is Recurrence.Daily -> RecurrenceMessage.Daily(interval)
    is Recurrence.Weekly -> RecurrenceMessage.Weekly(interval, daysOfWeek.sorted())
    is Recurrence.Monthly -> RecurrenceMessage.Monthly(interval, dayOfMonth)
    is Recurrence.Yearly -> RecurrenceMessage.Yearly(interval, day.monthValue, day.dayOfMonth)
    is Recurrence.AfterCompletion -> RecurrenceMessage.AfterCompletion(frequency, interval)
}
