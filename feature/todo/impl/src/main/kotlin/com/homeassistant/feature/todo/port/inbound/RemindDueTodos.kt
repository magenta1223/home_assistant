package com.homeassistant.feature.todo.port.inbound

/** Reminds members of the todos due today and of those that became overdue. */
fun interface RemindDueTodos {
    /**
     * Once the day's reminder time has come, tells whoever is responsible for each open todo due today that it is due,
     * and for each one due yesterday that it is overdue, once per todo and due day. Todos due before that are left out.
     */
    fun remindDueAndOverdue()
}
