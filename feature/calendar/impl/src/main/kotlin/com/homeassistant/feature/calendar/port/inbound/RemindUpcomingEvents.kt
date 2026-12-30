package com.homeassistant.feature.calendar.port.inbound

/** Reminds members of the events about to take place. */
fun interface RemindUpcomingEvents {
    /**
     * Reminds of each occurrence that starts soon, or is today when it is all day, once for each time it starts at.
     * The reminder goes to those who take part, or to the event's creator when nobody does, but not to anyone who can
     * no longer see the event.
     */
    fun remind()
}
