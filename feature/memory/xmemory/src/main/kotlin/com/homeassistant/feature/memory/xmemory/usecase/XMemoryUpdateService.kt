package com.homeassistant.feature.memory.xmemory.usecase

import com.homeassistant.feature.memory.api.port.inbound.MemoryUpdateResult
import com.homeassistant.feature.memory.api.port.inbound.UpdateMemory
import com.homeassistant.feature.memory.xmemory.collaborator.component.AssignWaitingEpisodes
import com.homeassistant.feature.memory.xmemory.collaborator.episode.ExtractWaitingSources
import com.homeassistant.feature.memory.xmemory.collaborator.group.ComponentPlacement
import com.homeassistant.feature.memory.xmemory.collaborator.group.MergeSmallGroups
import com.homeassistant.feature.memory.xmemory.collaborator.group.PlaceUnplacedComponents
import com.homeassistant.feature.memory.xmemory.collaborator.reason
import java.time.Clock

/**
 * Updates memory the xMemory way, one round at a time: [extractWaitingSources] turns waiting sources into Episodes,
 * [assignWaitingEpisodes] assigns the waiting Episodes to Components, [placeUnplacedComponents] places the new
 * Components in Groups, and then [mergeSmallGroups] runs. Placement that stops because Group vectors must be rebuilt
 * skips merging, since merge scores from outdated Group vectors would be wrong.
 */
class XMemoryUpdateService(
    private val extractWaitingSources: ExtractWaitingSources,
    private val assignWaitingEpisodes: AssignWaitingEpisodes,
    private val placeUnplacedComponents: PlaceUnplacedComponents,
    private val mergeSmallGroups: MergeSmallGroups,
    private val clock: Clock = Clock.systemUTC(),
) : UpdateMemory {

    override suspend fun execute(batchSize: Int): MemoryUpdateResult {
        require(batchSize > 0) { "batchSize must be positive" }
        if (!assignWaitingEpisodes.isReady()) return MemoryUpdateResult.Skipped
        val roundStartedAt = clock.millis()
        val sources = extractWaitingSources.execute(roundStartedAt)
        assignWaitingEpisodes.execute(batchSize, roundStartedAt)
        return when (val placement = placeUnplacedComponents.execute(batchSize)) {
            ComponentPlacement.Completed -> {
                mergeSmallGroups.execute()
                MemoryUpdateResult.Completed(sources)
            }
            is ComponentPlacement.Stopped -> MemoryUpdateResult.Stopped(sources, placement.reason)
        }
    }
}
