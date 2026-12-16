package com.homeassistant.feature.identity.adapter.outbound.persistence

import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.identity.port.outbound.HouseholdMembershipRepository
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.lowerCase
import org.jetbrains.exposed.v1.jdbc.Query
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.upsert

/** Keeps who belongs to which household in [db], forming a household with its first member. */
class HouseholdMembershipRepositoryImpl(private val db: SqliteDatabases) : HouseholdMembershipRepository {

    override fun findMembershipOf(userId: UserId): HouseholdMembership? = db.read {
        HouseholdMemberTable.selectAll()
            .where { HouseholdMemberTable.userId eq userId.value }
            .singleOrNull()
            ?.let {
                HouseholdMembership(
                    householdId = HouseholdId(it[HouseholdMemberTable.householdId]),
                    userId = userId,
                    joinedAt = it[HouseholdMemberTable.joinedAt],
                    role = HouseholdRole.valueOf(it[HouseholdMemberTable.role]),
                )
            }
    }

    override fun findHouseholdMembersOf(userId: UserId): List<HouseholdMember> = db.read {
        HouseholdMemberTable.join(UserTable, JoinType.INNER, HouseholdMemberTable.userId, UserTable.userId)
            .select(UserTable.userId, UserTable.displayName, HouseholdMemberTable.role)
            .where { HouseholdMemberTable.householdId inSubQuery householdOf(userId) }
            .orderBy(UserTable.displayName.lowerCase())
            .map {
                HouseholdMember(
                    RegisteredUser(UserId(it[UserTable.userId]), checkNotNull(it[UserTable.displayName])),
                    HouseholdRole.valueOf(it[HouseholdMemberTable.role]),
                )
            }
    }

    override fun save(membership: HouseholdMembership): HouseholdMembership = db.write {
        HouseholdTable.insertIgnore {
            it[householdId] = membership.householdId.value
            it[createdAt] = membership.joinedAt
        }
        HouseholdMemberTable.upsert {
            it[householdId] = membership.householdId.value
            it[userId] = membership.userId.value
            it[joinedAt] = membership.joinedAt
            it[role] = membership.role.name
        }
        membership
    }

    override fun delete(householdId: HouseholdId, userId: UserId) {
        db.write {
            HouseholdMemberTable.deleteWhere {
                (HouseholdMemberTable.householdId eq householdId.value) and (HouseholdMemberTable.userId eq userId.value)
            }
        }
    }

    /** The household [userId] is in now; none when [userId] is in no household. */
    private fun householdOf(userId: UserId): Query =
        HouseholdMemberTable.select(HouseholdMemberTable.householdId)
            .where { HouseholdMemberTable.userId eq userId.value }
}
