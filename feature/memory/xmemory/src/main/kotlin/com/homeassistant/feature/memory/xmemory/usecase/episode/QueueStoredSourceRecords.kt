package com.homeassistant.feature.memory.xmemory.usecase.episode

import com.homeassistant.feature.memory.xmemory.port.inbound.QueueSourceRecords
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.source.SourceRecordContents
import java.time.Clock

/**
 * Reads the stored source records from [sourceRecords] and queues them in [extractionQueue] for Episode extraction; a
 * record queued before is kept as it is.
 */
class QueueStoredSourceRecords(
    private val sourceRecords: SourceRecordContents,
    private val extractionQueue: EpisodeExtractionQueue,
    private val clock: Clock = Clock.systemUTC(),
) : QueueSourceRecords {
    override fun queue(recordIds: List<Int>) {
        extractionQueue.addNew(sourceRecords.findByIds(recordIds), clock.millis())
    }
}
