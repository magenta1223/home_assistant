package com.homeassistant.feature.finance.api.port.inbound

import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.sharedkernel.UserId

/** Lets users designate one of their payment methods as the routing account their money flows through. */
interface RoutingAccounts {
    /** The routing account [userId] designated, or null when they have designated none. */
    fun findOf(userId: UserId): RoutingAccount?

    /**
     * Stores [account] as its owner's routing account, replacing the one designated before, and returns it.
     *
     * @throws UnknownPaymentMethodException when [account] names a payment method its owner has never used
     */
    fun designate(account: RoutingAccount): RoutingAccount
}
