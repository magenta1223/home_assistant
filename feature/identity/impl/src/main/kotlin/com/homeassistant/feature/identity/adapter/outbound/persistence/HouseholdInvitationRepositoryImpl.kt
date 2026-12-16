package com.homeassistant.feature.identity.adapter.outbound.persistence

import com.homeassistant.feature.identity.port.outbound.HouseholdInvitationRepository
import com.homeassistant.feature.identity.port.outbound.IssuedInvitation
import com.homeassistant.feature.identity.port.outbound.StoredInvitation
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll

/** Keeps the invitations to join a household in [db]. */
class HouseholdInvitationRepositoryImpl(private val db: SqliteDatabases) : HouseholdInvitationRepository {

    override fun findUnexpired(codeHash: String, now: Long): StoredInvitation? = db.read {
        HouseholdInvitationTable.selectAll()
            .where { (HouseholdInvitationTable.codeHash eq codeHash) and (HouseholdInvitationTable.expiresAt greater now) }
            .singleOrNull()
            ?.let {
                StoredInvitation(
                    invitationId = it[HouseholdInvitationTable.invitationId],
                    codeHash = it[HouseholdInvitationTable.codeHash],
                    householdId = HouseholdId(it[HouseholdInvitationTable.householdId]),
                    invitedBy = UserId(it[HouseholdInvitationTable.invitedBy]),
                    createdAt = it[HouseholdInvitationTable.createdAt],
                    expiresAt = it[HouseholdInvitationTable.expiresAt],
                )
            }
    }

    override fun findPending(householdId: HouseholdId, now: Long): List<IssuedInvitation> = db.read {
        HouseholdInvitationTable.join(UserTable, JoinType.INNER, HouseholdInvitationTable.invitedBy, UserTable.userId)
            .select(HouseholdInvitationTable.invitationId, HouseholdInvitationTable.expiresAt, UserTable.userId, UserTable.displayName)
            .where { (HouseholdInvitationTable.householdId eq householdId.value) and (HouseholdInvitationTable.expiresAt greater now) }
            .orderBy(HouseholdInvitationTable.createdAt, SortOrder.DESC)
            .map {
                IssuedInvitation(
                    invitationId = it[HouseholdInvitationTable.invitationId],
                    invitedBy = RegisteredUser(UserId(it[UserTable.userId]), checkNotNull(it[UserTable.displayName])),
                    expiresAt = it[HouseholdInvitationTable.expiresAt],
                )
            }
    }

    override fun save(invitation: StoredInvitation): StoredInvitation = db.write {
        HouseholdInvitationTable.insert {
            it[invitationId] = invitation.invitationId
            it[codeHash] = invitation.codeHash
            it[householdId] = invitation.householdId.value
            it[invitedBy] = invitation.invitedBy.value
            it[createdAt] = invitation.createdAt
            it[expiresAt] = invitation.expiresAt
        }
        invitation
    }

    override fun delete(householdId: HouseholdId, invitationId: String) {
        db.write {
            HouseholdInvitationTable.deleteWhere {
                (HouseholdInvitationTable.householdId eq householdId.value) and
                    (HouseholdInvitationTable.invitationId eq invitationId)
            }
        }
    }

    override fun deleteByCodeHash(codeHash: String) {
        db.write { HouseholdInvitationTable.deleteWhere { HouseholdInvitationTable.codeHash eq codeHash } }
    }
}
