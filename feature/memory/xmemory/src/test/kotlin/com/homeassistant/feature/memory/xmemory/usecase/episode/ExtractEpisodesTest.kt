package com.homeassistant.feature.memory.xmemory.usecase.episode

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySource
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionClaim
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractor
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class ExtractEpisodesTest {
    @Test
    fun `the claimed document's Episodes are stored as the submitter's with every claimed record`() = runBlocking<Unit> {
        val claim = EpisodeExtractionClaim("claim", SUBMITTER, MemorySource(SOURCE, listOf(record(1), record(2))))
        val extractor = RecordingExtractor(listOf(EpisodeProposal("title", "content", listOf(1))))
        val episodes = RecordingEpisodeRepository()

        val stored = ExtractEpisodes(extractor, episodes).extract(claim)

        assertEquals(listOf(claim.document), extractor.documents)
        assertEquals(listOf(EpisodeBatch(SUBMITTER, extractor.proposals, listOf(1, 2))), episodes.batches)
        assertEquals(listOf(1), stored.map { it.id })
    }

    @Test
    fun `records holding no Episode are still stored as extracted`() = runBlocking<Unit> {
        val claim = EpisodeExtractionClaim("claim", SUBMITTER, MemorySource(SOURCE, listOf(record(1))))
        val episodes = RecordingEpisodeRepository()

        val stored = ExtractEpisodes(RecordingExtractor(emptyList()), episodes).extract(claim)

        assertEquals(emptyList(), stored)
        assertEquals(listOf(EpisodeBatch(SUBMITTER, emptyList(), listOf(1))), episodes.batches)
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

        fun record(id: Int) = MemorySourceRecord(id, "message $id", AccessControl.HOUSEHOLD)
    }
}
