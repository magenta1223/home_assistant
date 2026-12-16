package com.homeassistant.feature.memory.xmemory.usecase.episode

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionClaim
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.source.SourceRecordContents
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.ClaimWindow
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class QueueStoredSourceRecordsTest {
    @Test
    fun `the stored records are read and queued for extraction as of now`() {
        val queue = RecordingQueue()
        val sourceRecords = object : SourceRecordContents {
            override fun findByIds(ids: Collection<Int>) = ids.map(::record)
        }

        QueueStoredSourceRecords(sourceRecords, queue, Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC)).queue(listOf(1, 2))

        assertEquals(listOf(listOf(record(1), record(2)) to NOW), queue.added)
    }

    private class RecordingQueue : EpisodeExtractionQueue {
        val added = mutableListOf<Pair<List<MemorySourceRecord>, Long>>()

        override fun addNew(records: List<MemorySourceRecord>, now: Long) {
            added += records to now
        }

        override fun claimNext(now: Long, window: ClaimWindow): EpisodeExtractionClaim? =
            error("queuing never claims")

        override fun markExtracted(recordIds: List<Int>, now: Long) = error("queuing never marks records extracted")

        override fun markFailed(claimId: String, error: String, now: Long): Boolean = error("queuing never fails a claim")
    }

    private companion object {
        const val NOW = 1_000L

        fun record(id: Int) = MemorySourceRecord(
            id = id,
            content = "message $id",
            access = AccessControl.HOUSEHOLD,
            household = HouseholdId("household-1"),
            source = MemorySourceDescriptor("test", "chat"),
            submittedBy = UserId("member"),
            recordedAt = NOW,
        )
    }
}
