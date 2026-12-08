package com.homeassistant.feature.memory.xmemory.port.outbound.episode

import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySource

/** Converts a source document into flat, evidence-backed atomic episodes. */
interface EpisodeExtractor {
    /** Extracts atomic episode proposals from the supplied source document. */
    suspend fun analyze(document: MemorySource): List<EpisodeProposal>
}