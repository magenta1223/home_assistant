package com.homeassistant.domain.todo

/** Identifies a todo. */
@JvmInline
value class TodoId(val value: String) {
    init {
        require(value.isNotBlank()) { "todoId is required" }
    }
}
