package com.homeassistant.feature.calendar.adapter.outbound.persistence

import org.jetbrains.exposed.v1.core.Table

internal object CalendarEventTable : Table("calendar_events") {
    val id = text("id")
    val householdId = text("household_id")
    val title = text("title")
    val allDay = bool("all_day")
    val startsAt = text("starts_at")
    val endsAt = text("ends_at")
    val place = text("place")
    val memo = text("memo")
    val visibility = text("visibility")
    val repeatFrequency = text("repeat_frequency").nullable()
    val repeatInterval = long("repeat_interval").nullable()
    val repeatDaysOfWeek = text("repeat_days_of_week").nullable()
    val repeatDayOfMonth = long("repeat_day_of_month").nullable()
    val repeatMonth = long("repeat_month").nullable()
    val repeatUntil = text("repeat_until").nullable()
    val firstDay = text("first_day")
    val lastDay = text("last_day").nullable()
    val remindedStart = text("reminded_start").nullable()
    val createdBy = text("created_by")
    val createdAt = long("created_at")
    val version = long("version")
    override val primaryKey = PrimaryKey(id)

    init {
        index(false, householdId, firstDay)
    }
}

internal object CalendarEventParticipantTable : Table("calendar_event_participants") {
    val eventId = text("event_id")
    val userId = text("user_id")
    override val primaryKey = PrimaryKey(eventId, userId)
}

internal object CalendarEventAllowedUserTable : Table("calendar_event_allowed_users") {
    val eventId = text("event_id")
    val userId = text("user_id")
    override val primaryKey = PrimaryKey(eventId, userId)
}

internal object CalendarEventExcludedDayTable : Table("calendar_event_excluded_days") {
    val eventId = text("event_id")
    val day = text("day")
    override val primaryKey = PrimaryKey(eventId, day)
}
