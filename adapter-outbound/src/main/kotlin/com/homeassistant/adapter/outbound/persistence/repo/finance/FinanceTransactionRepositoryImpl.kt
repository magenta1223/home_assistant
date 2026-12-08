package com.homeassistant.adapter.outbound.persistence.repo.finance

import com.homeassistant.adapter.outbound.persistence.db.SqliteDatabases
import com.homeassistant.adapter.outbound.persistence.db.tables.FinanceTransactionTable
import com.homeassistant.adapter.outbound.persistence.db.tables.PaymentMethodSettingTable
import com.homeassistant.adapter.outbound.persistence.db.tables.RoutingAccountTable
import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingGrouping
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionCriteria
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.FlowDirection
import com.homeassistant.feature.finance.port.outbound.FlowTotal
import com.homeassistant.feature.finance.port.outbound.SpendingTotal
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.sql.Case
import org.jetbrains.exposed.sql.Coalesce
import org.jetbrains.exposed.sql.CustomFunction
import org.jetbrains.exposed.sql.ExpressionWithColumnType
import org.jetbrains.exposed.sql.Join
import org.jetbrains.exposed.sql.JoinType
import org.jetbrains.exposed.sql.LikePattern
import org.jetbrains.exposed.sql.LongColumnType
import org.jetbrains.exposed.sql.Op
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greater
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greaterEq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.isNotNull
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.SqlExpressionBuilder.like
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.batchUpsert
import org.jetbrains.exposed.sql.count
import org.jetbrains.exposed.sql.or
import org.jetbrains.exposed.sql.stringLiteral
import org.jetbrains.exposed.sql.sum
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

internal class FinanceTransactionRepositoryImpl(private val db: SqliteDatabases) : FinanceTransactionRepository {

    override fun save(transactions: List<FinanceTransaction>): List<FinanceTransaction> = db.write {
        val saved = transactions.associateBy { it.ownerId to it.transactionKey }.values.toList()
        FinanceTransactionTable.batchUpsert(
            saved,
            FinanceTransactionTable.userId,
            FinanceTransactionTable.transactionKey,
            onUpdate = {
                it[FinanceTransactionTable.type] = insertValue(FinanceTransactionTable.type)
                it[FinanceTransactionTable.majorCategory] = insertValue(FinanceTransactionTable.majorCategory)
                it[FinanceTransactionTable.minorCategory] = insertValue(FinanceTransactionTable.minorCategory)
                it[FinanceTransactionTable.memo] = insertValue(FinanceTransactionTable.memo)
            },
            shouldReturnGeneratedValues = false,
        ) { transaction ->
            this[FinanceTransactionTable.userId] = transaction.ownerId.value
            this[FinanceTransactionTable.transactionKey] = transaction.transactionKey
            this[FinanceTransactionTable.occurredAt] = transaction.occurredAt.toEpochMillis()
            this[FinanceTransactionTable.type] = transaction.type
            this[FinanceTransactionTable.majorCategory] = transaction.majorCategory
            this[FinanceTransactionTable.minorCategory] = transaction.minorCategory
            this[FinanceTransactionTable.description] = transaction.description
            this[FinanceTransactionTable.amount] = transaction.amount
            this[FinanceTransactionTable.currency] = transaction.currency
            this[FinanceTransactionTable.paymentMethod] = transaction.paymentMethod
            this[FinanceTransactionTable.memo] = transaction.memo
        }
        saved
    }

    override fun findMatching(criteria: FinanceTransactionCriteria): List<FinanceTransaction> = db.read {
        transactionsWithAccounts()
            .select(FinanceTransactionTable.columns)
            .where { matching(criteria) }
            .orderBy(FinanceTransactionTable.occurredAt)
            .map { it.toFinanceTransaction() }
    }

    override fun findTotalsBy(grouping: SpendingGrouping, criteria: FinanceTransactionCriteria): List<SpendingTotal> =
        db.read {
            val name = grouping.groupedName()
            val amount = FinanceTransactionTable.amount.sum()
            val count = FinanceTransactionTable.amount.count()
            transactionsWithAccounts()
                .select(name, FinanceTransactionTable.currency, amount, count)
                .where { matching(criteria) }
                .groupBy(name, FinanceTransactionTable.currency)
                .orderBy(amount to SortOrder.ASC, name to SortOrder.ASC, FinanceTransactionTable.currency to SortOrder.ASC)
                .map {
                    SpendingTotal(
                        name = it[name],
                        currency = it[FinanceTransactionTable.currency],
                        amount = checkNotNull(it[amount]),
                        count = it[count].toInt(),
                    )
                }
        }

    override fun findFlowTotals(criteria: FinanceTransactionCriteria): List<FlowTotal> = db.read {
        val direction = Case()
            .When(FinanceTransactionTable.amount greater 0L, stringLiteral(FlowDirection.INCOMING.name))
            .Else(stringLiteral(FlowDirection.OUTGOING.name))
        val amount = FinanceTransactionTable.amount.sum()
        val size = CustomFunction("ABS", LongColumnType(), amount)
        val count = FinanceTransactionTable.amount.count()
        val grouping = listOf(
            FinanceTransactionTable.userId,
            direction,
            FinanceTransactionTable.majorCategory,
            FinanceTransactionTable.currency,
        )
        transactionsWithAccounts()
            .select(grouping + amount + count)
            .where { matching(criteria) }
            .groupBy(*grouping.toTypedArray())
            .orderBy(
                FinanceTransactionTable.userId to SortOrder.ASC,
                direction to SortOrder.ASC,
                size to SortOrder.DESC,
                FinanceTransactionTable.majorCategory to SortOrder.ASC,
                FinanceTransactionTable.currency to SortOrder.ASC,
            )
            .map {
                FlowTotal(
                    ownerId = UserId(it[FinanceTransactionTable.userId]),
                    direction = FlowDirection.valueOf(it[direction]),
                    majorCategory = it[FinanceTransactionTable.majorCategory],
                    currency = it[FinanceTransactionTable.currency],
                    amount = checkNotNull(it[amount]),
                    count = it[count].toInt(),
                )
            }
    }

    /** The transactions with their owners' setting of their payment method and the routing account they designated. */
    private fun transactionsWithAccounts(): Join =
        transactionsWithPaymentMethodSettings().join(RoutingAccountTable, JoinType.LEFT) {
            (FinanceTransactionTable.userId eq RoutingAccountTable.userId) and
                (FinanceTransactionTable.paymentMethod eq RoutingAccountTable.paymentMethod)
        }

    /** The name a transaction is grouped under: its major category, or its payment method's alias or name. */
    private fun SpendingGrouping.groupedName(): ExpressionWithColumnType<String> = when (this) {
        SpendingGrouping.CATEGORY -> FinanceTransactionTable.majorCategory
        SpendingGrouping.PAYMENT_METHOD -> Coalesce(PaymentMethodSettingTable.alias, FinanceTransactionTable.paymentMethod)
    }

    /** The SQL condition of [criteria]; a criterion that is not given adds no condition. */
    private fun matching(criteria: FinanceTransactionCriteria): Op<Boolean> =
        listOfNotNull(
            ownedBy(criteria.owners),
            FinanceTransactionTable.occurredAt greaterEq criteria.from.toEpochMillis(),
            FinanceTransactionTable.occurredAt less criteria.to.toEpochMillis(),
            criteria.category?.let {
                (FinanceTransactionTable.majorCategory eq it) or (FinanceTransactionTable.minorCategory eq it)
            },
            criteria.descriptionContains?.let { FinanceTransactionTable.description like containing(it) },
            criteria.type?.let { FinanceTransactionTable.type eq it },
        ).reduce(Op<Boolean>::and)

    /**
     * The transactions of [owners]; for shared ones, only those paid with a payment method its owner shares, and for
     * routed ones, only those paid or received with the owner's routing account.
     */
    private fun ownedBy(owners: TransactionOwners): Op<Boolean> {
        val ofOwners = FinanceTransactionTable.userId inList owners.userIds.map(UserId::value)
        return when (owners) {
            is TransactionOwners.All -> ofOwners
            is TransactionOwners.SharedBy -> ofOwners and (PaymentMethodSettingTable.shared eq true)
            is TransactionOwners.ThroughRoutingAccount -> ofOwners and RoutingAccountTable.userId.isNotNull()
        }
    }

    /** Matches text that contains [part] anywhere, with the wildcards in [part] taken literally. */
    private fun containing(part: String): LikePattern =
        LikePattern("%", ESCAPE) + LikePattern.ofLiteral(part, ESCAPE) + "%"

    private fun ResultRow.toFinanceTransaction(): FinanceTransaction = FinanceTransaction(
        ownerId = UserId(this[FinanceTransactionTable.userId]),
        occurredAt = this[FinanceTransactionTable.occurredAt].toLocalDateTime(),
        type = this[FinanceTransactionTable.type],
        majorCategory = this[FinanceTransactionTable.majorCategory],
        minorCategory = this[FinanceTransactionTable.minorCategory],
        description = this[FinanceTransactionTable.description],
        amount = this[FinanceTransactionTable.amount],
        currency = this[FinanceTransactionTable.currency],
        paymentMethod = this[FinanceTransactionTable.paymentMethod],
        memo = this[FinanceTransactionTable.memo],
    )

    private fun LocalDateTime.toEpochMillis(): Long = atZone(LEDGER_ZONE).toInstant().toEpochMilli()

    private fun Long.toLocalDateTime(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(this), LEDGER_ZONE)

    private companion object {
        /** The zone of [FinanceTransaction.occurredAt]. */
        val LEDGER_ZONE: ZoneId = ZoneId.of("Asia/Seoul")

        /** Escapes the wildcards of a description filter so that they match literally. */
        const val ESCAPE = '\\'
    }
}
