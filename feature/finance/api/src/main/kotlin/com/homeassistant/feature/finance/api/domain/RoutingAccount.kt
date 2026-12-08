package com.homeassistant.feature.finance.api.domain

import com.homeassistant.sharedkernel.UserId

/**
 * The one payment method through which [ownerId]'s money comes in and goes out, whose month shows what came in, where
 * it went, and what is left.
 *
 * @property paymentMethod the ledger's name of the account, as in [FinanceTransaction.paymentMethod].
 */
data class RoutingAccount(
    val ownerId: UserId,
    val paymentMethod: String,
) {
    init {
        require(paymentMethod.isNotBlank()) { "paymentMethod is required" }
    }
}
