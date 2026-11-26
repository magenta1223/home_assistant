package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode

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
    /** Episodes [userId] can read, as [AccessControl.isVisibleTo] with the creator's household read now. */
    fun visibleTo(userId: UserId): Op<Boolean> =
        sharedWithHouseholdOf(userId) or (EpisodeTable.id inSubQuery EpisodeViewerTable.select(EpisodeViewerTable.episodeId)
            .where { EpisodeViewerTable.userId eq userId.value })

    /**
     * Episodes everyone who can read [access] of an episode created by [owner] can also read, as [AccessControl.covers]:
     * only episodes created in the household of [owner] are compared, so HOUSEHOLD readers are the same people.
     */
    fun covering(access: AccessControl, owner: UserId): Op<Boolean> = when (access.visibility) {
        Visibility.HOUSEHOLD -> sharedWithHouseholdOf(owner)
        Visibility.RESTRICTED ->
            sharedWithHouseholdOf(owner) or (EpisodeTable.id inSubQuery viewedByAll(access.allowedUserIds))
    }

    /** HOUSEHOLD episodes created by a member of the household of [userId], none when [userId] is in no household. */
    private fun sharedWithHouseholdOf(userId: UserId): Op<Boolean> =
        (EpisodeTable.visibility eq Visibility.HOUSEHOLD.name) and
            (EpisodeTable.createdByUserId inSubQuery HouseholdCondition.membersOfHouseholdOf(userId))

    private fun viewedByAll(userIds: Set<String>) = EpisodeViewerTable.select(EpisodeViewerTable.episodeId)
        .where { EpisodeViewerTable.userId inList userIds }
        .groupBy(EpisodeViewerTable.episodeId)
        .having { EpisodeViewerTable.userId.count() eq userIds.size.toLong() }
}
