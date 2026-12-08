package com.homeassistant.feature.todo.api.domain

import com.homeassistant.sharedkernel.AccessControl

/** Where a todo sits in its tree, which also decides who can see it. */
sealed interface TodoPlacement {
    /** A todo with no parent; [access] decides who can see it and every subtask under it. */
    data class TopLevel(val access: AccessControl) : TodoPlacement

    /** A subtask of [parent], seen by whoever can see the top-level todo [root] it sits under. */
    data class Subtask(val parent: TodoId, val root: TodoId) : TodoPlacement
}
