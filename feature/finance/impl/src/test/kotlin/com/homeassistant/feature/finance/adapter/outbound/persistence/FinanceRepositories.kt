package com.homeassistant.feature.finance.adapter.outbound.persistence

import com.homeassistant.feature.finance.adapter.outbound.FinanceTransactionRepositoryImpl
import com.homeassistant.feature.finance.adapter.outbound.PaymentMethodSettingRepositoryImpl
import com.homeassistant.feature.finance.adapter.outbound.RoutingAccountRepositoryImpl
import com.homeassistant.platform.persistence.SqliteDatabases

/** The finance repositories over one test database [db]. */
internal class FinanceRepositories(db: SqliteDatabases) {
    val financeTransactions = FinanceTransactionRepositoryImpl(db)
    val paymentMethodSettings = PaymentMethodSettingRepositoryImpl(db)
    val routingAccounts = RoutingAccountRepositoryImpl(db)
}
