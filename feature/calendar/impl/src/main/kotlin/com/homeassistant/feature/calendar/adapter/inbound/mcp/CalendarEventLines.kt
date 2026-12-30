package com.homeassistant.feature.calendar.adapter.inbound.mcp

import com.homeassistant.feature.calendar.api.domain.CalendarEvent
import com.homeassistant.feature.calendar.api.domain.EventOccurrence
import com.homeassistant.feature.calendar.api.domain.EventRecurrence
import com.homeassistant.feature.calendar.api.domain.EventTime
import com.homeassistant.platform.llm.mcp.NamedMembers
import com.homeassistant.platform.llm.mcp.asRule

/** What a line break of a memo is written as, since an event takes one line. */
internal const val LINE_BREAK = " / "

/** [found] written for the agent: how many, then one line each. */
internal fun occurrenceReport(found: List<EventOccurrence>, members: NamedMembers): String = buildString {
    appendLine("${found.size} found.")
    found.take(MAX_LISTED).forEach { appendLine(occurrenceLine(it, members)) }
    if (found.size > MAX_LISTED) appendLine("(${found.size - MAX_LISTED} more not listed: ask for fewer days)")
}.trimEnd()

/** [event] written for the agent, at its first time when it repeats. */
internal fun eventLine(event: CalendarEvent, members: NamedMembers): String =
    occurrenceLine(EventOccurrence(event, event.details.time), members)

private fun occurrenceLine(occurrence: EventOccurrence, members: NamedMembers): String {
    val details = occurrence.event.details
    return listOf(
        occurrence.event.id.value,
        details.title,
        periodText(occurrence.time),
        details.place.ifEmpty { "no place" },
        details.participants.joinToString(transform = members::nameOf).ifEmpty { "no participants" },
        details.recurrence?.let { "repeats ${it.schedule.asRule()} from ${details.time.firstDay}${untilOf(it)}" }
            ?: "does not repeat",
        details.memo.lines().joinToString(LINE_BREAK).ifEmpty { "no memo" },
        "version ${occurrence.event.version}",
    ).joinToString(" | ", prefix = "- ")
}

/** From when to when [time] is, with the day of the week it starts on. */
private fun periodText(time: EventTime): String = when (time) {
    is EventTime.Timed -> "${time.firstDay.dayOfWeek} ${time.start} to ${time.end}"
    is EventTime.AllDay -> "${time.firstDay.dayOfWeek} all day ${time.firstDay} to ${time.lastDay}"
}

private fun untilOf(recurrence: EventRecurrence): String = recurrence.until?.let { " until $it" }.orEmpty()

private const val MAX_LISTED = 200
