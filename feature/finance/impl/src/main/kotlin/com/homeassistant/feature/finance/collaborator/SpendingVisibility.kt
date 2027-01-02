package com.homeassistant.feature.finance.collaborator

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.feature.finance.api.port.inbound.SpendingTransaction
import com.homeassistant.feature.finance.port.outbound.HouseholdMembers
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.TransactionOwners
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId

/** 요청한 사람에게 누구의 거래를, 결제수단을 어떤 이름으로 보여 줄지 [household]와 [paymentMethodSettings]로 정한다. */
internal class SpendingVisibility(
    private val household: HouseholdMembers,
    private val paymentMethodSettings: PaymentMethodSettingRepository,
) {
    /** [userId]가 [scope]로 볼 때 거래가 보이는 식구들. 자기 것만 보거나 식구가 없으면 비어 있다. */
    fun membersShown(userId: UserId, scope: SpendingScope): List<RegisteredUser> = when (scope) {
        SpendingScope.MINE -> emptyList()
        SpendingScope.HOUSEHOLD -> household.findMembersOf(userId)
    }

    /** [members]가 가족에게 보이기로 한 결제수단의 거래, [members]가 비어 있으면 [userId]의 거래 전부. */
    fun ownersShown(userId: UserId, members: List<RegisteredUser>): TransactionOwners =
        if (members.isEmpty()) {
            TransactionOwners.All(setOf(userId))
        } else {
            TransactionOwners.SharedBy(members.mapTo(linkedSetOf(), RegisteredUser::userId))
        }

    /** [owners]의 [transactions]마다 결제수단을 보여 줄 이름을 붙인다. 주인이 정한 별칭이 없으면 결제수단의 이름이다. */
    fun withPaymentMethodNames(
        transactions: List<FinanceTransaction>,
        owners: TransactionOwners,
    ): List<SpendingTransaction> {
        val names = paymentMethodSettings.findSettingsOf(owners.userIds)
            .associate { (it.ownerId to it.paymentMethod) to it.displayName }
        return transactions.map {
            SpendingTransaction(it, names[it.ownerId to it.paymentMethod] ?: it.paymentMethod)
        }
    }
}
