package com.homeassistant.feature.finance.adapter.inbound.mcp

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.port.inbound.TransactionSearch
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * [matches] of [search] written for the agent: how many were found, their totals per currency over every match, then
 * the first [MAX_LISTED] matches one per line.
 */
internal fun transactionReport(search: TransactionSearch, matches: List<FinanceTransaction>): String = buildString {
    appendLine("${describe(search)}: ${matches.size} found.")
    if (matches.isEmpty()) return@buildString
    appendLine("Total: ${totalsPerCurrency(matches)}")
    matches.take(MAX_LISTED).forEach { appendLine(line(it)) }
    if (matches.size > MAX_LISTED) appendLine("(${matches.size - MAX_LISTED} more not listed)")
}.trimEnd()

private fun describe(search: TransactionSearch): String =
    listOfNotNull(
        "Transactions from ${search.from} to ${search.to}",
        search.category?.let { "category $it" },
        search.merchant?.let { "description containing $it" },
    ).joinToString(", ")

private fun totalsPerCurrency(matches: List<FinanceTransaction>): String =
    matches.groupBy { it.currency }
        .map { (currency, inCurrency) -> "${amount(inCurrency.sumOf { it.amount })} $currency" }
        .joinToString(", ")

private fun line(transaction: FinanceTransaction): String =
    listOfNotNull(
        transaction.occurredAt.format(TIME),
        transaction.type,
        "${transaction.majorCategory} > ${transaction.minorCategory}",
        transaction.description,
        "${amount(transaction.amount)} ${transaction.currency}",
        transaction.paymentMethod,
        transaction.memo?.let { "memo: $it" },
    ).joinToString(" | ", prefix = "- ")

private fun amount(value: Long): String = String.format(Locale.ROOT, "%,d", value)

private const val MAX_LISTED = 200
private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
