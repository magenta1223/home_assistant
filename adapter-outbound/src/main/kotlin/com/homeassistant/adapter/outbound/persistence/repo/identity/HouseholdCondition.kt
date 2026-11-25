package com.homeassistant.adapter.outbound.persistence.repo.identity

import com.homeassistant.adapter.outbound.persistence.db.tables.HouseholdMemberTable
import com.homeassistant.domain.identity.UserId
import org.jetbrains.exposed.sql.Column
import org.jetbrains.exposed.sql.Op
import org.jetbrains.exposed.sql.Query
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inSubQuery
import org.jetbrains.exposed.sql.or

/** Household membership as query conditions, so who shares a household is read when the query runs. */
internal object HouseholdCondition {
    /** Rows whose [userColumn] holds [userId] or a member of the household of [userId]. */
    fun inHouseholdIncluding(userColumn: Column<String>, userId: UserId): Op<Boolean> =
        (userColumn eq userId.value) or (userColumn inSubQuery membersOfHouseholdOf(userId))

    /** The user ids of the members of the household of [userId]; none when [userId] is in no household. */
    fun membersOfHouseholdOf(userId: UserId): Query =
        HouseholdMemberTable.select(HouseholdMemberTable.userId)
            .where { HouseholdMemberTable.householdId inSubQuery householdOf(userId) }

    private fun householdOf(userId: UserId): Query =
        HouseholdMemberTable.select(HouseholdMemberTable.householdId)
            .where { HouseholdMemberTable.userId eq userId.value }
}
