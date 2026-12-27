package com.homeassistant.feature.todo.api.domain

/** Where a todo is in its workflow. Any status may follow any other. */
enum class TodoStatus {
    TODO,
    IN_PROGRESS,
    DONE,
    CANCELED,
    ;

    /** Whether there is still something to do. */
    val isOpen: Boolean
        get() = this == TODO || this == IN_PROGRESS
}
