package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.PaymentMethodSetting
import com.homeassistant.feature.finance.api.domain.SpendingGrouping
import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.feature.finance.api.port.inbound.FoundTransactions
import com.homeassistant.feature.finance.api.port.inbound.SpendingTransaction
import com.homeassistant.feature.finance.api.port.inbound.TransactionSearch
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionCriteria
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.FlowTotal
import com.homeassistant.feature.finance.port.outbound.HouseholdMembers
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.SpendingTotal
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class FindTransactionsServiceTest {
    @Test
    fun `the user's own transactions of every type are found in their own scope`() {
        val ledger = CriteriaRecordingLedger(listOf(LUNCH, DINNER))

        val found = service(ledger).find(MEMBER, TransactionSearch(SpendingScope.MINE, NOV_1, NOV_30, "식비", "치킨"))

        assertEquals(novemberCriteria(TransactionOwners.All(setOf(MEMBER)), type = null), ledger.criteria.single())
        assertEquals(FoundTransactions(emptyList(), listOf(named(LUNCH), named(DINNER))), found)
    }

    @Test
    fun `the household scope finds only shared expenses, so income into a shared account stays with its owner`() {
        val partnerDinner = DINNER.copy(ownerId = PARTNER.userId)
        val ledger = CriteriaRecordingLedger(listOf(LUNCH, partnerDinner))

        val found = service(ledger)
            .find(MEMBER, TransactionSearch(SpendingScope.HOUSEHOLD, NOV_1, NOV_30, "식비", "치킨"))

        assertEquals(
            novemberCriteria(
                TransactionOwners.SharedBy(setOf(PARTNER.userId, MEMBER)),
                type = FinanceTransaction.EXPENSE_TYPE,
            ),
            ledger.criteria.single(),
        )
        assertEquals(FoundTransactions(listOf(PARTNER, SELF), listOf(named(LUNCH), named(partnerDinner))), found)
    }

    @Test
    fun `someone in no household finds their own expenses in the household scope`() {
        val ledger = CriteriaRecordingLedger(listOf(LUNCH))

        val found = service(ledger, household = HouseholdMembers { emptyList() })
            .find(MEMBER, TransactionSearch(SpendingScope.HOUSEHOLD, NOV_1, NOV_30, "식비", "치킨"))

        assertEquals(
            novemberCriteria(TransactionOwners.All(setOf(MEMBER)), type = FinanceTransaction.EXPENSE_TYPE),
            ledger.criteria.single(),
        )
        assertEquals(FoundTransactions(emptyList(), listOf(named(LUNCH))), found)
    }

    @Test
    fun `a payment method its owner gave an alias is shown to the family by the alias only`() {
        val partnerDinner = DINNER.copy(ownerId = PARTNER.userId)
        val settings = StoredSettings(
            listOf(PaymentMethodSetting(PARTNER.userId, "신용카드", shared = true, alias = "생활비")),
        )

        val found = service(CriteriaRecordingLedger(listOf(LUNCH, partnerDinner)), settings = settings)
            .find(MEMBER, TransactionSearch(SpendingScope.HOUSEHOLD, NOV_1, NOV_30))

        assertEquals(listOf(named(LUNCH), SpendingTransaction(partnerDinner, "생활비")), found.transactions)
    }

    private fun service(
        ledger: FinanceTransactionRepository,
        household: HouseholdMembers = HouseholdMembers { listOf(PARTNER, SELF) },
        settings: PaymentMethodSettingRepository = StoredSettings(emptyList()),
    ) = FindTransactionsService(ledger, household, settings)

    private fun named(transaction: FinanceTransaction) = SpendingTransaction(transaction, transaction.paymentMethod)

    private fun novemberCriteria(owners: TransactionOwners, type: String?) = FinanceTransactionCriteria(
        owners = owners,
        from = NOV_1.atStartOfDay(),
        to = NOV_30.plusDays(1).atStartOfDay(),
        category = "식비",
        descriptionContains = "치킨",
        type = type,
    )

    /** 저장된 [settings]로 답한다. */
    private class StoredSettings(private val settings: List<PaymentMethodSetting>) : PaymentMethodSettingRepository {
        override fun findPaymentMethodsOf(userId: UserId): List<PaymentMethodSetting> = error("unused")

        override fun findSettingsOf(ownerIds: Set<UserId>): List<PaymentMethodSetting> =
            settings.filter { it.ownerId in ownerIds }

        override fun save(settings: List<PaymentMethodSetting>): List<PaymentMethodSetting> = error("unused")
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
        val SELF = RegisteredUser(MEMBER, "지훈")
        val PARTNER = RegisteredUser(UserId("member-2"), "수아")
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
