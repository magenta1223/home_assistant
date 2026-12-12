package com.homeassistant.adapter.outbound.persistence.repo

import com.homeassistant.adapter.outbound.persistence.repo.chat.ChatSessionRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.finance.FinanceTransactionRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.finance.PaymentMethodSettingRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.finance.RoutingAccountRepositoryImpl
import com.homeassistant.platform.persistence.SqliteDatabases

object RepositoryFactory {
    /** Builds the repositories that read and write [db]. */
    fun create(db: SqliteDatabases): RepositoryStores {
        return RepositoryStores(
            chatSessions = ChatSessionRepositoryImpl(db),
            financeTransactions = FinanceTransactionRepositoryImpl(db),
            paymentMethodSettings = PaymentMethodSettingRepositoryImpl(db),
            routingAccounts = RoutingAccountRepositoryImpl(db),
        )
    }
}
