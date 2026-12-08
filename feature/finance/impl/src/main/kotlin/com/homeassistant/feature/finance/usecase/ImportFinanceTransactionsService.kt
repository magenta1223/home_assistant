package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.port.inbound.ImportFinanceTransactions
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository

/** Stores imported ledger transactions in the [FinanceTransactionRepository]. */
class ImportFinanceTransactionsService(
    private val financeTransactions: FinanceTransactionRepository,
) : ImportFinanceTransactions {

    /** Saves [transactions] and returns how many were saved; an empty import writes nothing. */
    override fun import(transactions: List<FinanceTransaction>): Int {
        if (transactions.isEmpty()) return 0
        return financeTransactions.save(transactions).size
    }
}
