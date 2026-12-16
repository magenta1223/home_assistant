package com.homeassistant.feature.finance.adapter.outbound.persistence

import org.jetbrains.exposed.v1.core.Table

internal object PaymentMethodSettingTable : Table("finance_payment_method_settings") {
    val userId = text("user_id")
    val paymentMethod = text("payment_method")
    val shared = bool("shared").default(false)
    val alias = text("alias").nullable()
    override val primaryKey = PrimaryKey(userId, paymentMethod)
}
