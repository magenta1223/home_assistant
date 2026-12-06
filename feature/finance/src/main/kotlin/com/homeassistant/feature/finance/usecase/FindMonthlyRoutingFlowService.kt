package com.homeassistant.feature.finance.usecase

import com.homeassistant.application.port.inbound.finance.FindMonthlyRoutingFlow
import com.homeassistant.application.port.inbound.finance.MemberRoutingFlow
import com.homeassistant.application.port.inbound.finance.MonthlyRoutingFlow
import com.homeassistant.application.port.inbound.finance.RoutingFlowGroup
import com.homeassistant.application.port.outbound.household.HouseholdMembers
import com.homeassistant.domain.finance.FinanceTransaction
import com.homeassistant.domain.finance.RoutingAccount
import com.homeassistant.domain.finance.SpendingScope
import com.homeassistant.domain.identity.RegisteredUser
import com.homeassistant.domain.identity.UserId
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionCriteria
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.FlowDirection
import com.homeassistant.feature.finance.port.outbound.FlowTotal
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import java.time.YearMonth

/**
 * Shows the month of the routing account, in [routingAccounts], of a user or of each member of their household in
 * [household], as [transactions] totals and lists it, naming each account by its owner's alias in
 * [paymentMethodSettings].
 */
class FindMonthlyRoutingFlowService(
    private val transactions: FinanceTransactionRepository,
    private val household: HouseholdMembers,
    private val routingAccounts: RoutingAccountRepository,
    private val paymentMethodSettings: PaymentMethodSettingRepository,
) : FindMonthlyRoutingFlow {

    override fun find(userId: UserId, month: YearMonth, scope: SpendingScope): MonthlyRoutingFlow {
        val members = membersShown(userId, scope)
        val ownerIds = members.mapTo(linkedSetOf(), RegisteredUser::userId).ifEmpty { setOf(userId) }
        val accounts = routingAccounts.findOf(ownerIds).associateBy(RoutingAccount::ownerId)
        val routed = routedIn(ownerIds, month)
        val totals = transactions.findFlowTotals(routed).groupBy { it.ownerId to it.direction }
        val listed = transactions.findMatching(routed).groupBy { it.ownerId to FlowDirection.of(it.amount) }
        val accountNames = accountNamesOf(ownerIds)
        val flows = ownerIds.map { ownerId ->
            accounts[ownerId]?.let { account ->
                MemberRoutingFlow.Designated(
                    ownerId = ownerId,
                    accountName = accountNames[ownerId to account.paymentMethod] ?: account.paymentMethod,
                    incoming = groups(ownerId to FlowDirection.INCOMING, totals, listed),
                    outgoing = groups(ownerId to FlowDirection.OUTGOING, totals, listed),
                )
            } ?: MemberRoutingFlow.Undesignated(ownerId)
        }
        return MonthlyRoutingFlow(month, scope, members, flows)
    }

    private fun membersShown(userId: UserId, scope: SpendingScope): List<RegisteredUser> = when (scope) {
        SpendingScope.MINE -> emptyList()
        SpendingScope.HOUSEHOLD -> household.findMembersOf(userId)
    }

    private fun routedIn(ownerIds: Set<UserId>, month: YearMonth) = FinanceTransactionCriteria(
        owners = TransactionOwners.ThroughRoutingAccount(ownerIds),
        from = month.atDay(1).atStartOfDay(),
        to = month.plusMonths(1).atDay(1).atStartOfDay(),
    )

    /** The names [ownerIds] show their payment methods by, by owner and payment method. */
    private fun accountNamesOf(ownerIds: Set<UserId>): Map<Pair<UserId, String>, String> =
        paymentMethodSettings.findSettingsOf(ownerIds).associate { (it.ownerId to it.paymentMethod) to it.displayName }

    /**
     * One group per total of an owner's [flow], in the totals' order, holding the transactions of that flow that share
     * its major category and currency.
     */
    private fun groups(
        flow: Pair<UserId, FlowDirection>,
        totals: Map<Pair<UserId, FlowDirection>, List<FlowTotal>>,
        listed: Map<Pair<UserId, FlowDirection>, List<FinanceTransaction>>,
    ): List<RoutingFlowGroup> {
        val transactionsByGroup = listed[flow].orEmpty().groupBy { it.majorCategory to it.currency }
        return totals[flow].orEmpty().map { total ->
            RoutingFlowGroup(
                majorCategory = total.majorCategory,
                currency = total.currency,
                total = total.amount,
                count = total.count,
                transactions = transactionsByGroup[total.majorCategory to total.currency].orEmpty(),
            )
        }
    }
}
