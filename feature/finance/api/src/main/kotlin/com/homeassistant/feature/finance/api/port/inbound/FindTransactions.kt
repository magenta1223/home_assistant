package com.homeassistant.feature.finance.api.port.inbound

import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.LocalDate

/** agent가 사용자에게 답하는 동안 거래를 찾아보게 한다. */
fun interface FindTransactions {
    /** [userId]가 볼 수 있는 거래 가운데 [search]에 맞는 것. */
    fun find(userId: UserId, search: TransactionSearch): FoundTransactions
}

/**
 * [from]부터 [to]까지 두 날을 포함한 기간의 거래. [category]가 있으면 대분류나 소분류가 그것인 거래만, [merchant]가
 * 있으면 내용에 그 말이 들어간 거래만 찾는다.
 *
 * @property scope 내 것이면 모든 거래, 가족 것이면 식구들이 가족에게 보이기로 한 지출. 속한 가족이 없으면 가족 것은
 *   사용자 자신의 지출이다.
 */
data class TransactionSearch(
    val scope: SpendingScope,
    val from: LocalDate,
    val to: LocalDate,
    val category: String? = null,
    val merchant: String? = null,
) {
    init {
        require(!to.isBefore(from)) { "to must not be before from" }
    }
}

/**
 * 찾은 거래.
 *
 * @property members 거래가 보이는 식구들. 내 것을 찾았거나 속한 가족이 없어 사용자 자신의 거래만 있으면 비어 있다.
 * @property transactions 오래된 것부터.
 */
data class FoundTransactions(
    val members: List<RegisteredUser>,
    val transactions: List<SpendingTransaction>,
)
