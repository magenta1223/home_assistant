package com.homeassistant.feature.finance.port.outbound

import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.sharedkernel.UserId

/** Stores the routing account each user designated. */
interface RoutingAccountRepository {
    /** The routing accounts designated by [ownerIds]; an owner who designated none has no entry. */
    fun findOf(ownerIds: Set<UserId>): List<RoutingAccount>

    /** Stores [account], replacing the routing account its owner designated before, and returns it. */
    fun save(account: RoutingAccount): RoutingAccount
}
