package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingGrouping
import com.homeassistant.feature.finance.collaborator.SpendingUpdates
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionCriteria
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.FlowTotal
import com.homeassistant.feature.finance.port.outbound.SpendingTotal
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class ImportFinanceTransactionsServiceTest {
    private val told = mutableListOf<Set<UserId>>()
    private val spendingUpdates = SpendingUpdates({ HOUSEHOLD }) { _, viewers -> told += viewers }

    @Test
    fun `imported transactions are counted once per key and found in their owner's ledger`() {
        val ledger = InMemoryLedger()

        val savedCount = ImportFinanceTransactionsService(ledger, spendingUpdates).import(listOf(LUNCH, LUNCH))

        assertEquals(1, savedCount)
        assertEquals(listOf(LUNCH), ledger.findMatching(FinanceTransactionCriteria(TransactionOwners.All(setOf(OWNER)), NOVEMBER_START, DECEMBER_START)))
    }

    @Test
    fun `an empty import writes nothing and tells no page`() {
        val ledger = InMemoryLedger()

        val savedCount = ImportFinanceTransactionsService(ledger, spendingUpdates).import(emptyList())

        assertEquals(0, savedCount)
        assertEquals(0, ledger.saveCount)
        assertEquals(emptyList(), told)
    }

    @Test
    fun `the open pages of the owner's household are told of an import`() {
        ImportFinanceTransactionsService(InMemoryLedger(), spendingUpdates).import(listOf(LUNCH))

        assertEquals(listOf(setOf(OWNER, PARTNER)), told)
    }

    private class InMemoryLedger : FinanceTransactionRepository {
        private val stored = linkedMapOf<Pair<UserId, String>, FinanceTransaction>()
        var saveCount = 0
            private set

        override fun save(transactions: List<FinanceTransaction>): List<FinanceTransaction> {
            saveCount++
            val saved = transactions.associateBy { it.ownerId to it.transactionKey }
            stored.putAll(saved)
            return saved.values.toList()
        }

        override fun findMatching(criteria: FinanceTransactionCriteria): List<FinanceTransaction> =
            stored.values
                .filter { it.ownerId in criteria.owners.userIds && it.occurredAt >= criteria.from && it.occurredAt < criteria.to }
                .sortedBy { it.occurredAt }

        override fun findTotalsBy(grouping: SpendingGrouping, criteria: FinanceTransactionCriteria): List<SpendingTotal> =
            error("unused")

        override fun findFlowTotals(criteria: FinanceTransactionCriteria): List<FlowTotal> = error("unused")
    }

    private companion object {
        val OWNER = UserId("member-1")
        val PARTNER = UserId("member-2")
        val HOUSEHOLD = listOf(RegisteredUser(OWNER, "김동훈"), RegisteredUser(PARTNER, "홍승민"))
        val NOVEMBER_START: LocalDateTime = LocalDateTime.of(2026, 11, 1, 0, 0)
        val DECEMBER_START: LocalDateTime = LocalDateTime.of(2026, 12, 1, 0, 0)
        val LUNCH = FinanceTransaction(
            ownerId = OWNER,
            occurredAt = LocalDateTime.of(2026, 11, 3, 12, 30, 15),
            type = "지출",
            majorCategory = "식비",
            minorCategory = "한식",
            description = "김밥천국",
            amount = -8_000,
            currency = "KRW",
            paymentMethod = "신용카드",
            memo = null,
        )
    }
}
