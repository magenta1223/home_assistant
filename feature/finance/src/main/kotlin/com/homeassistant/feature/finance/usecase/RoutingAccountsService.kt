package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.PaymentMethodSetting
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.RoutingAccounts
import com.homeassistant.feature.finance.api.port.inbound.UnknownPaymentMethodException
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.sharedkernel.UserId

/**
 * Keeps, in [routingAccounts], the routing account each user designated, allowing only a payment method the user has
 * used, as [paymentMethodSettings] lists them.
 */
class RoutingAccountsService(
    private val routingAccounts: RoutingAccountRepository,
    private val paymentMethodSettings: PaymentMethodSettingRepository,
) : RoutingAccounts {

    override fun findOf(userId: UserId): RoutingAccount? = routingAccounts.findOf(setOf(userId)).singleOrNull()

    override fun designate(account: RoutingAccount): RoutingAccount {
        if (account.paymentMethod !in paymentMethodsOf(account.ownerId)) {
            throw UnknownPaymentMethodException(account.paymentMethod)
        }
        return routingAccounts.save(account)
    }

    private fun paymentMethodsOf(ownerId: UserId): Set<String> =
        paymentMethodSettings.findPaymentMethodsOf(ownerId).mapTo(hashSetOf(), PaymentMethodSetting::paymentMethod)
}
