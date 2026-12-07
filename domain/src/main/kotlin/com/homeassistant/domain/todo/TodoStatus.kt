package com.homeassistant.domain.todo

/** Where a todo is in its workflow. Any status may follow any other. */
enum class TodoStatus {
    TODO,
    IN_PROGRESS,
    DONE,
    CANCELED,
}
