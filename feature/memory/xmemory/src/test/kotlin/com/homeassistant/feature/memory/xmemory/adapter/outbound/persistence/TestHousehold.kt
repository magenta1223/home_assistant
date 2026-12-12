package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.xmemory.domain.Viewer as MemoryViewer
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.StoredSourceRecord
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/** The household the records of these tests are written in. */
internal val TEST_HOUSEHOLD = HouseholdId("household-1")

/** [userId] viewing memory as a member of [TEST_HOUSEHOLD]. */
internal fun householdMemberViewer(userId: UserId): MemoryViewer = MemoryViewer(userId, TEST_HOUSEHOLD)

/** [userId] viewing memory while in no household. */
internal fun outsiderViewer(userId: UserId): MemoryViewer = MemoryViewer(userId, null)

/** The source records a test hands memory, as sourceimport announces them through its api. */
internal class TestSourceRecords {
    private val records = mutableMapOf<Int, StoredSourceRecord>()

    /** Records [content] as a new source record of [source] and returns it. */
    fun store(
        content: String,
        submittedBy: UserId = UserId("submitter"),
        access: AccessControl = AccessControl.HOUSEHOLD,
        household: HouseholdId = TEST_HOUSEHOLD,
        source: SourceDescriptor = SourceDescriptor("test", "source"),
        recordedAt: Long = 0,
    ): StoredSourceRecord =
        StoredSourceRecord(records.size + 1, source, submittedBy, household, recordedAt, content, access)
            .also { records[it.id] = it }

    /** The records [ids] as memory reads them. */
    fun memoryRecordsOf(ids: Collection<Int>): List<MemorySourceRecord> =
        ids.map(records::getValue).map { MemorySourceRecord(it.id, it.content, it.access, it.household) }

    /** Queues the records [ids] in [db] for Episode extraction, as the memory update does. */
    fun queueForExtraction(db: SqliteDatabases, ids: Collection<Int>) {
        EpisodeExtractionQueueRepository(db).addNew(ids.map(records::getValue), now = 0)
    }
}
