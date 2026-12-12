package com.homeassistant.adapter.outbound.persistence.repo.finance

import com.homeassistant.adapter.outbound.persistence.repo.RepositoryFactory
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionCriteria
import com.homeassistant.feature.finance.port.outbound.FlowDirection
import com.homeassistant.feature.finance.port.outbound.FlowTotal
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class RoutingFlowRepositoryTest {
    @Test
    fun `only the month's transactions of each owner's routing account are found`() = withStores { stores ->
        stores.financeTransactions.save(listOf(SALARY, RENT, GROCERIES, CARD_LUNCH, OCTOBER_RENT, PARTNERS_RENT))
        stores.routingAccounts.save(RoutingAccount(OWNER, "생활비통장"))

        assertEquals(
            listOf(SALARY, RENT, GROCERIES),
            stores.financeTransactions.findMatching(routedInNovember(setOf(OWNER, PARTNER))),
        )
    }

    @Test
    fun `flow totals sum each owner's money in and out per major category and currency, the largest first`() =
        withStores { stores ->
            val dollarRefund = SALARY.copy(majorCategory = "환급", amount = 30, currency = "USD")
            val partnersSalary = PARTNERS_RENT.copy(majorCategory = "급여", amount = 2_000_000)
            stores.financeTransactions.save(
                listOf(SALARY, RENT, GROCERIES, CARD_LUNCH, OCTOBER_RENT, dollarRefund, PARTNERS_RENT, partnersSalary),
            )
            stores.routingAccounts.save(RoutingAccount(OWNER, "생활비통장"))
            stores.routingAccounts.save(RoutingAccount(PARTNER, "생활비통장"))

            assertEquals(
                listOf(
                    FlowTotal(OWNER, FlowDirection.INCOMING, "급여", "KRW", 3_000_000, 1),
                    FlowTotal(OWNER, FlowDirection.INCOMING, "환급", "USD", 30, 1),
                    FlowTotal(OWNER, FlowDirection.OUTGOING, "주거", "KRW", -1_000_000, 1),
                    FlowTotal(OWNER, FlowDirection.OUTGOING, "식비", "KRW", -150_000, 1),
                    FlowTotal(PARTNER, FlowDirection.INCOMING, "급여", "KRW", 2_000_000, 1),
                    FlowTotal(PARTNER, FlowDirection.OUTGOING, "주거", "KRW", -500_000, 1),
                ),
                stores.financeTransactions.findFlowTotals(routedInNovember(setOf(OWNER, PARTNER))),
            )
        }

    private fun routedInNovember(owners: Set<UserId>) = FinanceTransactionCriteria(
        TransactionOwners.ThroughRoutingAccount(owners),
        LocalDateTime.of(2026, 11, 1, 0, 0),
        LocalDateTime.of(2026, 12, 1, 0, 0),
    )

    private fun withStores(test: (RepositoryStores) -> Unit) {
        val path = Files.createTempFile("routing-flow", ".db")
        try {
            test(RepositoryFactory.create(DatabaseFactory.init(path.toString())))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val OWNER = UserId("member-1")
        val PARTNER = UserId("member-2")
        val SALARY = FinanceTransaction(
            ownerId = OWNER,
            occurredAt = LocalDateTime.of(2026, 11, 1, 0, 0, 0),
            type = "수입",
            majorCategory = "급여",
            minorCategory = "월급",
            description = "회사",
            amount = 3_000_000,
            currency = "KRW",
            paymentMethod = "생활비통장",
            memo = null,
        )
        val RENT = SALARY.copy(
            occurredAt = LocalDateTime.of(2026, 11, 5, 9, 0, 0),
            type = "이체",
            majorCategory = "주거",
            minorCategory = "월세",
            description = "집주인",
            amount = -1_000_000,
        )
        val GROCERIES = SALARY.copy(
            occurredAt = LocalDateTime.of(2026, 11, 30, 23, 59, 59),
            type = "이체",
            majorCategory = "식비",
            minorCategory = "장보기",
            description = "식비통장",
            amount = -150_000,
        )
        val CARD_LUNCH = GROCERIES.copy(
            occurredAt = LocalDateTime.of(2026, 11, 10, 12, 0, 0),
            type = "지출",
            description = "김밥천국",
            amount = -8_000,
            paymentMethod = "신용카드",
        )
        val OCTOBER_RENT = RENT.copy(occurredAt = LocalDateTime.of(2026, 10, 31, 23, 59, 59))
        val PARTNERS_RENT = RENT.copy(ownerId = PARTNER, amount = -500_000)
    }
}
