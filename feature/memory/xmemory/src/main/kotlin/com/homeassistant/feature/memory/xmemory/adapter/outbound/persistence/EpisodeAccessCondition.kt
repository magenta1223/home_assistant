package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.Visibility
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select

/** The [AccessControl] rules as conditions on [EpisodeTable], so access is decided by the query instead of after it. */
internal object EpisodeAccessCondition {
    /**
     * Episodes [viewer] can read, as [AccessControl.isVisibleTo] with the household of each episode: the HOUSEHOLD
     * episodes of [viewer]'s household, and the episodes that name [viewer].
     */
    fun visibleTo(viewer: Viewer): Op<Boolean> {
        val namingViewer = EpisodeTable.id inSubQuery EpisodeViewerTable.select(EpisodeViewerTable.episodeId)
            .where { EpisodeViewerTable.userId eq viewer.userId.value }
        val household = viewer.household ?: return namingViewer
        return sharedWith(EpisodeTable.householdId eq household.value) or namingViewer
    }

    /**
     * Episodes of [household] everyone who can read [access] there can also read, as [AccessControl.covers]: only
     * episodes of the same household are compared, so HOUSEHOLD readers are the same people.
     */
    fun covering(access: AccessControl, household: HouseholdId): Op<Boolean> {
        val sameHousehold = EpisodeTable.householdId eq household.value
        return when (access.visibility) {
            Visibility.HOUSEHOLD -> sharedWith(sameHousehold)
            Visibility.RESTRICTED ->
                sharedWith(sameHousehold) or (sameHousehold and (EpisodeTable.id inSubQuery viewedByAll(access.allowedUserIds)))
        }
    }

    /** HOUSEHOLD episodes whose household matches [household]. */
    private fun sharedWith(household: Op<Boolean>): Op<Boolean> =
        (EpisodeTable.visibility eq Visibility.HOUSEHOLD.name) and household

    private fun viewedByAll(userIds: Set<String>) = EpisodeViewerTable.select(EpisodeViewerTable.episodeId)
        .where { EpisodeViewerTable.userId inList userIds }
        .groupBy(EpisodeViewerTable.episodeId)
        .having { EpisodeViewerTable.userId.count() eq userIds.size.toLong() }
}
