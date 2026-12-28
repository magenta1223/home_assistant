package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.port.inbound.ImportFinanceTransactions
import com.homeassistant.feature.finance.collaborator.SpendingUpdates
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository

/** Stores imported ledger transactions in [financeTransactions], telling open pages through [spendingUpdates]. */
class ImportFinanceTransactionsService(
    private val financeTransactions: FinanceTransactionRepository,
    private val spendingUpdates: SpendingUpdates,
) : ImportFinanceTransactions {

    /** Saves [transactions] and returns how many were saved; an empty import writes nothing. */
    override fun import(transactions: List<FinanceTransaction>): Int {
        if (transactions.isEmpty()) return 0
        val owners = transactions.mapTo(hashSetOf(), FinanceTransaction::ownerId)
        return spendingUpdates.publishAfter(owners) { financeTransactions.save(transactions).size }
    }
}
