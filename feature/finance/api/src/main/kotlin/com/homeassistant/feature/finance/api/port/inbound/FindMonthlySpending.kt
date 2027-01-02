package com.homeassistant.feature.finance.api.port.inbound

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingGrouping
import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.YearMonth

/** Shows a user what they, or their household, spent in a month. */
fun interface FindMonthlySpending {
    /**
     * The expenses in [month], in Korea Standard Time, of [userId] or of [userId]'s household as [scope] says,
     * grouped by [grouping] and currency. A user in no household sees only their own expenses in either scope.
     */
    fun find(userId: UserId, month: YearMonth, grouping: SpendingGrouping, scope: SpendingScope): MonthlySpending
}

/**
 * The expenses of [month] grouped by [grouping], the group with the largest spending first.
 *
 * @property members the household members whose expenses are shown; empty when only the user's own are.
 */
data class MonthlySpending(
    val month: YearMonth,
    val grouping: SpendingGrouping,
    val scope: SpendingScope,
    val members: List<RegisteredUser>,
    val groups: List<SpendingGroup>,
)

/**
 * The expenses in [currency] whose [grouping][MonthlySpending.grouping] value is [name].
 *
 * @property total the signed sum of their amounts; spending is negative and a cancellation offsets it.
 * @property count how many expenses there are.
 * @property transactions the expenses, oldest first.
 */
data class SpendingGroup(
    val name: String,
    val currency: String,
    val total: Long,
    val count: Int,
    val transactions: List<SpendingTransaction>,
)

/** 거래 하나와 그 결제수단을 보여 줄 이름. 주인이 정한 별칭이고, 별칭이 없으면 결제수단의 이름이다. */
data class SpendingTransaction(
    val transaction: FinanceTransaction,
    val paymentMethodName: String,
)
