package com.homeassistant.feature.memory.api.port.inbound

import com.homeassistant.feature.memory.api.domain.NewSourceRecord

/** Queues newly stored source records for Episode extraction. */
fun interface QueueSourceRecords {
    /** Queues [records] for Episode extraction; a record queued before is kept as it is. */
    fun queue(records: List<NewSourceRecord>)
}
