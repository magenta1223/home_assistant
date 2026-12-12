package com.homeassistant.feature.memory.xmemory.port.outbound.episode

import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.sharedkernel.UserId

/** One completed source analysis: the episodes [createdBy] proposed from the [analyzedSourceRecordIds]. */
data class EpisodeBatch(
    val createdBy: UserId,
    val proposals: List<EpisodeProposal>,
    val analyzedSourceRecordIds: Collection<Int>,
)

/** Stored canonical episodes. Every condition is applied by the storage, so no caller filters what it has already read. */
interface EpisodeRepository {
    /** The episodes [viewer] can read, oldest first. */
    fun findVisibleTo(viewer: Viewer): List<Episode>

    /**
     * Atomically commits [batch] and returns its canonical episodes.
     *
     * Implementations must persist episodes, evidence, indexing and Component-assignment outbox entries, and the
     * removal of the analyzed records from the [EpisodeExtractionQueue] in one transaction. External indexing must not happen inside this call.
     */
    fun save(batch: EpisodeBatch): List<Episode>
}
