package com.homeassistant.adapter.outbound.persistence.repo.identity

import com.homeassistant.adapter.outbound.persistence.db.tables.HouseholdMemberTable
import com.homeassistant.domain.identity.UserId
import org.jetbrains.exposed.sql.Query
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inSubQuery

/** Household membership as query conditions, so who shares a household is read when the query runs. */
internal object HouseholdCondition {
    /** The user ids of the members of the household of [userId]; none when [userId] is in no household. */
    fun membersOfHouseholdOf(userId: UserId): Query =
        HouseholdMemberTable.select(HouseholdMemberTable.userId)
            .where { HouseholdMemberTable.householdId inSubQuery householdOf(userId) }

    /** The household [userId] is in now; none when [userId] is in no household. */
    fun householdOf(userId: UserId): Query =
        HouseholdMemberTable.select(HouseholdMemberTable.householdId)
            .where { HouseholdMemberTable.userId eq userId.value }
}
