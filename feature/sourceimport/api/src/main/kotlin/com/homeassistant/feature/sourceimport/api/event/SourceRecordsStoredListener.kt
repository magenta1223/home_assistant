package com.homeassistant.feature.sourceimport.api.event

/** Reacts to [SourceRecordsStored]; sourceimport calls every registered listener and knows none of them. */
fun interface SourceRecordsStoredListener {
    /** Handles [event]; the same event may arrive again after a failure, so handling it twice must change nothing. */
    fun onStored(event: SourceRecordsStored)
}
