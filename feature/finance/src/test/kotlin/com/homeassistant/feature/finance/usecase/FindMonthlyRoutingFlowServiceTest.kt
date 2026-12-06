package com.homeassistant.feature.finance.usecase

import com.homeassistant.application.port.inbound.finance.MemberRoutingFlow
import com.homeassistant.application.port.inbound.finance.MonthlyRoutingFlow
import com.homeassistant.application.port.inbound.finance.RoutingFlowGroup
import com.homeassistant.application.port.outbound.household.HouseholdMembers
import com.homeassistant.domain.finance.FinanceTransaction
import com.homeassistant.domain.finance.PaymentMethodSetting
import com.homeassistant.domain.finance.RoutingAccount
import com.homeassistant.domain.finance.SpendingGrouping
import com.homeassistant.domain.finance.SpendingScope
import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionCriteria
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.FlowDirection
import com.homeassistant.feature.finance.port.outbound.FlowTotal
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.feature.finance.port.outbound.SpendingTotal
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals

class FindMonthlyRoutingFlowServiceTest {
    @Test
    fun `the user's own scope asks for the month through the user's routing account`() {
        val ledger = StoredLedger(totals = emptyList(), transactions = emptyList())

        val flow = service(ledger).find(MEMBER, NOVEMBER, SpendingScope.MINE)

        val routedInNovember = routedInNovemberOf(setOf(MEMBER))
        assertEquals(listOf(routedInNovember, routedInNovember), ledger.criteria)
        assertEquals(emptyList(), flow.members)
    }

    @Test
    fun `the household scope shows every member's flow in name order, an undesignated member as such`() {
        val ledger = StoredLedger(totals = emptyList(), transactions = emptyList())

        val flow = service(ledger).find(MEMBER, NOVEMBER, SpendingScope.HOUSEHOLD)

        assertEquals(routedInNovemberOf(setOf(PARTNER.userId, MEMBER)), ledger.criteria.first())
        assertEquals(
            MonthlyRoutingFlow(
                month = NOVEMBER,
                scope = SpendingScope.HOUSEHOLD,
                members = listOf(PARTNER, SELF),
                flows = listOf(
                    MemberRoutingFlow.Undesignated(PARTNER.userId),
                    MemberRoutingFlow.Designated(MEMBER, "생활비통장", emptyList(), emptyList()),
                ),
            ),
            flow,
        )
    }

    @Test
    fun `someone in no household sees their own flow in the household scope`() {
        val ledger = StoredLedger(totals = emptyList(), transactions = emptyList())

        val flow = service(ledger, household = FixedHousehold(emptyList()))
            .find(MEMBER, NOVEMBER, SpendingScope.HOUSEHOLD)

        assertEquals(routedInNovemberOf(setOf(MEMBER)), ledger.criteria.first())
        assertEquals(listOf(MemberRoutingFlow.Designated(MEMBER, "생활비통장", emptyList(), emptyList())), flow.flows)
    }

    @Test
    fun `each total becomes a group of its direction in its order, holding the transactions it sums`() {
        val ledger = StoredLedger(
            totals = listOf(
                FlowTotal(MEMBER, FlowDirection.INCOMING, "급여", "KRW", 3_000_000, 1),
                FlowTotal(MEMBER, FlowDirection.OUTGOING, "주거", "KRW", -1_000_000, 1),
                FlowTotal(MEMBER, FlowDirection.OUTGOING, "식비", "KRW", -200_000, 2),
            ),
            transactions = listOf(SALARY, GROCERIES, RENT, MORE_GROCERIES),
        )

        val flow = service(ledger).find(MEMBER, NOVEMBER, SpendingScope.MINE).flows.single()

        assertEquals(
            MemberRoutingFlow.Designated(
                ownerId = MEMBER,
                accountName = "생활비통장",
                incoming = listOf(RoutingFlowGroup("급여", "KRW", 3_000_000, 1, listOf(SALARY))),
                outgoing = listOf(
                    RoutingFlowGroup("주거", "KRW", -1_000_000, 1, listOf(RENT)),
                    RoutingFlowGroup("식비", "KRW", -200_000, 2, listOf(GROCERIES, MORE_GROCERIES)),
                ),
            ),
            flow,
        )
        assertEquals(mapOf("KRW" to 1_800_000L), (flow as MemberRoutingFlow.Designated).remaining)
    }

    @Test
    fun `a routing account with an alias is named by the alias`() {
        val ledger = StoredLedger(totals = emptyList(), transactions = emptyList())
        val settings = StoredSettings(listOf(PaymentMethodSetting(MEMBER, "생활비통장", shared = true, alias = "가계부")))

        val flow = service(ledger, settings = settings).find(MEMBER, NOVEMBER, SpendingScope.MINE)

        assertEquals(listOf(MemberRoutingFlow.Designated(MEMBER, "가계부", emptyList(), emptyList())), flow.flows)
    }

    private fun service(
        ledger: FinanceTransactionRepository,
        household: HouseholdMembers = HOUSEHOLD,
        settings: PaymentMethodSettingRepository = StoredSettings(emptyList()),
    ) = FindMonthlyRoutingFlowService(ledger, household, StoredRoutingAccounts(listOf(MEMBERS_ACCOUNT)), settings)

    private fun routedInNovemberOf(owners: Set<UserId>) = FinanceTransactionCriteria(
        owners = TransactionOwners.ThroughRoutingAccount(owners),
        from = LocalDateTime.of(2026, 11, 1, 0, 0),
        to = LocalDateTime.of(2026, 12, 1, 0, 0),
    )

    /** Answers with the given [totals] and [transactions] and keeps what it was asked for. */
    private class StoredLedger(
        private val totals: List<FlowTotal>,
        private val transactions: List<FinanceTransaction>,
    ) : FinanceTransactionRepository {
        val criteria = mutableListOf<FinanceTransactionCriteria>()

        override fun save(transactions: List<FinanceTransaction>): List<FinanceTransaction> = error("unused")

        override fun findMatching(criteria: FinanceTransactionCriteria): List<FinanceTransaction> {
            this.criteria += criteria
            return transactions
        }

        override fun findTotalsBy(grouping: SpendingGrouping, criteria: FinanceTransactionCriteria): List<SpendingTotal> =
            error("unused")

        override fun findFlowTotals(criteria: FinanceTransactionCriteria): List<FlowTotal> {
            this.criteria += criteria
            return totals
        }
    }

    /** Answers with the routing accounts of the asked owners among [accounts]. */
    private class StoredRoutingAccounts(private val accounts: List<RoutingAccount>) : RoutingAccountRepository {
        override fun findOf(ownerIds: Set<UserId>): List<RoutingAccount> = accounts.filter { it.ownerId in ownerIds }

        override fun save(account: RoutingAccount): RoutingAccount = error("unused")
    }

    /** Answers with the given stored [settings]. */
    private class StoredSettings(private val settings: List<PaymentMethodSetting>) : PaymentMethodSettingRepository {
        override fun findPaymentMethodsOf(userId: UserId): List<PaymentMethodSetting> = error("unused")

        override fun findSettingsOf(ownerIds: Set<UserId>): List<PaymentMethodSetting> = settings

        override fun save(settings: List<PaymentMethodSetting>): List<PaymentMethodSetting> = error("unused")
    }

    private class FixedHousehold(private val members: List<RegisteredUser>) : HouseholdMembers {
        override fun findMembersOf(userId: UserId): List<RegisteredUser> = members

        override fun findHouseholdOf(userId: UserId) = error("unused")
    }

    private companion object {
        val MEMBER = UserId("member-1")
        val SELF = RegisteredUser(MEMBER, "김동훈")
        val PARTNER = RegisteredUser(UserId("member-2"), "Alex")
        val HOUSEHOLD = FixedHousehold(listOf(PARTNER, SELF))
        val MEMBERS_ACCOUNT = RoutingAccount(MEMBER, "생활비통장")
        val NOVEMBER: YearMonth = YearMonth.of(2026, 11)
        val SALARY = FinanceTransaction(
            ownerId = MEMBER,
            occurredAt = LocalDateTime.of(2026, 11, 1, 9, 0, 0),
            type = "수입",
            majorCategory = "급여",
            minorCategory = "월급",
            description = "회사",
            amount = 3_000_000,
            currency = "KRW",
            paymentMethod = "생활비통장",
            memo = null,
        )
        val GROCERIES = SALARY.copy(
            occurredAt = LocalDateTime.of(2026, 11, 2, 9, 0, 0),
            type = "이체",
            majorCategory = "식비",
            minorCategory = "장보기",
            description = "식비통장",
            amount = -150_000,
        )
        val RENT = GROCERIES.copy(
            occurredAt = LocalDateTime.of(2026, 11, 5, 9, 0, 0),
            majorCategory = "주거",
            minorCategory = "월세",
            description = "집주인",
            amount = -1_000_000,
        )
        val MORE_GROCERIES = GROCERIES.copy(occurredAt = LocalDateTime.of(2026, 11, 20, 9, 0, 0), amount = -50_000)
    }
}
