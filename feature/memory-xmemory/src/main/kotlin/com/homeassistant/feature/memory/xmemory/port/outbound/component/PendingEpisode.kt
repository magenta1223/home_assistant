package com.homeassistant.feature.memory.xmemory.port.outbound.component

import com.homeassistant.domain.access.AccessControl
import com.homeassistant.domain.identity.UserId

/**
 * An episode whose Components are not extracted yet, created by [createdBy], with the messages it was written from,
 * oldest first.
 */
data class PendingEpisode(
    val id: Int,
    val title: String,
    val content: String,
    val access: AccessControl,
    val createdBy: UserId,
    val messages: List<String>,
) {
    init { require(id > 0 && title.isNotBlank() && content.isNotBlank() && messages.isNotEmpty()) }
}
