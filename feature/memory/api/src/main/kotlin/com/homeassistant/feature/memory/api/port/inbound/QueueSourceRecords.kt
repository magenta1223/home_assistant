package com.homeassistant.feature.memory.api.port.inbound

/** Queues newly stored source records for Episode extraction. */
fun interface QueueSourceRecords {
    /** Queues the records [recordIds] for Episode extraction; a record queued before is kept as it is. */
    fun queue(recordIds: List<Int>)
}
