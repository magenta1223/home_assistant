package com.homeassistant.feature.finance.adapter.inbound.mcp

import com.homeassistant.feature.finance.api.port.inbound.FindTransactions
import com.homeassistant.feature.finance.api.port.inbound.TransactionSearch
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

/** The tool with which an agent lists household finance transactions with [findTransactions]. */
class FinanceMcpTools(private val findTransactions: FindTransactions) : McpToolProvider {
    /** Registers find_transactions on [server], listing [owner]'s household transactions in a date range as [owner]. */
    override fun register(server: Server, owner: UserId) = with(server) {
        addTool(
            name = FIND_TRANSACTIONS,
            description = "Lists the user's household finance transactions (card payments, income, transfers) " +
                "in a date range with their total per currency. Spending amounts are negative.",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    string(FROM, "First day, inclusive, as YYYY-MM-DD.")
                    string(TO, "Last day, inclusive, as YYYY-MM-DD.")
                    string(CATEGORY, "Optional. Only transactions whose major or minor category is exactly this.")
                    string(MERCHANT, "Optional. Only transactions whose description contains this text.")
                },
                required = listOf(FROM, TO),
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
 * The search the arguments of [this] request describe.
 *
 * @throws IllegalArgumentException when a date is missing or malformed, or the range is reversed.
 */
private fun CallToolRequest.transactionSearch(): TransactionSearch =
    TransactionSearch(
        from = dateArgument(FROM),
        to = dateArgument(TO),
        category = stringArgument(CATEGORY),
        merchant = stringArgument(MERCHANT),
    )

private fun CallToolRequest.dateArgument(name: String): LocalDate {
    val value = requireNotNull(stringArgument(name)) { "$name is required" }
    return try {
        LocalDate.parse(value)
    } catch (error: DateTimeParseException) {
        throw IllegalArgumentException("$name must be a date as YYYY-MM-DD", error)
    }
}

private const val FIND_TRANSACTIONS = "find_transactions"
private const val FROM = "from"
private const val TO = "to"
private const val CATEGORY = "category"
private const val MERCHANT = "merchant"
