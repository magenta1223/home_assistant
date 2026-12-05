package com.homeassistant.feature.finance.usecase

import com.homeassistant.application.port.inbound.finance.FindTransactions
import com.homeassistant.application.port.inbound.finance.TransactionSearch
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionCriteria
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import com.homeassistant.domain.finance.FinanceTransaction
import com.homeassistant.domain.identity.UserId

/** Finds a user's own transactions in [transactions]. */
class FindTransactionsService(
    private val transactions: FinanceTransactionRepository,
) : FindTransactions {
    override fun find(userId: UserId, search: TransactionSearch): List<FinanceTransaction> =
        transactions.findMatching(criteria(userId, search))

    private fun criteria(userId: UserId, search: TransactionSearch) = FinanceTransactionCriteria(
        owners = TransactionOwners.All(setOf(userId)),
        from = search.from.atStartOfDay(),
        to = search.to.plusDays(1).atStartOfDay(),
        category = search.category,
        descriptionContains = search.merchant,
    )
}
