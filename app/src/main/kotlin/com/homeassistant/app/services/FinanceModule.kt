package com.homeassistant.app.services

import com.homeassistant.feature.finance.adapter.outbound.identity.IdentityHouseholdMembers
import com.homeassistant.feature.finance.adapter.outbound.persistence.FinanceTransactionRepositoryImpl
import com.homeassistant.feature.finance.adapter.outbound.persistence.PaymentMethodSettingRepositoryImpl
import com.homeassistant.feature.finance.adapter.outbound.persistence.RoutingAccountRepositoryImpl
import com.homeassistant.feature.finance.usecase.FindMonthlyRoutingFlowService
import com.homeassistant.feature.finance.usecase.FindMonthlySpendingService
import com.homeassistant.feature.finance.usecase.FindTransactionsService
import com.homeassistant.feature.finance.usecase.ImportFinanceTransactionsService
import com.homeassistant.feature.finance.usecase.PaymentMethodSettingsService
import com.homeassistant.feature.finance.usecase.RoutingAccountsService
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.platform.persistence.SqliteDatabases

/** Assembles the household finance ledger kept in [db]. */
internal class FinanceModule(db: SqliteDatabases, households: Households) {
    private val householdMembers = IdentityHouseholdMembers(households)
    private val transactions = FinanceTransactionRepositoryImpl(db)
    private val paymentMethods = PaymentMethodSettingRepositoryImpl(db)
    private val routingAccountStore = RoutingAccountRepositoryImpl(db)

    /** Imports ledger transactions into storage. */
    val importTransactions = ImportFinanceTransactionsService(transactions)

    /** Shows the spending of a month of a user or of their household. */
    val findMonthlySpending = FindMonthlySpendingService(
        transactions,
        householdMembers,
        paymentMethods,
    )

    /** Shows how money flowed through the routing account of a user, or of each member of their household, in a month. */
    val findMonthlyRoutingFlow = FindMonthlyRoutingFlowService(
        transactions,
        householdMembers,
        routingAccountStore,
        paymentMethods,
    )

    /** Finds a user's own transactions, which agents look up with the context tools during a turn. */
    val findTransactions = FindTransactionsService(transactions)

    /**
     * Keeps which payment methods each user shares with their household, what they call them, and which one is their
     * routing account.
     */
    val paymentMethodSettings = PaymentMethodSettingsService(paymentMethods, routingAccountStore, unitOfWork = db)

    /** Tells which routing account each user designated. */
    val routingAccounts = RoutingAccountsService(routingAccountStore)
}
