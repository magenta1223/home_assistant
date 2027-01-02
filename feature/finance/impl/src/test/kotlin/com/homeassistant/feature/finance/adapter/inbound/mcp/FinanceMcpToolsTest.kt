package com.homeassistant.feature.finance.adapter.inbound.mcp

import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.domain.SpendingScope
import com.homeassistant.feature.finance.api.port.inbound.FindTransactions
import com.homeassistant.feature.finance.api.port.inbound.FoundTransactions
import com.homeassistant.feature.finance.api.port.inbound.SpendingTransaction
import com.homeassistant.feature.finance.api.port.inbound.TransactionSearch
import com.homeassistant.platform.llm.mcp.callTool
import com.homeassistant.platform.llm.mcp.isToolError
import com.homeassistant.platform.llm.mcp.serveContextTools
import com.homeassistant.platform.llm.mcp.text
import com.homeassistant.sharedkernel.RegisteredUser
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
        val dollarLunch = LUNCH.copy(transaction = LUNCH.transaction.copy(amount = -12, currency = "USD"))
        val transactions = RecordingTransactions(listOf(LUNCH, DINNER, dollarLunch))
        application { serveContextTools(OWNER, FinanceMcpTools(transactions)) }

        val result = callTool(
            "find_transactions",
            """{"scope":"me","from":"2026-11-01","to":"2026-11-30","category":"식비"}""",
        )

        assertEquals(
            listOf(OWNER to TransactionSearch(SpendingScope.MINE, NOV_1, NOV_30, "식비")),
            transactions.calls,
        )
        assertEquals(
            """
            The user's own transactions from 2026-11-01 to 2026-11-30, category 식비: 3 found.
            Total: -29,000 KRW, -12 USD
            - 2026-11-03 12:30:15 | 지출 | 식비 > 한식 | 김밥천국 | -8,000 KRW | 생활비 카드
            - 2026-11-03 19:05:00 | 지출 | 식비 > 한식 | 동네 치킨 | -21,000 KRW | 신용카드 | memo: 가족 저녁
            - 2026-11-03 12:30:15 | 지출 | 식비 > 한식 | 김밥천국 | -12 USD | 생활비 카드
            """.trimIndent(),
            result.text(),
        )
    }
    @Test
    fun `a question about the family gets the expenses members share, naming whose each one is`() = testApplication {
        val partnerDinner = DINNER.copy(transaction = DINNER.transaction.copy(ownerId = PARTNER.userId))
        val transactions = RecordingTransactions(listOf(LUNCH, partnerDinner), members = listOf(PARTNER, SELF))
        application { serveContextTools(OWNER, FinanceMcpTools(transactions)) }

        val result = callTool("find_transactions", """{"scope":"household","from":"2026-11-01","to":"2026-11-30"}""")

        assertEquals(listOf(OWNER to TransactionSearch(SpendingScope.HOUSEHOLD, NOV_1, NOV_30)), transactions.calls)
        assertEquals(
            """
            Expenses the household shares, of 수아, 지훈, from 2026-11-01 to 2026-11-30: 2 found.
            Total: -29,000 KRW
            Total of 수아: -21,000 KRW
            Total of 지훈: -8,000 KRW
            - 2026-11-03 12:30:15 | 지훈 | 지출 | 식비 > 한식 | 김밥천국 | -8,000 KRW | 생활비 카드
            - 2026-11-03 19:05:00 | 수아 | 지출 | 식비 > 한식 | 동네 치킨 | -21,000 KRW | 신용카드 | memo: 가족 저녁
            """.trimIndent(),
            result.text(),
        )
    }

    @Test
    fun `each member's total counts their expenses that are too many to list`() = testApplication {
        val partnerDinner = DINNER.copy(transaction = DINNER.transaction.copy(ownerId = PARTNER.userId))
        val transactions = RecordingTransactions(List(200) { LUNCH } + partnerDinner, members = listOf(PARTNER, SELF))
        application { serveContextTools(OWNER, FinanceMcpTools(transactions)) }

        val result = callTool("find_transactions", """{"scope":"household","from":"2026-11-01","to":"2026-11-30"}""")
        val lines = result.text().lines()

        assertEquals(listOf("Total of 수아: -21,000 KRW", "Total of 지훈: -1,600,000 KRW"), lines.subList(2, 4))
        assertEquals("(1 more not listed)", lines.last())
    }

    @Test
    fun `someone who left their household is told only their own expenses were found`() = testApplication {
        application { serveContextTools(OWNER, FinanceMcpTools(RecordingTransactions(listOf(LUNCH)))) }

        val result = callTool("find_transactions", """{"scope":"household","from":"2026-11-01","to":"2026-11-30"}""")

        assertEquals(
            "The user's own expenses, as they are in no household, from 2026-11-01 to 2026-11-30: 1 found.",
            result.text().lines().first(),
        )
    }

    @Test
    fun `a search that does not say whose transactions it wants is refused instead of answering with the user's own`() =
        testApplication {
            val transactions = RecordingTransactions(listOf(LUNCH))
            application { serveContextTools(OWNER, FinanceMcpTools(transactions)) }

            val result = callTool("find_transactions", """{"from":"2026-11-01","to":"2026-11-30"}""")

            assertEquals(true, result.isToolError())
            assertEquals("scope must be one of me, household", result.text())
            assertTrue(transactions.calls.isEmpty())
        }

    @Test
    fun `find_transactions totals every match while it lists the first 200`() = testApplication {
        application { serveContextTools(OWNER, FinanceMcpTools(RecordingTransactions(List(201) { LUNCH }))) }

        val result = callTool("find_transactions", """{"scope":"me","from":"2026-11-01","to":"2026-11-30"}""")
        val lines = result.text().lines()

        assertEquals("Total: -1,608,000 KRW", lines[1])
        assertEquals(200, lines.count { it.startsWith("- ") })
        assertEquals("(1 more not listed)", lines.last())
    }
    @Test
    fun `find_transactions reports when nothing matches`() = testApplication {
        application { serveContextTools(OWNER, FinanceMcpTools(RecordingTransactions(emptyList()))) }

        val result = callTool(
            "find_transactions",
            """{"scope":"me","from":"2026-11-01","to":"2026-11-30","merchant":"스타벅스"}""",
        )

        assertEquals(
            "The user's own transactions from 2026-11-01 to 2026-11-30, description containing 스타벅스: 0 found.",
            result.text(),
        )
    }
    @Test
    fun `find_transactions with a malformed date gets a tool error`() = testApplication {
        val transactions = RecordingTransactions(emptyList())
        application { serveContextTools(OWNER, FinanceMcpTools(transactions)) }

        val result = callTool("find_transactions", """{"scope":"me","from":"11월 1일","to":"2026-11-30"}""")

        assertEquals(true, result.isToolError())
        assertEquals("from must be a date as YYYY-MM-DD", result.text())
        assertTrue(transactions.calls.isEmpty())
    }

    /** 어떤 검색에도 [members]의 [found]로 답하고, 받은 검색을 남긴다. */
    private class RecordingTransactions(
        private val found: List<SpendingTransaction>,
        private val members: List<RegisteredUser> = emptyList(),
    ) : FindTransactions {
        val calls = mutableListOf<Pair<UserId, TransactionSearch>>()

        override fun find(userId: UserId, search: TransactionSearch): FoundTransactions {
            calls += userId to search
            return FoundTransactions(members, found)
        }
    }

    private companion object {
        val OWNER = UserId("member-1")
        val SELF = RegisteredUser(OWNER, "지훈")
        val PARTNER = RegisteredUser(UserId("member-2"), "수아")
        val NOV_1: LocalDate = LocalDate.of(2026, 11, 1)
        val NOV_30: LocalDate = LocalDate.of(2026, 11, 30)
        val LUNCH = SpendingTransaction(
            FinanceTransaction(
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
            ),
            paymentMethodName = "생활비 카드",
        )
        val DINNER = SpendingTransaction(
            LUNCH.transaction.copy(
                occurredAt = LocalDateTime.of(2026, 11, 3, 19, 5, 0),
                description = "동네 치킨",
                amount = -21_000,
                memo = "가족 저녁",
            ),
            paymentMethodName = "신용카드",
        )
    }
}
