package com.homeassistant.feature.memory.xmemory.collaborator.episode

import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySource
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractor
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository
import com.homeassistant.sharedkernel.UnitOfWork
import com.homeassistant.sharedkernel.UserId
import java.time.Clock

/**
 * Extracts Episodes from the records of one source and stores them as its submitter's Episodes. Storing them, queueing
 * them in [assignmentQueue] and taking the records off [extractionQueue] run as one [unitOfWork].
 */
class ExtractEpisodes(
    private val extractor: EpisodeExtractor,
    private val episodes: EpisodeRepository,
    private val assignmentQueue: ComponentAssignmentQueue,
    private val extractionQueue: EpisodeExtractionQueue,
    private val unitOfWork: UnitOfWork,
    private val clock: Clock = Clock.systemUTC(),
) {
    /**
     * The Episodes stored from [document]'s records as [submittedBy]'s; empty when they held none. Storing them also
     * takes every record of [document] off the extraction queue, including records no Episode cites.
     */
    suspend fun extract(submittedBy: UserId, document: MemorySource): List<Episode> {
        val proposals = extractor.analyze(document)
        return unitOfWork.execute { store(EpisodeBatch(submittedBy, proposals, document.records)) }
    }

    /** Stores [batch]'s Episodes, queues each for Component assignment, and takes its records off the extraction queue. */
    private fun store(batch: EpisodeBatch): List<Episode> {
        val now = clock.millis()
        val stored = episodes.save(batch)
        assignmentQueue.addNew(stored.map(Episode::id), now)
        extractionQueue.markExtracted(batch.analyzedRecords.map { it.id }, now)
        return stored
    }
}
