package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.PaymentMethodSetting
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.UnknownPaymentMethodException
import com.homeassistant.feature.finance.collaborator.SpendingUpdates
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UnitOfWork
import com.homeassistant.sharedkernel.UserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PaymentMethodSettingsServiceTest {
    private val repository = InMemorySettings(mapOf(OWNER to listOf("신용카드", "체크카드")))
    private val routingAccounts = InMemoryRoutingAccounts()
    private val told = mutableListOf<Set<UserId>>()
    private val service = PaymentMethodSettingsService(
        repository,
        routingAccounts,
        RunAtOnce,
        SpendingUpdates({ HOUSEHOLD }) { _, viewers -> told += viewers },
    )

    @Test
    fun `settings of payment methods the owner used are stored and listed`() {
        val foodCard = PaymentMethodSetting(OWNER, "신용카드", shared = true, alias = "식비")

        assertEquals(listOf(foodCard), service.save(listOf(foodCard), routingAccount = null))
        assertEquals(
            listOf(foodCard, PaymentMethodSetting(OWNER, "체크카드", shared = false, alias = null)),
            service.listOf(OWNER),
        )
    }

    @Test
    fun `a payment method the owner never used is refused and nothing is stored`() {
        val settings = listOf(
            PaymentMethodSetting(OWNER, "신용카드", shared = true, alias = null),
            PaymentMethodSetting(OWNER, "남의카드", shared = true, alias = null),
        )

        assertFailsWith<UnknownPaymentMethodException> { service.save(settings, RoutingAccount(OWNER, "체크카드")) }
        assertTrue(repository.stored.isEmpty())
        assertTrue(routingAccounts.stored.isEmpty())
    }

    @Test
    fun `the designated routing account replaces the one before, which stays when none is given`() {
        service.save(emptyList(), RoutingAccount(OWNER, "신용카드"))
        service.save(emptyList(), RoutingAccount(OWNER, "체크카드"))
        service.save(emptyList(), routingAccount = null)

        assertEquals(listOf(RoutingAccount(OWNER, "체크카드")), routingAccounts.findOf(setOf(OWNER)))
    }

    @Test
    fun `a routing account the owner never used is refused and nothing is stored`() {
        val settings = listOf(PaymentMethodSetting(OWNER, "신용카드", shared = true, alias = null))

        assertFailsWith<UnknownPaymentMethodException> { service.save(settings, RoutingAccount(OWNER, "남의통장")) }
        assertTrue(repository.stored.isEmpty())
        assertTrue(routingAccounts.stored.isEmpty())
    }

    @Test
    fun `the open pages of the owner's household are told of new settings`() {
        service.save(listOf(PaymentMethodSetting(OWNER, "신용카드", shared = true, alias = null)), routingAccount = null)

        assertEquals(listOf(setOf(OWNER, PARTNER)), told)
    }

    @Test
    fun `the open pages of the owner's household are told of a new routing account`() {
        service.save(emptyList(), RoutingAccount(OWNER, "신용카드"))

        assertEquals(listOf(setOf(OWNER, PARTNER)), told)
    }

    @Test
    fun `no page is told of settings that were refused`() {
        val settings = listOf(PaymentMethodSetting(OWNER, "남의카드", shared = true, alias = null))

        assertFailsWith<UnknownPaymentMethodException> { service.save(settings, routingAccount = null) }

        assertTrue(told.isEmpty())
    }

    /** Knows which payment methods each owner used and keeps their stored settings. */
    private class InMemorySettings(private val used: Map<UserId, List<String>>) : PaymentMethodSettingRepository {
        val stored = linkedMapOf<Pair<UserId, String>, PaymentMethodSetting>()

        override fun findPaymentMethodsOf(userId: UserId): List<PaymentMethodSetting> =
            used[userId].orEmpty().map { method ->
                stored[userId to method] ?: PaymentMethodSetting(userId, method, shared = false, alias = null)
            }

        override fun findSettingsOf(ownerIds: Set<UserId>): List<PaymentMethodSetting> =
            stored.values.filter { it.ownerId in ownerIds }

        override fun save(settings: List<PaymentMethodSetting>): List<PaymentMethodSetting> {
            settings.forEach { stored[it.ownerId to it.paymentMethod] = it }
            return settings
        }
    }

    /** Keeps one routing account per owner. */
    private class InMemoryRoutingAccounts : RoutingAccountRepository {
        val stored = linkedMapOf<UserId, RoutingAccount>()

        override fun findOf(ownerIds: Set<UserId>): List<RoutingAccount> =
            stored.values.filter { it.ownerId in ownerIds }

        override fun save(account: RoutingAccount): RoutingAccount = account.also { stored[it.ownerId] = it }
    }

    /** Runs each unit of work as it comes; the in-memory repositories have no transaction to join. */
    private object RunAtOnce : UnitOfWork {
        override fun <T> execute(work: () -> T): T = work()
    }

    private companion object {
        val OWNER = UserId("member-1")
        val PARTNER = UserId("member-2")
        val HOUSEHOLD = listOf(RegisteredUser(OWNER, "김동훈"), RegisteredUser(PARTNER, "홍승민"))
    }
}
