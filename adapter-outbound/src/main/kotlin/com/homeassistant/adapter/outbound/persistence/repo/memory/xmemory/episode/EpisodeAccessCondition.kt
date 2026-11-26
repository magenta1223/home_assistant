package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode

import com.homeassistant.domain.household.HouseholdId
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.EpisodeTable
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.EpisodeViewerTable
import com.homeassistant.adapter.outbound.persistence.repo.identity.HouseholdCondition
import com.homeassistant.domain.access.AccessControl
import com.homeassistant.domain.access.Visibility
import com.homeassistant.domain.identity.UserId
import org.jetbrains.exposed.sql.Op
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inSubQuery
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.count
import org.jetbrains.exposed.sql.or

/** The [AccessControl] rules as conditions on [EpisodeTable], so access is decided by the query instead of after it. */
internal object EpisodeAccessCondition {
    /** Episodes [userId] can read, as [AccessControl.isVisibleTo] with the household of each episode. */
    fun visibleTo(userId: UserId): Op<Boolean> =
        sharedWith(EpisodeTable.householdId inSubQuery HouseholdCondition.householdOf(userId)) or
            (EpisodeTable.id inSubQuery EpisodeViewerTable.select(EpisodeViewerTable.episodeId)
                .where { EpisodeViewerTable.userId eq userId.value })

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
