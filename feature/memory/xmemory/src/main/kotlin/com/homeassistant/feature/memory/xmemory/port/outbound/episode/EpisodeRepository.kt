package com.homeassistant.feature.memory.xmemory.port.outbound.episode

import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.sharedkernel.UserId

/**
 * One completed source analysis: the episodes [createdBy] proposed from the [analyzedRecords], whose access and
 * household each episode takes from the records it cites.
 */
data class EpisodeBatch(
    val createdBy: UserId,
    val proposals: List<EpisodeProposal>,
    val analyzedRecords: List<MemorySourceRecord>,
)

/** Stored canonical episodes. Every condition is applied by the storage, so no caller filters what it has already read. */
interface EpisodeRepository {
    /** The episodes [viewer] can read, oldest first. */
    fun findVisibleTo(viewer: Viewer): List<Episode>

    /**
     * Stores [batch]'s Episodes with their evidence and readers and returns them; an Episode stored before from the same
     * proposal is returned as it is. External indexing must not happen inside this call.
     */
    fun save(batch: EpisodeBatch): List<Episode>
}
