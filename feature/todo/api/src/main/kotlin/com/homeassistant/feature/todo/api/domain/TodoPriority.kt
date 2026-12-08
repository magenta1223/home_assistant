package com.homeassistant.feature.todo.api.domain

/** How urgent a todo is, with Linear's levels. */
enum class TodoPriority {
    NONE,
    URGENT,
    HIGH,
    MEDIUM,
    LOW,
}
