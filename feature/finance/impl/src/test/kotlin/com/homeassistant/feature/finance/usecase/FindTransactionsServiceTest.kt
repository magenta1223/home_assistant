package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingGrouping
import com.homeassistant.feature.finance.api.port.inbound.TransactionSearch
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionCriteria
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.FlowTotal
import com.homeassistant.feature.finance.port.outbound.SpendingTotal
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import com.homeassistant.sharedkernel.UserId
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class FindTransactionsServiceTest {
    @Test
    fun `the user's own transactions in the given days are found`() {
        val ledger = CriteriaRecordingLedger(listOf(LUNCH, DINNER))

        val found = FindTransactionsService(ledger).find(MEMBER, TransactionSearch(NOV_1, NOV_30, "식비", "치킨"))

        assertEquals(
            FinanceTransactionCriteria(TransactionOwners.All(setOf(MEMBER)), NOV_1.atStartOfDay(), NOV_30.plusDays(1).atStartOfDay(), "식비", "치킨"),
            ledger.criteria.single(),
        )
        assertEquals(listOf(LUNCH, DINNER), found)
    }

    /** Returns [matches] for any criteria and keeps the criteria it was asked for. */
    private class CriteriaRecordingLedger(private val matches: List<FinanceTransaction>) : FinanceTransactionRepository {
        val criteria = mutableListOf<FinanceTransactionCriteria>()

        override fun save(transactions: List<FinanceTransaction>): List<FinanceTransaction> = error("unused")

        override fun findMatching(criteria: FinanceTransactionCriteria): List<FinanceTransaction> {
            this.criteria += criteria
            return matches
        }

        override fun findTotalsBy(grouping: SpendingGrouping, criteria: FinanceTransactionCriteria): List<SpendingTotal> =
            error("unused")

        override fun findFlowTotals(criteria: FinanceTransactionCriteria): List<FlowTotal> = error("unused")
    }

    private companion object {
        val MEMBER = UserId("member-1")
        val NOV_1: LocalDate = LocalDate.of(2026, 11, 1)
        val NOV_30: LocalDate = LocalDate.of(2026, 11, 30)
        val LUNCH = FinanceTransaction(
            ownerId = MEMBER,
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
        val DINNER = LUNCH.copy(
            occurredAt = LocalDateTime.of(2026, 11, 3, 19, 5, 0),
            description = "동네 치킨",
            amount = -21_000,
            memo = "가족 저녁",
        )
    }
}
