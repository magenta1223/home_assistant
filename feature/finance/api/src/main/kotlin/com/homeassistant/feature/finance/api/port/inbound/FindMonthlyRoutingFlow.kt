package com.homeassistant.feature.finance.api.port.inbound

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.YearMonth

/** Shows a user how money flowed through their routing account, or through each household member's, in a month. */
fun interface FindMonthlyRoutingFlow {
    /**
     * The money flow in [month], in Korea Standard Time, through the routing account of [userId], or of each member of
     * [userId]'s household, as [scope] says. A user in no household sees only their own in either scope.
     */
    fun find(userId: UserId, month: YearMonth, scope: SpendingScope): MonthlyRoutingFlow
}

/**
 * The money flow of [month], one entry per owner in [flows].
 *
 * @property members the household members whose flows are shown, ordered by name; empty when only the user's own is.
 */
data class MonthlyRoutingFlow(
    val month: YearMonth,
    val scope: SpendingScope,
    val members: List<RegisteredUser>,
    val flows: List<MemberRoutingFlow>,
)

/** How money flowed through the routing account of [ownerId]. */
sealed interface MemberRoutingFlow {
    /** The owner of the routing account. */
    val ownerId: UserId

    /** [ownerId] has designated no routing account yet. */
    data class Undesignated(override val ownerId: UserId) : MemberRoutingFlow

    /**
     * The flow through the routing account [accountName], the owner's alias for it or its own name.
     *
     * @property incoming what came in, grouped by major category, the largest first.
     * @property outgoing what went out, grouped by major category, the largest first.
     */
    data class Designated(
        override val ownerId: UserId,
        val accountName: String,
        val incoming: List<RoutingFlowGroup>,
        val outgoing: List<RoutingFlowGroup>,
    ) : MemberRoutingFlow {
        /** What is left of the month in each currency: the signed sum of everything that came in and went out. */
        val remaining: Map<String, Long>
            get() = (incoming + outgoing).groupBy(RoutingFlowGroup::currency) { it.total }.mapValues { it.value.sum() }
    }
}

/**
 * The transactions in [currency] of a routing account moving money one way whose major category is [majorCategory].
 *
 * @property total the signed sum of their amounts; money that went out is negative.
 * @property count how many transactions there are.
 * @property transactions the transactions, oldest first.
 */
data class RoutingFlowGroup(
    val majorCategory: String,
    val currency: String,
    val total: Long,
    val count: Int,
    val transactions: List<FinanceTransaction>,
)
