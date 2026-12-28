package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.PaymentMethodSetting
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.PaymentMethodSettings
import com.homeassistant.feature.finance.api.port.inbound.UnknownPaymentMethodException
import com.homeassistant.feature.finance.collaborator.SpendingUpdates
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.sharedkernel.UnitOfWork
import com.homeassistant.sharedkernel.UserId

/**
 * Keeps, in [repository], which payment methods each user shares with their household and what they call them, and, in
 * [routingAccounts], which one they designated as their routing account. Both change what spending pages show, which
 * are told through [spendingUpdates].
 */
class PaymentMethodSettingsService(
    private val repository: PaymentMethodSettingRepository,
    private val routingAccounts: RoutingAccountRepository,
    private val unitOfWork: UnitOfWork,
    private val spendingUpdates: SpendingUpdates,
) : PaymentMethodSettings {

    override fun listOf(userId: UserId): List<PaymentMethodSetting> = repository.findPaymentMethodsOf(userId)

    override fun save(
        settings: List<PaymentMethodSetting>,
        routingAccount: RoutingAccount?,
    ): List<PaymentMethodSetting> {
        settings.groupBy(PaymentMethodSetting::ownerId, PaymentMethodSetting::paymentMethod)
            .forEach { (ownerId, paymentMethods) -> requireUsed(ownerId, paymentMethods) }
        routingAccount?.let { requireUsed(it.ownerId, listOf(it.paymentMethod)) }
        val owners = settings.mapTo(hashSetOf(), PaymentMethodSetting::ownerId) + setOfNotNull(routingAccount?.ownerId)
        return spendingUpdates.publishAfter(owners) {
            unitOfWork.execute {
                routingAccount?.let(routingAccounts::save)
                repository.save(settings)
            }
        }
    }

    private fun requireUsed(ownerId: UserId, paymentMethods: List<String>) {
        val used = paymentMethodsOf(ownerId)
        paymentMethods.firstOrNull { it !in used }?.let { throw UnknownPaymentMethodException(it) }
    }

    private fun paymentMethodsOf(ownerId: UserId): Set<String> =
        repository.findPaymentMethodsOf(ownerId).mapTo(hashSetOf(), PaymentMethodSetting::paymentMethod)
}
