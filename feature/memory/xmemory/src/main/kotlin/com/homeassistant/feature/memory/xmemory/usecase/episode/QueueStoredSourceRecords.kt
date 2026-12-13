package com.homeassistant.feature.memory.xmemory.usecase.episode

import com.homeassistant.feature.memory.api.domain.NewSourceRecord
import com.homeassistant.feature.memory.api.port.inbound.QueueSourceRecords
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import java.time.Clock

/** Queues the stored source records for Episode extraction; a record queued before is kept as it is. */
class QueueStoredSourceRecords(
    private val extractionQueue: EpisodeExtractionQueue,
    private val clock: Clock = Clock.systemUTC(),
) : QueueSourceRecords {
    override fun queue(records: List<NewSourceRecord>) {
        extractionQueue.addNew(records, clock.millis())
    }
}
