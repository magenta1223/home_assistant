package com.homeassistant.feature.finance.adapter.outbound.persistence

import org.jetbrains.exposed.sql.Join
import org.jetbrains.exposed.sql.JoinType
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and

/** The transactions, each with its owner's setting of its payment method when there is one. */
internal fun transactionsWithPaymentMethodSettings(): Join =
    FinanceTransactionTable.join(PaymentMethodSettingTable, JoinType.LEFT) {
        (FinanceTransactionTable.userId eq PaymentMethodSettingTable.userId) and
            (FinanceTransactionTable.paymentMethod eq PaymentMethodSettingTable.paymentMethod)
    }
