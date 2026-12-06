package com.homeassistant.application.port.inbound.finance

import com.homeassistant.domain.finance.RoutingAccount
import com.homeassistant.domain.identity.UserId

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
