package com.homeassistant.feature.todo.api.domain

/** Identifies a todo. */
@JvmInline
value class TodoId(val value: String) {
    init {
        require(value.isNotBlank()) { "todoId is required" }
    }
}
