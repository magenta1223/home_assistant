package com.homeassistant.adapter.outbound.persistence.repo.identity

import com.homeassistant.feature.identity.port.outbound.StoredInvitation
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/** An invitation to [household] stored under [codeHash], issued by [invitedBy] at time 0 and usable until [expiresAt]. */
internal fun invitation(codeHash: String, household: HouseholdId, expiresAt: Long, invitedBy: UserId = UserId("inviter")) =
    StoredInvitation("invitation-$codeHash", codeHash, household, invitedBy, createdAt = 0, expiresAt = expiresAt)
