package com.homeassistant.adapter.outbound.persistence.repo.finance

import com.homeassistant.adapter.outbound.persistence.repo.RepositoryFactory
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class RoutingAccountRepositoryTest {
    @Test
    fun `the routing accounts of the given owners are found, and an owner without one has none`() = withStores { stores ->
        stores.routingAccounts.save(RoutingAccount(OWNER, "생활비통장"))
        stores.routingAccounts.save(RoutingAccount(STRANGER, "월급통장"))

        assertEquals(
            listOf(RoutingAccount(OWNER, "생활비통장")),
            stores.routingAccounts.findOf(setOf(OWNER, PARTNER)),
        )
    }

    @Test
    fun `designating another routing account replaces the owner's one`() = withStores { stores ->
        stores.routingAccounts.save(RoutingAccount(OWNER, "생활비통장"))

        stores.routingAccounts.save(RoutingAccount(OWNER, "월급통장"))

        assertEquals(listOf(RoutingAccount(OWNER, "월급통장")), stores.routingAccounts.findOf(setOf(OWNER)))
    }

    private fun withStores(test: (RepositoryStores) -> Unit) {
        val path = Files.createTempFile("routing-accounts", ".db")
        try {
            test(RepositoryFactory.create(DatabaseFactory.init(path.toString())))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val OWNER = UserId("member-1")
        val PARTNER = UserId("member-2")
        val STRANGER = UserId("stranger")
    }
}
