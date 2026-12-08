package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.PaymentMethodSetting
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.UnknownPaymentMethodException
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.sharedkernel.UserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RoutingAccountsServiceTest {
    private val service = RoutingAccountsService(
        InMemoryRoutingAccounts(),
        UsedPaymentMethods(mapOf(OWNER to listOf("생활비통장", "신용카드"))),
    )

    @Test
    fun `an owner has no routing account until they designate one of their payment methods`() {
        assertNull(service.findOf(OWNER))

        assertEquals(RoutingAccount(OWNER, "생활비통장"), service.designate(RoutingAccount(OWNER, "생활비통장")))
        assertEquals(RoutingAccount(OWNER, "생활비통장"), service.findOf(OWNER))
    }

    @Test
    fun `designating another payment method replaces the routing account`() {
        service.designate(RoutingAccount(OWNER, "생활비통장"))

        service.designate(RoutingAccount(OWNER, "신용카드"))

        assertEquals(RoutingAccount(OWNER, "신용카드"), service.findOf(OWNER))
    }

    @Test
    fun `a payment method the owner never used is refused and the routing account is kept`() {
        service.designate(RoutingAccount(OWNER, "생활비통장"))

        assertFailsWith<UnknownPaymentMethodException> { service.designate(RoutingAccount(OWNER, "남의통장")) }
        assertEquals(RoutingAccount(OWNER, "생활비통장"), service.findOf(OWNER))
    }

    /** Keeps one routing account per owner. */
    private class InMemoryRoutingAccounts : RoutingAccountRepository {
        private val stored = linkedMapOf<UserId, RoutingAccount>()

        override fun findOf(ownerIds: Set<UserId>): List<RoutingAccount> = stored.values.filter { it.ownerId in ownerIds }

        override fun save(account: RoutingAccount): RoutingAccount {
            stored[account.ownerId] = account
            return account
        }
    }

    /** Knows which payment methods each owner used; nothing here stores settings. */
    private class UsedPaymentMethods(private val used: Map<UserId, List<String>>) : PaymentMethodSettingRepository {
        override fun findPaymentMethodsOf(userId: UserId): List<PaymentMethodSetting> =
            used[userId].orEmpty().map { PaymentMethodSetting(userId, it, shared = false, alias = null) }

        override fun findSettingsOf(ownerIds: Set<UserId>): List<PaymentMethodSetting> = error("unused")

        override fun save(settings: List<PaymentMethodSetting>): List<PaymentMethodSetting> = error("unused")
    }

    private companion object {
        val OWNER = UserId("member-1")
    }
}
