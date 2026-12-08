package com.homeassistant.feature.finance.api.port.inbound

import com.homeassistant.feature.finance.api.domain.FinanceTransaction

/** Brings transactions read from a household finance ledger into storage. */
fun interface ImportFinanceTransactions {
    /**
     * Stores [transactions] under their owners. A transaction imported before takes the submitted type, categories
     * and memo; earlier transactions missing from [transactions] stay stored. Returns how many distinct transactions
     * were saved.
     */
    fun import(transactions: List<FinanceTransaction>): Int
}
