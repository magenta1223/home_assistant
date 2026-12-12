package com.homeassistant.adapter.outbound.persistence.repo

import com.homeassistant.adapter.outbound.persistence.repo.identity.HouseholdRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode.EpisodeExtractionQueueRepository
import com.homeassistant.adapter.outbound.persistence.repo.source.SourceRecordRepositoryImpl
import com.homeassistant.feature.memory.xmemory.domain.Viewer as MemoryViewer
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordRepository
import com.homeassistant.feature.todo.domain.Viewer as TodoViewer
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/** The household the records of these tests are written in. */
internal val TEST_HOUSEHOLD = HouseholdId("household-1")

/** [userId] viewing todos as a member of the household stored for them now, as the use cases read it. */
internal fun RepositoryStores.todoViewerOf(userId: UserId): TodoViewer =
    TodoViewer(userId, households.findMembershipOf(userId)?.householdId)

/** [userId] viewing memory as a member of the household stored for them now, as the use cases read it. */
internal fun RepositoryStores.memoryViewerOf(userId: UserId): MemoryViewer =
    MemoryViewer(userId, households.findMembershipOf(userId)?.householdId)

/** [userId] viewing memory as a member of the household stored for them in [this] database now. */
internal fun SqliteDatabases.memoryViewerOf(userId: UserId): MemoryViewer =
    MemoryViewer(userId, HouseholdRepositoryImpl(this).findMembershipOf(userId)?.householdId)

/** The stored source records [ids] as memory reads them through the sourceimport api. */
internal fun SourceRecordRepository.memoryRecordsOf(ids: Collection<Int>): List<MemorySourceRecord> =
    findByIds(ids).map { MemorySourceRecord(it.id, it.content, it.access, it.household) }

/** The stored source records [ids] in [this] database as memory reads them through the sourceimport api. */
internal fun SqliteDatabases.memoryRecordsOf(ids: Collection<Int>): List<MemorySourceRecord> =
    SourceRecordRepositoryImpl(this).memoryRecordsOf(ids)

/** Queues the stored source records [ids] in [this] database for Episode extraction, as the memory update does. */
internal fun SqliteDatabases.queueForExtraction(ids: Collection<Int>) {
    EpisodeExtractionQueueRepository(this).addNew(SourceRecordRepositoryImpl(this).findByIds(ids), now = 0)
}
