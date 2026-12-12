package com.homeassistant.feature.chat.adapter.inbound.mcp

import com.homeassistant.feature.chat.api.port.inbound.ContextAccess
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMembershipCheck
import com.homeassistant.platform.llm.mcp.ContextToolAccess
import com.homeassistant.sharedkernel.UserId

/**
 * Lets the context tools answer as the user a chat turn's context token was issued to, as [contextAccess] tells, while
 * that user is in a household, as [householdMembership] tells.
 */
class HouseholdContextToolAccess(
    private val contextAccess: ContextAccess,
    private val householdMembership: HouseholdMembershipCheck,
) : ContextToolAccess {
    override fun ownerOf(contextToken: String): UserId? = contextAccess.ownerOf(contextToken)

    override fun mayUseTools(user: UserId): Boolean = householdMembership.isInHousehold(user)
}
