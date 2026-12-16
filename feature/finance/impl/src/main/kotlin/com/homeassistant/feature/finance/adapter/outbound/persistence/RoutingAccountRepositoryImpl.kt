package com.homeassistant.feature.finance.adapter.outbound.persistence

import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.upsert

/** Keeps in [db] the routing account each user designated. */
class RoutingAccountRepositoryImpl(private val db: SqliteDatabases) : RoutingAccountRepository {

    override fun findOf(ownerIds: Set<UserId>): List<RoutingAccount> = db.read {
        RoutingAccountTable.selectAll()
            .where { RoutingAccountTable.userId inList ownerIds.map(UserId::value) }
            .map { it.toRoutingAccount() }
    }

    override fun save(account: RoutingAccount): RoutingAccount = db.write {
        RoutingAccountTable.upsert {
            it[userId] = account.ownerId.value
            it[paymentMethod] = account.paymentMethod
        }
        account
    }

    private fun ResultRow.toRoutingAccount() = RoutingAccount(
        ownerId = UserId(this[RoutingAccountTable.userId]),
        paymentMethod = this[RoutingAccountTable.paymentMethod],
    )
}
