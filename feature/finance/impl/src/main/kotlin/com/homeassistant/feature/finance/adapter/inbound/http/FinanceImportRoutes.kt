package com.homeassistant.feature.finance.adapter.inbound.http

import com.homeassistant.feature.finance.adapter.inbound.http.parser.BanksaladLedgerParser
import com.homeassistant.feature.finance.api.port.inbound.ImportFinanceTransactions
import com.homeassistant.platform.web.authenticatedUserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.Base64

internal const val ROUTE_FINANCE_IMPORT = "/api/finance/import"

/**
 * Imports a Banksalad xlsx export as the ledger of the authenticated user and answers how many transactions were
 * saved. Re-importing an export saves the same transactions again with their latest type, categories and memo.
 */
fun Route.financeImportRoutes(importFinanceTransactions: ImportFinanceTransactions) {
    post(ROUTE_FINANCE_IMPORT) {
        val userId = call.authenticatedUserId()
        val request = call.receive<FinanceImportRequest>()
        val transactions = try {
            withContext(Dispatchers.IO) { BanksaladLedgerParser.parse(userId, request.workbook()) }
        } catch (error: IllegalArgumentException) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to (error.message ?: "invalid finance export")))
            return@post
        }
        val savedCount = withContext(Dispatchers.IO) { importFinanceTransactions.import(transactions) }
        call.respond(HttpStatusCode.OK, FinanceImportResponse(savedCount))
    }
}

@Serializable
internal data class FinanceImportRequest(val contentBase64: String) {
    /** The decoded xlsx bytes. */
    fun workbook(): ByteArray {
        require(contentBase64.length <= MAX_EXPORT_BASE64_LENGTH) { "the export must be 20MB or smaller" }
        return try {
            Base64.getDecoder().decode(contentBase64)
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("contentBase64 is invalid", error)
        }
    }
}

private const val MAX_EXPORT_BYTES = 20 * 1024 * 1024
private const val MAX_EXPORT_BASE64_LENGTH = ((MAX_EXPORT_BYTES + 2) / 3) * 4

@Serializable
private data class FinanceImportResponse(val savedTransactionCount: Int)
