package com.homeassistant.feature.memory.xmemory.usecase.episode

import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionClaim
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.StoredSourceRecord
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStored
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class QueueStoredSourceRecordsTest {
    @Test
    fun `announced records are queued for extraction as of now`() {
        val queue = RecordingQueue()
        val records = listOf(record(1), record(2))

        QueueStoredSourceRecords(queue, Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC))
            .onStored(SourceRecordsStored(records))

        assertEquals(listOf(records to NOW), queue.added)
    }

    private class RecordingQueue : EpisodeExtractionQueue {
        val added = mutableListOf<Pair<List<StoredSourceRecord>, Long>>()

        override fun addNew(records: List<StoredSourceRecord>, now: Long) {
            added += records to now
        }

        override fun claimNext(now: Long, retryBefore: Long, staleProcessingBefore: Long, maxAttempts: Int): EpisodeExtractionClaim? =
            error("queuing never claims")

        override fun markFailed(claimId: String, error: String, now: Long): Boolean = error("queuing never fails a claim")
    }

    private companion object {
        const val NOW = 1_000L

        fun record(id: Int) = StoredSourceRecord(
            id, SourceDescriptor("test", "chat"), UserId("member"), HouseholdId("household-1"), NOW, "message $id", AccessControl.HOUSEHOLD,
        )
    }
}
