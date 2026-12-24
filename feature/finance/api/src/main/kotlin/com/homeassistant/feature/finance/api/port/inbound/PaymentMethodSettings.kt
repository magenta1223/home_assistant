package com.homeassistant.feature.finance.api.port.inbound

import com.homeassistant.feature.finance.api.domain.PaymentMethodSetting
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.sharedkernel.UserId

/**
 * Lets users choose which of their payment methods their household sees, name them, and designate one of them as the
 * routing account their money flows through.
 */
interface PaymentMethodSettings {
    /**
     * Every payment method [userId] has paid or received with, ordered by name, with its setting; one never set is not
     * shared and has no alias.
     */
    fun listOf(userId: UserId): List<PaymentMethodSetting>

    /**
     * Stores [settings] together with [routingAccount], which replaces the one its owner designated before, and returns
     * the settings. Either everything is stored or nothing is; without a [routingAccount] the one designated before
     * stays.
     *
     * @throws UnknownPaymentMethodException when a setting or [routingAccount] names a payment method its owner has
     *   never used
     */
    fun save(settings: List<PaymentMethodSetting>, routingAccount: RoutingAccount?): List<PaymentMethodSetting>
}

class UnknownPaymentMethodException(paymentMethod: String) :
    RuntimeException("the payment method is not one of the user's: $paymentMethod")
