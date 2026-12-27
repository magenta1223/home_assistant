package com.homeassistant.feature.todo.domain

/** What a member is told about a due day of an open todo, each once for that day. */
enum class DueReminder {
    /** That the todo is due, on that day. */
    DUE,

    /** That the todo is overdue, once that day is past. */
    OVERDUE,
}
