package com.homeassistant.feature.finance.adapter.inbound.mcp

import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.feature.finance.api.port.inbound.FindTransactions
import com.homeassistant.feature.finance.api.port.inbound.TransactionSearch
import com.homeassistant.platform.llm.mcp.HOUSEHOLD
import com.homeassistant.platform.llm.mcp.ME
import com.homeassistant.platform.llm.mcp.McpToolProvider
import com.homeassistant.platform.llm.mcp.string
import com.homeassistant.platform.llm.mcp.stringArgument
import com.homeassistant.platform.llm.mcp.textResult
import com.homeassistant.platform.llm.mcp.toolError
import com.homeassistant.sharedkernel.UserId
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.buildJsonObject
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** agent가 사용자나 가족의 거래를 [findTransactions]로 찾는 도구. */
class FinanceMcpTools(private val findTransactions: FindTransactions) : McpToolProvider {
    /** [owner]가 볼 수 있는 거래를 기간으로 찾는 find_transactions를 [server]에 등록한다. */
    override fun register(server: Server, owner: UserId) = with(server) {
        addTool(
            name = FIND_TRANSACTIONS,
            description = "Lists the user's own finance transactions (card payments, income, transfers), or the " +
                "expenses their household shares, in a date range with their total per currency. Spending amounts " +
                "are negative. Say in the answer whose transactions it covers.",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    string(
                        SCOPE,
                        "$ME for the user's own transactions. $HOUSEHOLD, for a question about the family, for the " +
                            "expenses every member shares with the household.",
                    )
                    string(FROM, "First day, inclusive, as YYYY-MM-DD.")
                    string(TO, "Last day, inclusive, as YYYY-MM-DD.")
                    string(CATEGORY, "Optional. Only transactions whose major or minor category is exactly this.")
                    string(MERCHANT, "Optional. Only transactions whose description contains this text.")
                },
                required = listOf(SCOPE, FROM, TO),
            ),
        ) { request ->
            val search = try {
                request.transactionSearch()
            } catch (error: IllegalArgumentException) {
                return@addTool toolError(error.message ?: "invalid arguments")
            }
            textResult { transactionReport(search, findTransactions.find(owner, search)) }
        }
    }
}

/**
 * [this] 요청의 인자가 말하는 검색.
 *
 * @throws IllegalArgumentException 누구의 거래인지나 날짜가 없거나 잘못됐을 때, 기간의 앞뒤가 바뀌었을 때.
 */
private fun CallToolRequest.transactionSearch(): TransactionSearch =
    TransactionSearch(
        scope = scopeArgument(),
        from = dateArgument(FROM),
        to = dateArgument(TO),
        category = stringArgument(CATEGORY),
        merchant = stringArgument(MERCHANT),
    )

private fun CallToolRequest.scopeArgument(): SpendingScope =
    requireNotNull(SCOPES[stringArgument(SCOPE)]) { "$SCOPE must be one of ${SCOPES.keys.joinToString()}" }

private fun CallToolRequest.dateArgument(name: String): LocalDate {
    val value = requireNotNull(stringArgument(name)) { "$name is required" }
    return try {
        LocalDate.parse(value)
    } catch (error: DateTimeParseException) {
        throw IllegalArgumentException("$name must be a date as YYYY-MM-DD", error)
    }
}

private const val FIND_TRANSACTIONS = "find_transactions"
private const val SCOPE = "scope"
private const val FROM = "from"
private const val TO = "to"
private const val CATEGORY = "category"
private const val MERCHANT = "merchant"

/** agent가 누구의 거래인지 말하는 낱말. */
private val SCOPES = mapOf(ME to SpendingScope.MINE, HOUSEHOLD to SpendingScope.HOUSEHOLD)
