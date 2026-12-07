package com.homeassistant.application.port.inbound.todo

/** Reminds members of the todos due today. */
fun interface RemindDueTodos {
    /**
     * Once the day's reminder time has come, tells whoever is responsible for each open todo due today that it is due,
     * once per todo and due day.
     */
    fun remindDueToday()
}
