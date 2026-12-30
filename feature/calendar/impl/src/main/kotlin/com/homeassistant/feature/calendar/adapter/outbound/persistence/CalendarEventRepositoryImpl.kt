package com.homeassistant.feature.calendar.adapter.outbound.persistence

import com.homeassistant.feature.calendar.api.domain.CalendarEvent
import com.homeassistant.feature.calendar.api.domain.CalendarEventDetails
import com.homeassistant.feature.calendar.api.domain.CalendarEventId
import com.homeassistant.feature.calendar.api.domain.EventTime
import com.homeassistant.feature.calendar.domain.Viewer
import com.homeassistant.feature.calendar.port.outbound.CalendarEventChangeConflict
import com.homeassistant.feature.calendar.port.outbound.CalendarEventRepository
import com.homeassistant.feature.calendar.port.outbound.ReminderCandidate
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.api.port.inbound.EnqueueNotifications
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/** Keeps the calendar events in [db], leaving their reminders to [enqueueNotifications] in the same transaction. */
class CalendarEventRepositoryImpl(
    private val db: SqliteDatabases,
    private val enqueueNotifications: EnqueueNotifications,
) : CalendarEventRepository {

    override fun findVisible(id: CalendarEventId, viewer: Viewer): CalendarEvent? = db.read {
        toEvents(CalendarEventTable.selectAll().where { (CalendarEventTable.id eq id.value) and visibleTo(viewer) })
            .singleOrNull()
    }

    override fun findVisibleOverlapping(
        period: ClosedRange<LocalDate>,
        viewer: Viewer,
        participant: UserId?,
    ): List<CalendarEvent> = db.read {
        toEvents(
            CalendarEventTable.selectAll()
                .where { overlapping(period) and visibleTo(viewer) and withParticipant(participant) }
                .orderBy(CalendarEventTable.createdAt),
        )
    }

    override fun findReminderCandidates(period: ClosedRange<LocalDate>): List<ReminderCandidate> = db.read {
        val mayHaveOneToRemindOf = CalendarEventTable.repeatFrequency.isNotNull() or
            CalendarEventTable.remindedStart.isNull() or
            (CalendarEventTable.remindedStart neq CalendarEventTable.startsAt)
        val rows = CalendarEventTable.selectAll().where { overlapping(period) and mayHaveOneToRemindOf }.toList()
        val remindedStarts = rows.associate { it[CalendarEventTable.id] to it[CalendarEventTable.remindedStart] }
        toEvents(rows).map { ReminderCandidate(it, remindedStarts[it.id.value]?.let(LocalDateTime::parse)) }
    }

    override fun save(event: CalendarEvent): CalendarEvent = db.write {
        if (event.version == 0L) add(event) else replace(event)
        replaceRelated(event)
        event.copy(version = event.version + 1)
    }

    override fun saveReminder(id: CalendarEventId, occurrenceStart: LocalDateTime, notifications: List<Notification>) {
        db.write {
            CalendarEventTable.update({ CalendarEventTable.id eq id.value }) {
                it[remindedStart] = occurrenceStart.toString()
            }
            enqueueNotifications.enqueue(notifications)
        }
    }

    override fun delete(id: CalendarEventId) {
        db.write {
            deleteRelated(id)
            CalendarEventTable.deleteWhere { CalendarEventTable.id eq id.value }
        }
    }

    private fun add(event: CalendarEvent) {
        CalendarEventTable.insert {
            it[id] = event.id.value
            it[householdId] = event.household.value
            it[createdBy] = event.createdBy.value
            it[createdAt] = event.createdAt.toEpochMilli()
            it.setContent(event)
        }
    }

    /** Replaces the stored event of [event]'s version, or throws [CalendarEventChangeConflict] without one. */
    private fun replace(event: CalendarEvent) {
        val sameVersion = (CalendarEventTable.id eq event.id.value) and (CalendarEventTable.version eq event.version)
        val updated = CalendarEventTable.update({ sameVersion }) { it.setContent(event) }
        if (updated == 0) throw CalendarEventChangeConflict(event.id)
    }

    /** Sets what an event may change after it is created, and the version it is saved as. */
    private fun UpdateBuilder<*>.setContent(event: CalendarEvent) {
        val details = event.details
        this[CalendarEventTable.title] = details.title
        this[CalendarEventTable.place] = details.place
        this[CalendarEventTable.memo] = details.memo
        this[CalendarEventTable.visibility] = details.access.visibility.name
        this[CalendarEventTable.firstDay] = details.time.firstDay.toString()
        this[CalendarEventTable.lastDay] = event.lastDay?.toString()
        this[CalendarEventTable.version] = event.version + 1
        setTime(details.time)
        setRecurrence(details.recurrence)
    }

    private fun UpdateBuilder<*>.setTime(time: EventTime) {
        this[CalendarEventTable.allDay] = time is EventTime.AllDay
        this[CalendarEventTable.startsAt] = time.startsAt.toString()
        this[CalendarEventTable.endsAt] = when (time) {
            is EventTime.Timed -> time.end.toString()
            is EventTime.AllDay -> time.lastDay.atStartOfDay().toString()
        }
    }

    /** Stores who takes part in [event], who it is shared with, and the days it is left out on. */
    private fun replaceRelated(event: CalendarEvent) {
        deleteRelated(event.id)
        CalendarEventParticipantTable.batchInsert(event.details.participants) { participant ->
            this[CalendarEventParticipantTable.eventId] = event.id.value
            this[CalendarEventParticipantTable.userId] = participant.value
        }
        CalendarEventAllowedUserTable.batchInsert(event.details.access.allowedUserIds) { userId ->
            this[CalendarEventAllowedUserTable.eventId] = event.id.value
            this[CalendarEventAllowedUserTable.userId] = userId
        }
        CalendarEventExcludedDayTable.batchInsert(event.excludedDays) { day ->
            this[CalendarEventExcludedDayTable.eventId] = event.id.value
            this[CalendarEventExcludedDayTable.day] = day.toString()
        }
    }

    private fun deleteRelated(id: CalendarEventId) {
        CalendarEventParticipantTable.deleteWhere { CalendarEventParticipantTable.eventId eq id.value }
        CalendarEventAllowedUserTable.deleteWhere { CalendarEventAllowedUserTable.eventId eq id.value }
        CalendarEventExcludedDayTable.deleteWhere { CalendarEventExcludedDayTable.eventId eq id.value }
    }

    /** Events whose time from the first occurrence to the last shares a day with [period]. */
    private fun overlapping(period: ClosedRange<LocalDate>): Op<Boolean> =
        (CalendarEventTable.firstDay lessEq period.endInclusive.toString()) and
            (CalendarEventTable.lastDay.isNull() or (CalendarEventTable.lastDay greaterEq period.start.toString()))

    /**
     * Events [viewer] can see now, as [AccessControl.isVisibleTo] decides: those of [viewer]'s household that are
     * shared with the household or name [viewer]; none when [viewer] is in no household.
     */
    private fun visibleTo(viewer: Viewer): Op<Boolean> = viewer.household?.let { household ->
        val naming = CalendarEventAllowedUserTable.select(CalendarEventAllowedUserTable.eventId)
            .where { CalendarEventAllowedUserTable.userId eq viewer.userId.value }
        (CalendarEventTable.householdId eq household.value) and
            (
                (CalendarEventTable.visibility eq Visibility.HOUSEHOLD.name) or
                    (CalendarEventTable.id inSubQuery naming)
                )
    } ?: Op.FALSE

    /** Events [participant] takes part in, or every event when that is null. */
    private fun withParticipant(participant: UserId?): Op<Boolean> = participant?.let {
        CalendarEventTable.id inSubQuery
            CalendarEventParticipantTable.select(CalendarEventParticipantTable.eventId)
                .where { CalendarEventParticipantTable.userId eq it.value }
    } ?: Op.TRUE

    private fun toEvents(rows: Iterable<ResultRow>): List<CalendarEvent> {
        val found = rows.toList()
        val ids = found.map { it[CalendarEventTable.id] }
        val participants = CalendarEventParticipantTable
            .valuesByEvent(CalendarEventParticipantTable.eventId, CalendarEventParticipantTable.userId, ids)
        val allowedUsers = CalendarEventAllowedUserTable
            .valuesByEvent(CalendarEventAllowedUserTable.eventId, CalendarEventAllowedUserTable.userId, ids)
        val excludedDays = CalendarEventExcludedDayTable
            .valuesByEvent(CalendarEventExcludedDayTable.eventId, CalendarEventExcludedDayTable.day, ids)
        return found.map {
            val id = it[CalendarEventTable.id]
            it.toEvent(participants[id].orEmpty(), allowedUsers[id].orEmpty(), excludedDays[id].orEmpty())
        }
    }

    /** What this table keeps in [value] for each event in [ids]. */
    private fun Table.valuesByEvent(
        eventId: Column<String>,
        value: Column<String>,
        ids: List<String>,
    ): Map<String, List<String>> =
        select(eventId, value).where { eventId inList ids }.groupBy({ it[eventId] }, { it[value] })

    private fun ResultRow.toEvent(
        participants: List<String>,
        allowedUsers: List<String>,
        excludedDays: List<String>,
    ) = CalendarEvent(
        id = CalendarEventId(this[CalendarEventTable.id]),
        household = HouseholdId(this[CalendarEventTable.householdId]),
        details = CalendarEventDetails(
            title = this[CalendarEventTable.title],
            time = toTime(),
            place = this[CalendarEventTable.place],
            memo = this[CalendarEventTable.memo],
            participants = participants.mapTo(linkedSetOf(), ::UserId),
            access = AccessControl(
                Visibility.valueOf(this[CalendarEventTable.visibility]),
                allowedUsers.toSet(),
            ),
            recurrence = toRecurrence(),
        ),
        excludedDays = excludedDays.mapTo(linkedSetOf(), LocalDate::parse),
        createdBy = UserId(this[CalendarEventTable.createdBy]),
        createdAt = Instant.ofEpochMilli(this[CalendarEventTable.createdAt]),
        version = this[CalendarEventTable.version],
    )

    private fun ResultRow.toTime(): EventTime {
        val start = LocalDateTime.parse(this[CalendarEventTable.startsAt])
        val end = LocalDateTime.parse(this[CalendarEventTable.endsAt])
        return if (this[CalendarEventTable.allDay]) {
            EventTime.AllDay(start.toLocalDate(), end.toLocalDate())
        } else {
            EventTime.Timed(start, end)
        }
    }
}
