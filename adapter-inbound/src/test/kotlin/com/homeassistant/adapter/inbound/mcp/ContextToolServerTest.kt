package com.homeassistant.adapter.inbound.mcp

import com.homeassistant.adapter.inbound.common.FixedHouseholds
import com.homeassistant.adapter.inbound.common.UnusedTodos
import com.homeassistant.feature.chat.api.port.inbound.ContextAccess
import com.homeassistant.feature.finance.api.domain.FinanceTransaction
import com.homeassistant.feature.finance.api.port.inbound.FindTransactions
import com.homeassistant.feature.finance.api.port.inbound.TransactionSearch
import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMembershipCheck
import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoChange
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.domain.TodoPlacement
import com.homeassistant.feature.todo.api.domain.TodoPriority
import com.homeassistant.feature.todo.api.domain.TodoStatus
import com.homeassistant.feature.todo.api.port.inbound.NewTodoPlacement
import com.homeassistant.feature.todo.api.port.inbound.TodoDraft
import com.homeassistant.feature.todo.api.port.inbound.TodoSearch
import com.homeassistant.feature.todo.api.port.inbound.Todos
import com.homeassistant.platform.config.AppConfig
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContextToolServerTest {
    @Test
    fun `memory, transaction and todo tools are listed`() = testApplication {
        application { serve(RecordingSearch()) }

        val tools = rpc("tools/list", "{}", token = TURN_TOKEN).result()["tools"]!!.jsonArray

        assertEquals(
            listOf("search_memory", "find_transactions", "find_todos", "create_todo", "update_todo"),
            tools.map { it.jsonObject["name"]!!.jsonPrimitive.content },
        )
    }

    @Test
    fun `search_memory searches as the owner of the bearer context token`() = testApplication {
        val search = RecordingSearch()
        application { serve(search) }

        val result = rpc(
            "tools/call",
            """{"name":"search_memory","arguments":{"query":"현관 비밀번호"}}""",
            token = TURN_TOKEN,
        ).result()

        assertEquals(listOf(OWNER to "현관 비밀번호"), search.calls)
        assertEquals("reference for 현관 비밀번호", result.text())
        assertTrue(result["isError"]?.jsonPrimitive?.boolean != true)
    }

    @Test
    fun `find_transactions reports the owner's transactions in the given days with their totals per currency`() = testApplication {
        val transactions = RecordingTransactions(listOf(LUNCH, DINNER, LUNCH.copy(amount = -12, currency = "USD")))
        application { serve(RecordingSearch(), transactions) }

        val result = rpc(
            "tools/call",
            """{"name":"find_transactions","arguments":{"from":"2026-11-01","to":"2026-11-30","category":"식비"}}""",
            token = TURN_TOKEN,
        ).result()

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
        application { serve(RecordingSearch(), RecordingTransactions(List(201) { LUNCH })) }

        val lines = rpc(
            "tools/call",
            """{"name":"find_transactions","arguments":{"from":"2026-11-01","to":"2026-11-30"}}""",
            token = TURN_TOKEN,
        ).result().text().lines()

        assertEquals("Total: -1,608,000 KRW", lines[1])
        assertEquals(200, lines.count { it.startsWith("- ") })
        assertEquals("(1 more not listed)", lines.last())
    }

    @Test
    fun `find_transactions reports when nothing matches`() = testApplication {
        application { serve(RecordingSearch(), RecordingTransactions(emptyList())) }

        val result = rpc(
            "tools/call",
            """{"name":"find_transactions","arguments":{"from":"2026-11-01","to":"2026-11-30","merchant":"스타벅스"}}""",
            token = TURN_TOKEN,
        ).result()

        assertEquals("Transactions from 2026-11-01 to 2026-11-30, description containing 스타벅스: 0 found.", result.text())
    }

    @Test
    fun `find_transactions with a malformed date gets a tool error`() = testApplication {
        val transactions = RecordingTransactions(emptyList())
        application { serve(RecordingSearch(), transactions) }

        val result = rpc(
            "tools/call",
            """{"name":"find_transactions","arguments":{"from":"11월 1일","to":"2026-11-30"}}""",
            token = TURN_TOKEN,
        ).result()

        assertEquals(true, result["isError"]!!.jsonPrimitive.boolean)
        assertEquals("from must be a date as YYYY-MM-DD", result.text())
        assertTrue(transactions.calls.isEmpty())
    }

    @Test
    fun `find_todos finds the owner's open todos assigned to them and names the assignee`() = testApplication {
        val todos = RecordingTodos()
        application { serve(RecordingSearch(), todos = todos) }

        val result = rpc(
            "tools/call",
            """{"name":"find_todos","arguments":{"assignee":"me","due_by":"2026-12-13"}}""",
            token = TURN_TOKEN,
        ).result()

        assertEquals(
            listOf(TodoSearch(setOf(TodoStatus.TODO, TodoStatus.IN_PROGRESS), OWNER, LocalDate.of(2026, 12, 13))),
            todos.searches,
        )
        assertEquals(
            """
            1 todos found.
            - todo-1 | 분리수거 | TODO | NONE | due 2026-12-09 | 동훈 | top-level
            """.trimIndent(),
            result.text(),
        )
    }

    @Test
    fun `create_todo shares a top-level todo with the members it names`() = testApplication {
        val todos = RecordingTodos()
        application { serve(RecordingSearch(), todos = todos) }

        rpc(
            "tools/call",
            """{"name":"create_todo","arguments":{"title":"선물 준비","visibility":"동훈, 승민","assignee":"승민"}}""",
            token = TURN_TOKEN,
        ).result()

        assertEquals(
            TodoDraft(
                title = "선물 준비",
                placement = NewTodoPlacement.TopLevel(AccessControl.restricted(listOf(OWNER, PARTNER))),
                assignee = PARTNER,
            ),
            todos.drafts.single(),
        )
    }

    @Test
    fun `create_todo without visibility asks the agent to ask the user`() = testApplication {
        val todos = RecordingTodos()
        application { serve(RecordingSearch(), todos = todos) }

        val result = rpc(
            "tools/call",
            """{"name":"create_todo","arguments":{"title":"분리수거"}}""",
            token = TURN_TOKEN,
        ).result()

        assertEquals(true, result["isError"]!!.jsonPrimitive.boolean)
        assertTrue(result.text().contains("ask the user"))
        assertTrue(todos.drafts.isEmpty())
    }

    @Test
    fun `update_todo makes the asked changes`() = testApplication {
        val todos = RecordingTodos()
        application { serve(RecordingSearch(), todos = todos) }

        rpc(
            "tools/call",
            """{"name":"update_todo","arguments":{"id":"todo-1","status":"done","assignee":"none"}}""",
            token = TURN_TOKEN,
        ).result()

        assertEquals(listOf(listOf(TodoChange.ChangeStatus(TodoStatus.DONE), TodoChange.Unassign)), todos.changes)
    }

    @Test
    fun `a request with a context token that grants nothing is rejected with 401`() = testApplication {
        val search = RecordingSearch()
        application { serve(search) }

        val response = rpc("tools/call", """{"name":"search_memory","arguments":{"query":"현관"}}""", "revoked")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertTrue(search.calls.isEmpty())
    }

    @Test
    fun `a request from a user who is in no household is rejected with 403`() = testApplication {
        val search = RecordingSearch()
        application { serve(search, householdMembership = HouseholdMembershipCheck { false }) }

        val response = rpc("tools/call", """{"name":"search_memory","arguments":{"query":"현관"}}""", TURN_TOKEN)

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertTrue(search.calls.isEmpty())
    }

    @Test
    fun `a request without a context token is rejected with 401`() = testApplication {
        val search = RecordingSearch()
        application { serve(search) }

        val response = client.post(AppConfig.ROUTE_CONTEXT_TOOLS) {
            jsonRpc("tools/call", """{"name":"search_memory","arguments":{"query":"현관"}}""")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertTrue(search.calls.isEmpty())
    }

    /** Serves the context tools the way the application module does, with its JSON content negotiation. */
    private fun Application.serve(
        searchMemory: SearchMemory,
        findTransactions: FindTransactions = RecordingTransactions(emptyList()),
        householdMembership: HouseholdMembershipCheck = HouseholdMembershipCheck { true },
        todos: Todos = UnusedTodos,
    ) {
        install(ContentNegotiation) { json(JsonSerializer.json) }
        contextToolServer(
            ContextAccess { token -> OWNER.takeIf { token == TURN_TOKEN } },
            householdMembership,
            searchMemory,
            findTransactions,
            todos,
            FixedHouseholds { MEMBERS },
        )
    }

    private suspend fun ApplicationTestBuilder.rpc(method: String, params: String, token: String): HttpResponse =
        client.post(AppConfig.ROUTE_CONTEXT_TOOLS) {
            header(HttpHeaders.Authorization, "Bearer $token")
            jsonRpc(method, params)
        }

    private fun HttpRequestBuilder.jsonRpc(method: String, params: String) {
        headers.set(HttpHeaders.Accept, "application/json, text/event-stream")
        contentType(ContentType.Application.Json)
        setBody("""{"jsonrpc":"2.0","id":1,"method":"$method","params":$params}""")
    }

    private suspend fun HttpResponse.result(): JsonObject =
        Json.parseToJsonElement(bodyAsText()).jsonObject["result"]!!.jsonObject

    private fun JsonObject.text(): String =
        this["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content

    /** Answers every search with a reference naming the query. */
    private class RecordingSearch : SearchMemory {
        val calls = mutableListOf<Pair<UserId, String>>()

        override fun search(userId: UserId, query: String): String {
            calls += userId to query
            return "reference for $query"
        }
    }

    /** Answers every search with [found]. */
    private class RecordingTransactions(private val found: List<FinanceTransaction>) : FindTransactions {
        val calls = mutableListOf<Pair<UserId, TransactionSearch>>()

        override fun find(userId: UserId, search: TransactionSearch): List<FinanceTransaction> {
            calls += userId to search
            return found
        }
    }

    /** Keeps what it was asked and finds one todo assigned to the owner. */
    private class RecordingTodos : Todos {
        val drafts = mutableListOf<TodoDraft>()
        val searches = mutableListOf<TodoSearch>()
        val changes = mutableListOf<List<TodoChange>>()

        override fun create(requester: UserId, draft: TodoDraft): Todo {
            drafts += draft
            return ASSIGNED_TODO
        }

        override fun find(requester: UserId, search: TodoSearch): List<Todo> {
            searches += search
            return listOf(ASSIGNED_TODO)
        }

        override fun findWithSubtasks(requester: UserId, id: TodoId): List<Todo> = error("unused")

        override fun update(requester: UserId, id: TodoId, changes: List<TodoChange>): Todo {
            this.changes += changes
            return ASSIGNED_TODO
        }

        override fun changeAccess(requester: UserId, id: TodoId, access: AccessControl): Todo = error("unused")

        override fun delete(requester: UserId, id: TodoId) = error("unused")
    }

    private companion object {
        const val TURN_TOKEN = "turn-token"
        val OWNER = UserId("member-1")
        val PARTNER = UserId("member-2")
        val MEMBERS = listOf(
            HouseholdMember(RegisteredUser(OWNER, "동훈"), HouseholdRole.ADMIN),
            HouseholdMember(RegisteredUser(PARTNER, "승민"), HouseholdRole.MEMBER),
        )
        val ASSIGNED_TODO = Todo(
            id = TodoId("todo-1"),
            household = HouseholdId("home"),
            placement = TodoPlacement.TopLevel(AccessControl.HOUSEHOLD),
            title = "분리수거",
            description = "",
            status = TodoStatus.TODO,
            priority = TodoPriority.NONE,
            due = LocalDate.of(2026, 12, 9),
            assignee = OWNER,
            createdBy = OWNER,
            createdAt = Instant.parse("2026-12-07T00:00:00Z"),
            completedAt = null,
            version = 1,
        )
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
