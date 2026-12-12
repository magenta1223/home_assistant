package com.homeassistant.adapter.outbound.persistence.repo

import com.homeassistant.feature.chat.port.outbound.ChatSessionRepository
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository

data class RepositoryStores(
    val chatSessions: ChatSessionRepository,
    val financeTransactions: FinanceTransactionRepository,
    val paymentMethodSettings: PaymentMethodSettingRepository,
    val routingAccounts: RoutingAccountRepository,
)
