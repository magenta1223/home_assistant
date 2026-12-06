package com.homeassistant.adapter.outbound.persistence.db.tables

import org.jetbrains.exposed.sql.Table

internal object RoutingAccountTable : Table("finance_routing_accounts") {
    val userId = text("user_id")
    val paymentMethod = text("payment_method")
    override val primaryKey = PrimaryKey(userId)
}
