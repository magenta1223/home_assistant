package com.homeassistant.feature.finance.adapter.outbound.persistence

import org.jetbrains.exposed.v1.core.Join
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq

/** The transactions, each with its owner's setting of its payment method when there is one. */
internal fun transactionsWithPaymentMethodSettings(): Join =
    FinanceTransactionTable.join(PaymentMethodSettingTable, JoinType.LEFT) {
        (FinanceTransactionTable.userId eq PaymentMethodSettingTable.userId) and
            (FinanceTransactionTable.paymentMethod eq PaymentMethodSettingTable.paymentMethod)
    }
