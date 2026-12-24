package com.homeassistant.feature.finance.api.port.inbound

import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.sharedkernel.UserId

/** Tells which payment method each user designated as the routing account their money flows through. */
interface RoutingAccounts {
    /** The routing account [userId] designated, or null when they have designated none. */
    fun findOf(userId: UserId): RoutingAccount?
}
