package com.homeassistant.feature.finance.usecase

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.feature.finance.api.port.inbound.FindTransactions
import com.homeassistant.feature.finance.api.port.inbound.FoundTransactions
import com.homeassistant.feature.finance.api.port.inbound.TransactionSearch
import com.homeassistant.feature.finance.collaborator.SpendingVisibility
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionCriteria
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.HouseholdMembers
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import com.homeassistant.sharedkernel.UserId

/**
 * 사용자 자신의 거래나 가족에게 보이기로 한 지출을 [transactions]에서 찾는다. 누구의 거래를 결제수단의 어떤 이름으로
 * 보여 줄지는 [SpendingVisibility]가 정한다.
 */
class FindTransactionsService(
    private val transactions: FinanceTransactionRepository,
    household: HouseholdMembers,
    paymentMethodSettings: PaymentMethodSettingRepository,
) : FindTransactions {
    private val visibility = SpendingVisibility(household, paymentMethodSettings)

    override fun find(userId: UserId, search: TransactionSearch): FoundTransactions {
        val members = visibility.membersShown(userId, search.scope)
        val owners = visibility.ownersShown(userId, members)
        val found = transactions.findMatching(criteria(owners, search))
        return FoundTransactions(members, visibility.withPaymentMethodNames(found, owners))
    }

    private fun criteria(owners: TransactionOwners, search: TransactionSearch) = FinanceTransactionCriteria(
        owners = owners,
        from = search.from.atStartOfDay(),
        to = search.to.plusDays(1).atStartOfDay(),
        category = search.category,
        descriptionContains = search.merchant,
        type = typeShownIn(search.scope),
    )

    /** 결제수단을 가족에게 보이기로 해도 가족이 보는 것은 지출뿐이다. 자기 것은 수입과 이체까지 모두 본다. */
    private fun typeShownIn(scope: SpendingScope): String? = when (scope) {
        SpendingScope.MINE -> null
        SpendingScope.HOUSEHOLD -> FinanceTransaction.EXPENSE_TYPE
    }
}
