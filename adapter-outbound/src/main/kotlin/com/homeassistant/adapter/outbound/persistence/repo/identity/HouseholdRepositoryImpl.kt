package com.homeassistant.adapter.outbound.persistence.repo.identity

import com.homeassistant.adapter.outbound.persistence.db.SqliteDatabases
import com.homeassistant.adapter.outbound.persistence.db.tables.HouseholdInvitationTable
import com.homeassistant.adapter.outbound.persistence.db.tables.HouseholdMemberTable
import com.homeassistant.adapter.outbound.persistence.db.tables.HouseholdTable
import com.homeassistant.adapter.outbound.persistence.db.tables.UserTable
import com.homeassistant.feature.finance.port.outbound.HouseholdMembers as FinanceHouseholdMembers
import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.api.domain.Permission
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.identity.port.outbound.HouseholdRepository
import com.homeassistant.feature.identity.port.outbound.IssuedInvitation
import com.homeassistant.feature.identity.port.outbound.StoredInvitation
import com.homeassistant.feature.sourceimport.port.outbound.HouseholdMembers as SourceImportHouseholdMembers
import com.homeassistant.feature.sourceimport.port.outbound.PermissionPolicy as SourceImportPermissionPolicy
import com.homeassistant.feature.todo.port.outbound.HouseholdMembers as TodoHouseholdMembers
import com.homeassistant.feature.todo.port.outbound.PermissionPolicy as TodoPermissionPolicy
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.sql.JoinType
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inSubQuery
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.insertIgnore
import org.jetbrains.exposed.sql.lowerCase
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.upsert

/** Households for creating and joining them and for sharing finances and knowledge among their members. */
internal class HouseholdRepositoryImpl(private val db: SqliteDatabases) :
    HouseholdRepository,
    FinanceHouseholdMembers,
    SourceImportHouseholdMembers,
    TodoHouseholdMembers,
    SourceImportPermissionPolicy,
    TodoPermissionPolicy {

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

    override fun findHouseholdOf(userId: UserId): HouseholdId? = findMembershipOf(userId)?.householdId

    override fun canViewImportStatus(userId: UserId): Boolean = isGranted(userId, Permission.VIEW_IMPORT_STATUS)

    override fun canManageTodos(userId: UserId): Boolean = isGranted(userId, Permission.MANAGE_TODOS)

    private fun isGranted(userId: UserId, permission: Permission): Boolean = db.read {
        val grantingRoles = HouseholdRole.entries.filter { it.grants(permission) }.map { it.name }
        HouseholdMemberTable.selectAll()
            .where { (HouseholdMemberTable.userId eq userId.value) and (HouseholdMemberTable.role inList grantingRoles) }
            .any()
    }

    override fun findMembersOf(userId: UserId): List<RegisteredUser> = findHouseholdMembersOf(userId).map { it.user }

    override fun findHouseholdMembersOf(userId: UserId): List<HouseholdMember> = db.read {
        HouseholdMemberTable.join(UserTable, JoinType.INNER, HouseholdMemberTable.userId, UserTable.userId)
            .select(UserTable.userId, UserTable.displayName, HouseholdMemberTable.role)
            .where { HouseholdMemberTable.userId inSubQuery HouseholdCondition.membersOfHouseholdOf(userId) }
            .orderBy(UserTable.displayName.lowerCase())
            .map {
                HouseholdMember(
                    RegisteredUser(UserId(it[UserTable.userId]), checkNotNull(it[UserTable.displayName])),
                    HouseholdRole.valueOf(it[HouseholdMemberTable.role]),
                )
            }
    }

    override fun findUnexpiredInvitation(codeHash: String, now: Long): StoredInvitation? = db.read {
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

    override fun findPendingInvitations(householdId: HouseholdId, now: Long): List<IssuedInvitation> = db.read {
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

    override fun deleteMembership(householdId: HouseholdId, userId: UserId) {
        db.write {
            HouseholdMemberTable.deleteWhere {
                (HouseholdMemberTable.householdId eq householdId.value) and (HouseholdMemberTable.userId eq userId.value)
            }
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

    override fun deleteInvitation(householdId: HouseholdId, invitationId: String) {
        db.write {
            HouseholdInvitationTable.deleteWhere {
                (HouseholdInvitationTable.householdId eq householdId.value) and
                    (HouseholdInvitationTable.invitationId eq invitationId)
            }
        }
    }

    override fun deleteInvitationByCodeHash(codeHash: String) {
        db.write { HouseholdInvitationTable.deleteWhere { HouseholdInvitationTable.codeHash eq codeHash } }
    }

}
