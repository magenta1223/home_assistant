package com.homeassistant.feature.memory.xmemory.usecase.episode

import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySource
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractor
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository
import com.homeassistant.sharedkernel.UserId

/** Extracts Episodes from the records of one source and stores them as its submitter's Episodes. */
class ExtractEpisodes(
    private val extractor: EpisodeExtractor,
    private val episodes: EpisodeRepository,
) {
    /**
     * The Episodes stored from [document]'s records as [submittedBy]'s; empty when they held none. Storing them also
     * takes every record of [document] off the extraction queue, including records no Episode cites.
     */
    suspend fun extract(submittedBy: UserId, document: MemorySource): List<Episode> {
        val proposals = extractor.analyze(document)
        return episodes.save(EpisodeBatch(submittedBy, proposals, document.records))
    }
}
