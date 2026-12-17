package com.homeassistant.feature.memory.xmemory.collaborator.episode

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySource
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractor
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.ClaimWindow
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UnitOfWork
import com.homeassistant.sharedkernel.UserId
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class ExtractEpisodesTest {
    @Test
    fun `the document's Episodes are stored as the submitter's with every record`() = runBlocking<Unit> {
        val document = MemorySource(SOURCE, listOf(record(1), record(2)))
        val extractor = RecordingExtractor(listOf(EpisodeProposal("title", "content", listOf(1))))
        val episodes = RecordingEpisodeRepository()

        val stored = extractEpisodes(extractor, episodes).extract(SUBMITTER, document)

        assertEquals(listOf(document), extractor.documents)
        assertEquals(listOf(EpisodeBatch(SUBMITTER, extractor.proposals, document.records)), episodes.batches)
        assertEquals(listOf(1), stored.map { it.id })
        assertEquals(listOf(listOf(1)), assignmentQueue.added)
        assertEquals(listOf(listOf(1, 2)), extractionQueue.extracted)
        assertEquals(1, unitOfWork.units)
    }

    @Test
    fun `records holding no Episode are still stored as extracted`() = runBlocking<Unit> {
        val document = MemorySource(SOURCE, listOf(record(1)))
        val episodes = RecordingEpisodeRepository()

        val stored = extractEpisodes(RecordingExtractor(emptyList()), episodes).extract(SUBMITTER, document)

        assertEquals(emptyList(), stored)
        assertEquals(listOf(EpisodeBatch(SUBMITTER, emptyList(), document.records)), episodes.batches)
        assertEquals(listOf(listOf(1)), extractionQueue.extracted)
    }

    @Test
    fun `nothing is stored or moved between queues when extraction fails`() = runBlocking<Unit> {
        val episodes = RecordingEpisodeRepository()
        val failing = object : EpisodeExtractor {
            override suspend fun analyze(document: MemorySource): List<EpisodeProposal> = error("model unavailable")
        }

        assertFails { extractEpisodes(failing, episodes).extract(SUBMITTER, MemorySource(SOURCE, listOf(record(1)))) }

        assertEquals(emptyList(), episodes.batches)
        assertEquals(emptyList(), extractionQueue.extracted)
        assertEquals(0, unitOfWork.units)
    }

    private val assignmentQueue = RecordingAssignmentQueue()
    private val extractionQueue = RecordingExtractionQueue()
    private val unitOfWork = CountingUnitOfWork()

    private fun extractEpisodes(extractor: EpisodeExtractor, episodes: EpisodeRepository) =
        ExtractEpisodes(extractor, episodes, assignmentQueue, extractionQueue, unitOfWork)

    private class RecordingAssignmentQueue : ComponentAssignmentQueue {
        val added = mutableListOf<List<Int>>()
        override fun addNew(episodeIds: List<Int>, now: Long) { added += episodeIds }
        override fun claimReady(limit: Int, now: Long, window: ClaimWindow) = error("extraction never claims Episodes")
        override fun markCompleted(taskId: Int, expectedAttempt: Int, now: Long) = error("extraction never completes tasks")
        override fun markFailed(taskId: Int, expectedAttempt: Int, error: String, now: Long) = error("extraction never fails tasks")
    }

    private class RecordingExtractionQueue : EpisodeExtractionQueue {
        val extracted = mutableListOf<List<Int>>()
        override fun addNew(records: List<MemorySourceRecord>, now: Long) = error("extraction never queues records")
        override fun claimNext(now: Long, window: ClaimWindow) = error("extraction never claims records")
        override fun markExtracted(recordIds: List<Int>, now: Long) { extracted += recordIds }
        override fun markFailed(claimId: String, error: String, now: Long) = error("extraction never fails records")
    }

    /** Runs each unit of work as it comes and counts them. */
    private class CountingUnitOfWork : UnitOfWork {
        var units = 0
        override fun <T> execute(work: () -> T): T = work().also { units++ }
    }

    private class RecordingExtractor(val proposals: List<EpisodeProposal>) : EpisodeExtractor {
        val documents = mutableListOf<MemorySource>()

        override suspend fun analyze(document: MemorySource): List<EpisodeProposal> {
            documents += document
            return proposals
        }
    }

    private class RecordingEpisodeRepository : EpisodeRepository {
        val batches = mutableListOf<EpisodeBatch>()

        override fun findVisibleTo(viewer: Viewer) = error("extraction never searches Episodes")

        override fun save(batch: EpisodeBatch): List<Episode> {
            batches += batch
            return batch.proposals.mapIndexed { index, proposal ->
                Episode(index + 1, batch.createdBy.value, proposal.title, proposal.content, AccessControl.HOUSEHOLD, proposal.evidenceIds, 0)
            }
        }
    }

    private companion object {
        val SUBMITTER = UserId("member")
        val SOURCE = MemorySourceDescriptor("test", "chat")

        fun record(id: Int) =
            MemorySourceRecord(id, "message $id", AccessControl.HOUSEHOLD, HouseholdId("household-1"), SOURCE, UserId("member"), 0)
    }
}
