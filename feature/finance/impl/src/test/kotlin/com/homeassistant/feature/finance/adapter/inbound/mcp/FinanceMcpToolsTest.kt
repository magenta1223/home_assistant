package com.homeassistant.feature.finance.adapter.inbound.mcp

import com.homeassistant.feature.finance.adapter.inbound.FinanceMcpTools
import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.port.inbound.FindTransactions
import com.homeassistant.feature.finance.api.port.inbound.TransactionSearch
import com.homeassistant.platform.llm.mcp.callTool
import com.homeassistant.platform.llm.mcp.isToolError
import com.homeassistant.platform.llm.mcp.serveContextTools
import com.homeassistant.platform.llm.mcp.text
import com.homeassistant.sharedkernel.UserId
import io.ktor.server.testing.testApplication
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FinanceMcpToolsTest {
    @Test
    fun `find_transactions reports the owner's transactions in the given days with their totals per currency`() = testApplication {
        val transactions = RecordingTransactions(listOf(LUNCH, DINNER, LUNCH.copy(amount = -12, currency = "USD")))
        application { serveContextTools(OWNER, FinanceMcpTools(transactions)) }

        val result = callTool("find_transactions", """{"from":"2026-11-01","to":"2026-11-30","category":"식비"}""")

        assertEquals(
            listOf(OWNER to TransactionSearch(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), "식비")),
            transactions.calls,
        )
        assertEquals(
            """
            Transactions from 2026-11-01 to 2026-11-30, category 식비: 3 found.
            Total: -29,000 KRW, -12 USD
            - 2026-11-03 12:30:15 | 지출 | 식비 > 한식 | 김밥천국 | -8,000 KRW | 신용카드
            - 2026-11-03 19:05:00 | 지출 | 식비 > 한식 | 동네 치킨 | -21,000 KRW | 신용카드 | memo: 가족 저녁
            - 2026-11-03 12:30:15 | 지출 | 식비 > 한식 | 김밥천국 | -12 USD | 신용카드
            """.trimIndent(),
            result.text(),
        )
    }
    @Test
    fun `find_transactions totals every match while it lists the first 200`() = testApplication {
        application { serveContextTools(OWNER, FinanceMcpTools(RecordingTransactions(List(201) { LUNCH }))) }

        val lines = callTool("find_transactions", """{"from":"2026-11-01","to":"2026-11-30"}""").text().lines()

        assertEquals("Total: -1,608,000 KRW", lines[1])
        assertEquals(200, lines.count { it.startsWith("- ") })
        assertEquals("(1 more not listed)", lines.last())
    }
    @Test
    fun `find_transactions reports when nothing matches`() = testApplication {
        application { serveContextTools(OWNER, FinanceMcpTools(RecordingTransactions(emptyList()))) }

        val result = callTool("find_transactions", """{"from":"2026-11-01","to":"2026-11-30","merchant":"스타벅스"}""")

        assertEquals("Transactions from 2026-11-01 to 2026-11-30, description containing 스타벅스: 0 found.", result.text())
    }
    @Test
    fun `find_transactions with a malformed date gets a tool error`() = testApplication {
        val transactions = RecordingTransactions(emptyList())
        application { serveContextTools(OWNER, FinanceMcpTools(transactions)) }

        val result = callTool("find_transactions", """{"from":"11월 1일","to":"2026-11-30"}""")

        assertEquals(true, result.isToolError())
        assertEquals("from must be a date as YYYY-MM-DD", result.text())
        assertTrue(transactions.calls.isEmpty())
    }

    /** Answers every search with [found]. */
    private class RecordingTransactions(private val found: List<FinanceTransaction>) : FindTransactions {
        val calls = mutableListOf<Pair<UserId, TransactionSearch>>()

        override fun find(userId: UserId, search: TransactionSearch): List<FinanceTransaction> {
            calls += userId to search
            return found
        }
    }

    private companion object {
        val OWNER = UserId("member-1")
        val LUNCH = FinanceTransaction(
            ownerId = OWNER,
            occurredAt = LocalDateTime.of(2026, 11, 3, 12, 30, 15),
            type = "지출",
            majorCategory = "식비",
            minorCategory = "한식",
            description = "김밥천국",
            amount = -8_000,
            currency = "KRW",
            paymentMethod = "신용카드",
            memo = null,
        )
        val DINNER = LUNCH.copy(
            occurredAt = LocalDateTime.of(2026, 11, 3, 19, 5, 0),
            description = "동네 치킨",
            amount = -21_000,
            memo = "가족 저녁",
        )
    }
}
