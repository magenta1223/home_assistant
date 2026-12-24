package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.sharedkernel.UserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RoutingAccountsServiceTest {
    @Test
    fun `a user has the routing account they designated, or none`() {
        val designated = RoutingAccount(UserId("member-1"), "생활비통장")
        val service = RoutingAccountsService(StoredRoutingAccounts(listOf(designated)))

        assertEquals(designated, service.findOf(designated.ownerId))
        assertNull(service.findOf(UserId("member-2")))
    }

    /** Answers with the given stored [accounts]. */
    private class StoredRoutingAccounts(private val accounts: List<RoutingAccount>) : RoutingAccountRepository {
        override fun findOf(ownerIds: Set<UserId>): List<RoutingAccount> = accounts.filter { it.ownerId in ownerIds }

        override fun save(account: RoutingAccount): RoutingAccount = error("unused")
    }
}
