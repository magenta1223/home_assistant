package com.homeassistant.feature.todo.api.domain

/** How many of the subtasks directly under a todo are [done], out of the [total] that are not canceled. */
data class SubtaskProgress(
    val done: Int,
    val total: Int,
) {
    companion object {
        /** The progress of a todo with no subtask to do. */
        val NONE = SubtaskProgress(done = 0, total = 0)
    }
}
