package com.homeassistant.feature.finance.adapter.inbound.mcp

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.feature.finance.api.port.inbound.FoundTransactions
import com.homeassistant.feature.finance.api.port.inbound.SpendingTransaction
import com.homeassistant.feature.finance.api.port.inbound.TransactionSearch
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * [search]로 찾은 [found]를 agent가 읽을 글로 쓴다. 누구의 거래가 몇 건인지, 모두 더한 통화별 합계, 그다음 앞의
 * [MAX_LISTED]건을 한 줄에 하나씩 쓴다. 식구들의 거래에는 식구마다의 합계를 더하고, 줄마다 누구의 것인지 적는다.
 */
internal fun transactionReport(search: TransactionSearch, found: FoundTransactions): String = buildString {
    val matches = found.transactions
    appendLine("${describe(search, found.members)}: ${matches.size} found.")
    if (matches.isEmpty()) return@buildString
    appendLine("Total: ${totalsPerCurrency(matches)}")
    val memberNames = found.members.associate { it.userId to it.displayName }
    memberTotals(matches, memberNames).forEach(::appendLine)
    matches.take(MAX_LISTED).forEach { appendLine(line(it, memberNames[it.transaction.ownerId])) }
    if (matches.size > MAX_LISTED) appendLine("(${matches.size - MAX_LISTED} more not listed)")
}.trimEnd()

private fun describe(search: TransactionSearch, members: List<RegisteredUser>): String =
    listOfNotNull(
        "${whose(search.scope, members)} from ${search.from} to ${search.to}",
        search.category?.let { "category $it" },
        search.merchant?.let { "description containing $it" },
    ).joinToString(", ")

private fun whose(scope: SpendingScope, members: List<RegisteredUser>): String = when {
    scope == SpendingScope.MINE -> "The user's own transactions"
    members.isEmpty() -> "The user's own expenses, as they are in no household,"
    else -> "Expenses the household shares, of ${members.joinToString { it.displayName }},"
}

/** [memberNames]에 있는 식구 가운데 거래가 있는 사람마다 그 합계 한 줄. */
private fun memberTotals(matches: List<SpendingTransaction>, memberNames: Map<UserId, String>): List<String> {
    val matchesByOwner = matches.groupBy { it.transaction.ownerId }
    return memberNames.mapNotNull { (memberId, name) ->
        matchesByOwner[memberId]?.let { "Total of $name: ${totalsPerCurrency(it)}" }
    }
}

private fun totalsPerCurrency(matches: List<SpendingTransaction>): String =
    matches.map(SpendingTransaction::transaction).groupBy(FinanceTransaction::currency)
        .map { (currency, inCurrency) -> "${amount(inCurrency.sumOf { it.amount })} $currency" }
        .joinToString(", ")

private fun line(found: SpendingTransaction, owner: String?): String {
    val transaction = found.transaction
    return listOfNotNull(
        transaction.occurredAt.format(TIME),
        owner,
        transaction.type,
        "${transaction.majorCategory} > ${transaction.minorCategory}",
        transaction.description,
        "${amount(transaction.amount)} ${transaction.currency}",
        found.paymentMethodName,
        transaction.memo?.let { "memo: $it" },
    ).joinToString(" | ", prefix = "- ")
}

private fun amount(value: Long): String = String.format(Locale.ROOT, "%,d", value)

private const val MAX_LISTED = 200
private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
