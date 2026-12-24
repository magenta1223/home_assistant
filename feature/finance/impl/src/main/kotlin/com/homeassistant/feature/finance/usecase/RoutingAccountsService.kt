package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.RoutingAccounts
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.sharedkernel.UserId

/** Reads the routing account each user designated from [routingAccounts]. */
class RoutingAccountsService(
    private val routingAccounts: RoutingAccountRepository,
) : RoutingAccounts {

    override fun findOf(userId: UserId): RoutingAccount? = routingAccounts.findOf(setOf(userId)).singleOrNull()
}
