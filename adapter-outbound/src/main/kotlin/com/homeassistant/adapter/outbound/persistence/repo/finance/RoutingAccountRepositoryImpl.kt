package com.homeassistant.adapter.outbound.persistence.repo.finance

import com.homeassistant.adapter.outbound.persistence.db.SqliteDatabases
import com.homeassistant.adapter.outbound.persistence.db.tables.RoutingAccountTable
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.upsert

internal class RoutingAccountRepositoryImpl(private val db: SqliteDatabases) : RoutingAccountRepository {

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
