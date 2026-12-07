package com.homeassistant.app.services

import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.feature.finance.usecase.FindMonthlyRoutingFlowService
import com.homeassistant.feature.finance.usecase.FindMonthlySpendingService
import com.homeassistant.feature.finance.usecase.FindTransactionsService
import com.homeassistant.feature.finance.usecase.ImportFinanceTransactionsService
import com.homeassistant.feature.finance.usecase.PaymentMethodSettingsService
import com.homeassistant.feature.finance.usecase.RoutingAccountsService

/** Assembles the household finance ledger. */
internal class FinanceModule(repositories: RepositoryStores) {
    /** Imports ledger transactions into storage. */
    val importTransactions = ImportFinanceTransactionsService(repositories.financeTransactions)

    /** Shows the spending of a month of a user or of their household. */
    val findMonthlySpending = FindMonthlySpendingService(
        repositories.financeTransactions,
        repositories.financeHouseholdMembers,
        repositories.paymentMethodSettings,
    )

    /** Shows how money flowed through the routing account of a user, or of each member of their household, in a month. */
    val findMonthlyRoutingFlow = FindMonthlyRoutingFlowService(
        repositories.financeTransactions,
        repositories.financeHouseholdMembers,
        repositories.routingAccounts,
        repositories.paymentMethodSettings,
    )

    /** Finds a user's own transactions, which agents look up with the context tools during a turn. */
    val findTransactions = FindTransactionsService(repositories.financeTransactions)

    /** Keeps which payment methods each user shares with their household and what they call them. */
    val paymentMethodSettings = PaymentMethodSettingsService(repositories.paymentMethodSettings)

    /** Keeps the routing account each user designated among the payment methods they used. */
    val routingAccounts = RoutingAccountsService(repositories.routingAccounts, repositories.paymentMethodSettings)
}
