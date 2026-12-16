package com.homeassistant.feature.finance.adapter.outbound.persistence

import com.homeassistant.feature.finance.api.domain.PaymentMethodSetting
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.batchUpsert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll

/** Keeps in [db] which payment methods each user shares with their household and what they call them. */
class PaymentMethodSettingRepositoryImpl(private val db: SqliteDatabases) : PaymentMethodSettingRepository {

    override fun findPaymentMethodsOf(userId: UserId): List<PaymentMethodSetting> = db.read {
        transactionsWithPaymentMethodSettings()
            .select(FinanceTransactionTable.paymentMethod, PaymentMethodSettingTable.shared, PaymentMethodSettingTable.alias)
            .withDistinct()
            .where { FinanceTransactionTable.userId eq userId.value }
            .orderBy(FinanceTransactionTable.paymentMethod)
            .map {
                PaymentMethodSetting(
                    ownerId = userId,
                    paymentMethod = it[FinanceTransactionTable.paymentMethod],
                    shared = it.getOrNull(PaymentMethodSettingTable.shared) ?: false,
                    alias = it[PaymentMethodSettingTable.alias],
                )
            }
    }

    override fun findSettingsOf(ownerIds: Set<UserId>): List<PaymentMethodSetting> = db.read {
        PaymentMethodSettingTable.selectAll()
            .where { PaymentMethodSettingTable.userId inList ownerIds.map(UserId::value) }
            .map { it.toPaymentMethodSetting() }
    }

    override fun save(settings: List<PaymentMethodSetting>): List<PaymentMethodSetting> = db.write {
        PaymentMethodSettingTable.batchUpsert(settings, shouldReturnGeneratedValues = false) { setting ->
            this[PaymentMethodSettingTable.userId] = setting.ownerId.value
            this[PaymentMethodSettingTable.paymentMethod] = setting.paymentMethod
            this[PaymentMethodSettingTable.shared] = setting.shared
            this[PaymentMethodSettingTable.alias] = setting.alias
        }
        settings
    }

    private fun ResultRow.toPaymentMethodSetting() = PaymentMethodSetting(
        ownerId = UserId(this[PaymentMethodSettingTable.userId]),
        paymentMethod = this[PaymentMethodSettingTable.paymentMethod],
        shared = this[PaymentMethodSettingTable.shared],
        alias = this[PaymentMethodSettingTable.alias],
    )
}
