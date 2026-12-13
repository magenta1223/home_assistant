package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.api.domain.NewSourceRecord
import com.homeassistant.feature.memory.xmemory.domain.Viewer as MemoryViewer
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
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

/** The source records a test hands memory, as memory learns of them and reads them. */
internal class TestSourceRecords {
    private val records = mutableMapOf<Int, TestSourceRecord>()

    /** Records [content] as a new source record of [source] and returns it. */
    fun store(
        content: String,
        submittedBy: UserId = UserId("submitter"),
        access: AccessControl = AccessControl.HOUSEHOLD,
        household: HouseholdId = TEST_HOUSEHOLD,
        source: MemorySourceDescriptor = MemorySourceDescriptor("test", "source"),
        recordedAt: Long = 0,
    ): TestSourceRecord =
        TestSourceRecord(records.size + 1, source, submittedBy, household, recordedAt, content, access)
            .also { records[it.id] = it }

    /** The records [ids] as memory reads them. */
    fun memoryRecordsOf(ids: Collection<Int>): List<MemorySourceRecord> =
        ids.map(records::getValue).map { MemorySourceRecord(it.id, it.content, it.access, it.household) }

    /** Queues the records [ids] in [db] for Episode extraction, as the memory update does. */
    fun queueForExtraction(db: SqliteDatabases, ids: Collection<Int>) {
        EpisodeExtractionQueueRepository(db).addNew(
            ids.map(records::getValue).map { NewSourceRecord(it.id, it.source, it.submittedBy, it.recordedAt) },
            now = 0,
        )
    }
}

/** A source record of these tests: record [id] of [source] with its [content], submitter, household and access. */
internal data class TestSourceRecord(
    val id: Int,
    val source: MemorySourceDescriptor,
    val submittedBy: UserId,
    val household: HouseholdId,
    val recordedAt: Long,
    val content: String,
    val access: AccessControl,
)
