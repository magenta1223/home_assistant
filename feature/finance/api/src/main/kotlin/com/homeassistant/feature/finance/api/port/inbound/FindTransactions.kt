package com.homeassistant.feature.finance.api.port.inbound

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.sharedkernel.UserId
import java.time.LocalDate

/** Lets an agent look up household finance transactions while it answers a user. */
fun interface FindTransactions {
    /** The transactions of [userId] matching [search], oldest first. */
    fun find(userId: UserId, search: TransactionSearch): List<FinanceTransaction>
}

/**
 * Transactions from [from] through [to], both inclusive; when given, only those in [category] (a major or minor
 * category) and only those whose description contains [merchant].
 */
data class TransactionSearch(
    val from: LocalDate,
    val to: LocalDate,
    val category: String? = null,
    val merchant: String? = null,
) {
    init {
        require(!to.isBefore(from)) { "to must not be before from" }
    }
}
