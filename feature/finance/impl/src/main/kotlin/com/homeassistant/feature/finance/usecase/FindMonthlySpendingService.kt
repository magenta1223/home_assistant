package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingGrouping
import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.feature.finance.api.port.inbound.FindMonthlySpending
import com.homeassistant.feature.finance.api.port.inbound.MonthlySpending
import com.homeassistant.feature.finance.api.port.inbound.SpendingGroup
import com.homeassistant.feature.finance.api.port.inbound.SpendingTransaction
import com.homeassistant.feature.finance.collaborator.SpendingVisibility
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionCriteria
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.HouseholdMembers
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.SpendingTotal
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import com.homeassistant.sharedkernel.UserId
import java.time.YearMonth

/**
 * 한 달의 지출을 [transactions]가 합한 대로 묶고, 묶음마다 그 지출을 늘어놓는다. 누구의 지출을 결제수단의 어떤 이름으로
 * 보여 줄지는 [SpendingVisibility]가 정한다.
 */
class FindMonthlySpendingService(
    private val transactions: FinanceTransactionRepository,
    household: HouseholdMembers,
    paymentMethodSettings: PaymentMethodSettingRepository,
) : FindMonthlySpending {
    private val visibility = SpendingVisibility(household, paymentMethodSettings)

    override fun find(
        userId: UserId,
        month: YearMonth,
        grouping: SpendingGrouping,
        scope: SpendingScope,
    ): MonthlySpending {
        val members = visibility.membersShown(userId, scope)
        val owners = visibility.ownersShown(userId, members)
        val expenses = expensesIn(owners, month)
        val totals = transactions.findTotalsBy(grouping, expenses)
        val listed = visibility.withPaymentMethodNames(transactions.findMatching(expenses), owners)
        return MonthlySpending(month, grouping, scope, members, groups(totals, listed, grouping))
    }

    private fun expensesIn(owners: TransactionOwners, month: YearMonth) = FinanceTransactionCriteria(
        owners = owners,
        from = month.atDay(1).atStartOfDay(),
        to = month.plusMonths(1).atDay(1).atStartOfDay(),
        type = FinanceTransaction.EXPENSE_TYPE,
    )

    /** One group per total, in the totals' order, holding the expenses that share its value and currency. */
    private fun groups(
        totals: List<SpendingTotal>,
        expenses: List<SpendingTransaction>,
        grouping: SpendingGrouping,
    ): List<SpendingGroup> {
        val expensesByGroup = expenses.groupBy { grouping.valueOf(it) to it.transaction.currency }
        return totals.map { total ->
            SpendingGroup(
                name = total.name,
                currency = total.currency,
                total = total.amount,
                count = total.count,
                transactions = expensesByGroup[total.name to total.currency].orEmpty(),
            )
        }
    }

    private fun SpendingGrouping.valueOf(expense: SpendingTransaction): String = when (this) {
        SpendingGrouping.CATEGORY -> expense.transaction.majorCategory
        SpendingGrouping.PAYMENT_METHOD -> expense.paymentMethodName
    }
}
