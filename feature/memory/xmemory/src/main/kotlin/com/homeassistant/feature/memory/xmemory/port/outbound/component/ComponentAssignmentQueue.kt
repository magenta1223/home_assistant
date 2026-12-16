package com.homeassistant.feature.memory.xmemory.port.outbound.component

import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.sharedkernel.ClaimWindow
import com.homeassistant.sharedkernel.HouseholdId

/** The claimed [episode] of [household] waiting for Component assignment. */
data class ComponentAssignmentTask(
    val taskId: Int,
    /** Monotonically increasing claim generation used to fence stale workers. */
    val attempt: Int,
    val episode: Episode,
    val household: HouseholdId,
)

/** Durable queue of episodes awaiting Component assignment, written in the same transaction as the episode. */
interface ComponentAssignmentQueue {
    /** Queues the Episodes [episodeIds] as never claimed, as of [now]; an Episode queued before is kept as it is. */
    fun addNew(episodeIds: List<Int>, now: Long)

    /**
     * Claims up to [limit] episodes that may be claimed in [window] and increments their attempt count. An episode that already belongs to a Component is
     * completed instead of returned, so a crash after the Component write never assigns it twice.
     */
    fun claimReady(limit: Int, now: Long, window: ClaimWindow): List<ComponentAssignmentTask>

    /** Returns true only when the matching in-progress generation was transitioned. */
    fun markCompleted(taskId: Int, expectedAttempt: Int, now: Long): Boolean

    /** Returns true only when the matching in-progress generation was transitioned. */
    fun markFailed(taskId: Int, expectedAttempt: Int, error: String, now: Long): Boolean
}
