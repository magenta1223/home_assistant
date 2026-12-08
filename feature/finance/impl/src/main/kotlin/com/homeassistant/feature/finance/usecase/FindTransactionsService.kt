package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.port.inbound.FindTransactions
import com.homeassistant.feature.finance.api.port.inbound.TransactionSearch
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionCriteria
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import com.homeassistant.sharedkernel.UserId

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
