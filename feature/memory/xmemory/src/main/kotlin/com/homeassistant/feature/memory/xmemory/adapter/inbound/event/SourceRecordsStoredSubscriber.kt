package com.homeassistant.feature.memory.xmemory.adapter.inbound.event

import com.homeassistant.feature.memory.xmemory.port.inbound.QueueSourceRecords
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStored
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStoredListener

/** Queues the source records sourceimport stores for Episode extraction with [queueSourceRecords]. */
class SourceRecordsStoredSubscriber(private val queueSourceRecords: QueueSourceRecords) : SourceRecordsStoredListener {
    override fun onStored(event: SourceRecordsStored) {
        queueSourceRecords.queue(event.recordIds)
    }
}