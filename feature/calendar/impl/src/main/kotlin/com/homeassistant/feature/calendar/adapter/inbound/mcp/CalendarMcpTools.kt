package com.homeassistant.feature.calendar.adapter.inbound.mcp

import com.homeassistant.feature.calendar.api.domain.CalendarEventDetails
import com.homeassistant.feature.calendar.api.domain.CalendarEventId
import com.homeassistant.feature.calendar.api.domain.EventRecurrence
import com.homeassistant.feature.calendar.api.domain.EventTime
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEventChangedConcurrentlyException
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEventNotFoundException
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEvents
import com.homeassistant.feature.calendar.api.port.inbound.InvalidCalendarEventAccessException
import com.homeassistant.feature.calendar.api.port.inbound.OccurrenceSearch
import com.homeassistant.feature.calendar.api.port.inbound.ParticipantCannotSeeEventException
import com.homeassistant.platform.llm.mcp.HOUSEHOLD
import com.homeassistant.platform.llm.mcp.ME
import com.homeassistant.platform.llm.mcp.McpToolProvider
import com.homeassistant.platform.llm.mcp.NamedMembers
import com.homeassistant.platform.llm.mcp.RECURRENCE_RULE_FORMAT
import com.homeassistant.platform.llm.mcp.recurrenceRuleOf
import com.homeassistant.platform.llm.mcp.string
import com.homeassistant.platform.llm.mcp.stringArgument
import com.homeassistant.platform.llm.mcp.textResult
import com.homeassistant.platform.llm.mcp.toolError
import com.homeassistant.sharedkernel.UserId
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.buildJsonObject
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The tools with which an agent finds, creates and changes household [events]. The agent names members by their display
 * names, resolved among the members [events] lets the user it answers for share events with. Deleting an event, leaving
 * out one occurrence and changing who can see one are left to the calendar page.
 */
class CalendarMcpTools(private val events: CalendarEvents) : McpToolProvider {
    /** Registers find_events, create_event and update_event on [server], working on the events [owner] can see. */
    override fun register(server: Server, owner: UserId) = with(server) {
        addFindEvents(owner)
        addCreateEvent(owner)
        addUpdateEvent(owner)
    }

    private fun Server.addFindEvents(owner: UserId) = addTool(
        name = "find_events",
        description = "Lists what is on the household's calendar from one day to another, as far as the user can see " +
            "it, by when it starts; an event that repeats has a line for each time. Todos are not among them. Each " +
            "line is id | title | when | place | participants | repeats | memo | version.",
        inputSchema = ToolSchema(
            properties = buildJsonObject {
                string(FROM, "The first day, as YYYY-MM-DD.")
                string(TO, "The last day, as YYYY-MM-DD, at most a year after the first.")
                string(PARTICIPANT, "Optional. Only events they take part in: $ME or a household member's name.")
            },
            required = listOf(FROM, TO),
        ),
        toolAnnotations = ToolAnnotations(readOnlyHint = true),
    ) { request ->
        answering {
            val members = membersOf(owner)
            occurrenceReport(events.findOccurrences(owner, request.occurrenceSearch(members)), members)
        }
    }

    private fun Server.addCreateEvent(owner: UserId) = addTool(
        name = "create_event",
        description = "Adds an event to the household's calendar, only when the user asks to. When they only mention " +
            "an appointment on a set day, ask whether to add it. Ask the user who may see it when they have not " +
            "said. Returns the created event as a find_events line.",
        inputSchema = ToolSchema(
            properties = buildJsonObject {
                string(TITLE, "What it is, in the user's language.")
                string(START, "$TIME_FORMAT For one that repeats, its first time, on a day the rule sets.")
                string(END, "$END_FORMAT When the user gave no end, an hour after the start or the same day.")
                string(
                    VISIBILITY,
                    "$HOUSEHOLD for the whole household, or comma-separated names of the members who may see it, the " +
                        "user among them.",
                )
                string(PARTICIPANTS, "Optional. $PARTICIPANTS_FORMAT")
                string(PLACE, "Optional. Where it is.")
                string(MEMO, "Optional. Details.")
                string(REPEAT, "Optional. How it repeats: $RECURRENCE_RULE_FORMAT.")
                string(REPEAT_UNTIL, "Optional, with $REPEAT. The last day it may start on, as YYYY-MM-DD.")
            },
            required = listOf(TITLE, START, END, VISIBILITY),
        ),
        toolAnnotations = ToolAnnotations(readOnlyHint = false, destructiveHint = false),
    ) { request ->
        answering {
            val members = membersOf(owner)
            "Created: " + eventLine(events.create(owner, request.newDetails(members)), members)
        }
    }

    private fun Server.addUpdateEvent(owner: UserId) = addTool(
        name = "update_event",
        description = "Changes an event the user can see, only when the user asks to, and returns it as a " +
            "find_events line. It changes every time of an event that repeats, past ones too. Never call it to " +
            "change or leave out only one of them: say that you cannot, and that the calendar page can leave out " +
            "one. Deleting an event and changing who can see it are done on that page too. Refused when someone " +
            "changed the event since that version: find it again and check the change still fits.",
        inputSchema = ToolSchema(
            properties = buildJsonObject {
                string(ID, "The event's id from find_events.")
                string(VERSION, "The event's version from find_events, as a number.")
                string(TITLE, "Optional. The new title.")
                string(
                    START,
                    "Optional, with $END. $TIME_FORMAT For one that repeats, when its first time is to be: keep the " +
                        "day find_events says it repeats from unless that is to change.",
                )
                string(
                    END,
                    "Optional, with $START, of that same time. $END_FORMAT Keep how long it lasts unless that is to " +
                        "change.",
                )
                string(PARTICIPANTS, "Optional. All who take part from now on, or $NONE. $PARTICIPANTS_FORMAT")
                string(PLACE, "Optional. The new place, or $NONE to clear it.")
                string(
                    MEMO,
                    "Optional. All of the new details, or $NONE to clear them. Write the line breaks find_events " +
                        "shows as \"$LINE_BREAK\" as line breaks again.",
                )
                string(
                    REPEAT,
                    "Optional. How it repeats from its start: $RECURRENCE_RULE_FORMAT. $NONE keeps only its first " +
                        "time and drops all others, past ones too; to stop it after a day, give $REPEAT_UNTIL instead.",
                )
                string(
                    REPEAT_UNTIL,
                    "Optional. The last day it may start on, as YYYY-MM-DD, to stop it after that; $NONE for no end.",
                )
            },
            required = listOf(ID, VERSION),
        ),
        toolAnnotations = ToolAnnotations(readOnlyHint = false, destructiveHint = false),
    ) { request ->
        answering {
            val members = membersOf(owner)
            val id = CalendarEventId(request.required(ID))
            val version = requireNotNull(request.required(VERSION).toLongOrNull()) { "$VERSION must be a number" }
            val details = request.changed(events.find(owner, id).details, members)
            eventLine(events.update(owner, id, version, details), members)
        }
    }

    private fun membersOf(owner: UserId) = NamedMembers(owner, events.findInvitableMembers(owner))
}

/** The text [lookup] returns, or a tool error telling the agent why the request was refused. */
private suspend fun answering(lookup: () -> String): CallToolResult =
    try {
        textResult(lookup)
    } catch (error: IllegalArgumentException) {
        toolError(error.message ?: "invalid arguments")
    } catch (_: DateTimeException) {
        toolError("days must be given as YYYY-MM-DD and times as YYYY-MM-DDTHH:MM")
    } catch (error: CalendarEventNotFoundException) {
        toolError(error.message ?: "event not found")
    } catch (error: InvalidCalendarEventAccessException) {
        toolError(error.message ?: "invalid visibility")
    } catch (error: ParticipantCannotSeeEventException) {
        toolError(error.message ?: "a participant cannot see the event")
    } catch (error: CalendarEventChangedConcurrentlyException) {
        toolError(error.message ?: "the event was changed meanwhile")
    }

private fun CallToolRequest.occurrenceSearch(members: NamedMembers) = OccurrenceSearch(
    from = LocalDate.parse(required(FROM)),
    to = LocalDate.parse(required(TO)),
    participant = stringArgument(PARTICIPANT)?.let(members::named),
)

private fun CallToolRequest.newDetails(members: NamedMembers) = CalendarEventDetails(
    title = required(TITLE),
    time = timeOf(required(START), required(END)),
    place = stringArgument(PLACE).orEmpty(),
    memo = stringArgument(MEMO).orEmpty(),
    participants = stringArgument(PARTICIPANTS)?.let(members::allNamed).orEmpty().toSet(),
    access = members.accessOf(
        requireNotNull(stringArgument(VISIBILITY)) { "$VISIBILITY is required: ask the user who may see it" },
    ),
    recurrence = recurrenceAfter(current = null),
)

/** [current] with what the arguments change. */
private fun CallToolRequest.changed(current: CalendarEventDetails, members: NamedMembers): CalendarEventDetails {
    val start = stringArgument(START)
    val end = stringArgument(END)
    require((start == null) == (end == null)) { "$START and $END are given together" }
    val changed = current.copy(
        title = stringArgument(TITLE) ?: current.title,
        time = if (start != null && end != null) timeOf(start, end) else current.time,
        place = stringArgument(PLACE)?.let(::textOrNone) ?: current.place,
        memo = stringArgument(MEMO)?.let(::textOrNone) ?: current.memo,
        participants = stringArgument(PARTICIPANTS)
            ?.let { if (it == NONE) emptySet() else members.allNamed(it).toSet() }
            ?: current.participants,
        recurrence = recurrenceAfter(current.recurrence),
    )
    require(changed != current) { "nothing to change" }
    return changed
}

/** How an event that repeats as [current], or does not when that is null, repeats with what the arguments change. */
private fun CallToolRequest.recurrenceAfter(current: EventRecurrence?): EventRecurrence? {
    val rule = stringArgument(REPEAT)
    val until = stringArgument(REPEAT_UNTIL)
    val schedule = when (rule) {
        null -> current?.schedule
        NONE -> null
        else -> recurrenceRuleOf(rule).toSchedule()
    }
    require(schedule != null || until == null) { "$REPEAT_UNTIL is given only for an event that repeats" }
    return schedule?.let {
        EventRecurrence(
            schedule = it,
            until = when (until) {
                null -> current?.until
                NONE -> null
                else -> LocalDate.parse(until)
            },
        )
    }
}

/** The time from [start] to [end], all day when they are days. */
private fun timeOf(start: String, end: String): EventTime =
    if (TIME_SEPARATOR in start) {
        EventTime.Timed(LocalDateTime.parse(start), LocalDateTime.parse(end))
    } else {
        EventTime.AllDay(LocalDate.parse(start), LocalDate.parse(end))
    }

private fun textOrNone(text: String): String = if (text == NONE) "" else text

private fun CallToolRequest.required(name: String): String =
    requireNotNull(stringArgument(name)) { "$name is required" }

private const val ID = "id"
private const val VERSION = "version"
private const val FROM = "from"
private const val TO = "to"
private const val PARTICIPANT = "participant"
private const val TITLE = "title"
private const val START = "start"
private const val END = "end"
private const val VISIBILITY = "visibility"
private const val PARTICIPANTS = "participants"
private const val PLACE = "place"
private const val MEMO = "memo"
private const val REPEAT = "repeat"
private const val REPEAT_UNTIL = "repeat_until"
private const val NONE = "none"
private const val TIME_SEPARATOR = 'T'
private const val TIME_FORMAT = "When it starts, as YYYY-MM-DDTHH:MM in the household's time zone, or its " +
    "first day as YYYY-MM-DD when it is all day."
private const val END_FORMAT = "When it ends, written like $START; its last day when it is all day."
private const val PARTICIPANTS_FORMAT = "Comma-separated names of the members who take part, $ME for the user; each " +
    "must be able to see it."
