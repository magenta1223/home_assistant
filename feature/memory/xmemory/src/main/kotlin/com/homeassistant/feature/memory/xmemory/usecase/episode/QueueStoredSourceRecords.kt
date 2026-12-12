package com.homeassistant.feature.memory.xmemory.usecase.episode

import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStored
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStoredListener
import java.time.Clock

/** Queues the stored source records for Episode extraction; a record queued before is kept as it is. */
class QueueStoredSourceRecords(
    private val extractionQueue: EpisodeExtractionQueue,
    private val clock: Clock = Clock.systemUTC(),
) : SourceRecordsStoredListener {
    override fun onStored(event: SourceRecordsStored) {
        extractionQueue.addNew(event.records, clock.millis())
    }
}
