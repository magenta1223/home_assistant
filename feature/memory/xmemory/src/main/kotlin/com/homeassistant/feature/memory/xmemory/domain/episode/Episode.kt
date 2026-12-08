package com.homeassistant.feature.memory.xmemory.domain.episode

import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId

/**
 * Evidence-backed, immutable content with independently managed access.
 *
 * The content holds what happened, without predefined categories. Who sent it and when stay in the evidence.
 * Organization belongs to Component references.
 */
data class Episode(
    val id: Int,
    val createdByUserId: String,
    /** A short searchable name of what happened. */
    val title: String,
    val content: String,
    val access: AccessControl,
    val evidenceRefs: List<Int>,
    /** Storage creation time in epoch milliseconds; this is not the event time described by the episode. */
    val createdAt: Long,
) {
    init {
        require(title.isNotBlank()) { "episode title is required" }
        require(content.isNotBlank()) { "episode content is required" }
        require(createdByUserId.isNotBlank()) { "createdByUserId is required" }
        require(evidenceRefs.isNotEmpty()) { "episode evidence is required" }
        require(createdAt >= 0) { "episode creation time must not be negative" }
    }

    /** True when [requester] may read it; [ownerHousehold] is the members of the household it belongs to, as [AccessControl.isVisibleTo]. */
    fun isVisibleTo(requester: UserId, ownerHousehold: Set<UserId>): Boolean =
        access.isVisibleTo(requester, ownerHousehold)
}
