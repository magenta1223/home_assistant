package com.homeassistant.feature.identity.adapter.outbound.persistence

import com.homeassistant.feature.identity.api.domain.HouseholdRole
import org.jetbrains.exposed.v1.core.Table

internal object HouseholdTable : Table("households") {
    val householdId = text("household_id")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(householdId)
}

internal object HouseholdMemberTable : Table("household_members") {
    val householdId = text("household_id").references(HouseholdTable.householdId)
    val userId = text("user_id")
    val joinedAt = long("joined_at")
    val role = text("role").default(HouseholdRole.MEMBER.name)
    override val primaryKey = PrimaryKey(userId)

    init {
        index(false, householdId)
    }
}

internal object HouseholdInvitationTable : Table("household_invitations") {
    val invitationId = text("invitation_id")
    val codeHash = text("code_hash").uniqueIndex()
    val householdId = text("household_id").references(HouseholdTable.householdId)
    val invitedBy = text("invited_by")
    val createdAt = long("created_at")
    val expiresAt = long("expires_at")
    override val primaryKey = PrimaryKey(invitationId)
}
