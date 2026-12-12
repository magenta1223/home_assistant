package com.homeassistant.feature.memory.xmemory.port.outbound.component

import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.component.Component
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId

/** The long-term [statements] extracted from episode [episodeId]; empty when it held none. */
data class EpisodeComponents(val episodeId: Int, val statements: List<String>)

/**
 * Stored Components. Every condition is applied by the storage, so no caller filters what it has already read.
 * Writes are trusted ingestion, never an external mutation API.
 */
interface ComponentRepository {
    /** The Components of [household] every viewer of [access] there may read, oldest first. */
    fun findCovering(access: AccessControl, household: HouseholdId): List<Component>

    /** The Components [viewer] can read, oldest first. */
    fun findVisibleTo(viewer: Viewer): List<Component>

    /**
     * Up to [limit] Components with an id above [afterId] not yet placed in any Group, in id order.
     * Passing the last id read pages through every unplaced Component once; 0 starts from the first.
     */
    fun findUngroupedAfter(afterId: Int, limit: Int): List<Component>

    /**
     * Marks the episode of [extraction] as extracted and stores its statements as Components in one write; returns them
     * in statement order. An episode with no long-term knowledge is still marked, so it is never extracted again.
     */
    fun save(extraction: EpisodeComponents): List<Component>
}
