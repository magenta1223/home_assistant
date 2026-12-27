package com.homeassistant.feature.todo.api.domain

import java.util.UUID

/** Identifies a todo. */
@JvmInline
value class TodoId(val value: String) {
    init {
        require(value.isNotBlank()) { "todoId is required" }
    }

    companion object {
        /** An id no todo has yet. */
        fun next(): TodoId = TodoId("todo-${UUID.randomUUID()}")
    }
}
