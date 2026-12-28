package com.homeassistant.app.http

import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportRequest
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.*

class RetiredEpisodeTreeRoutesTest {
    @Test
    fun `tree routes are retired but the remaining pages stay available`() = testApplication {
        application {
            configureRoutes(
                object : SourceImport {
                    override fun submit(request: SourceImportRequest) = error("unused")
                    override fun findRecentJobs(userId: UserId) = error("unused")
                }, householdMemberships = EVERYONE_IN_A_HOUSEHOLD, households = FixedHouseholds(),
                authentication = UnusedAuthentication,
                importFinanceTransactions = UnusedFinanceImport,
                findMonthlySpending = UnusedMonthlySpending,
                findMonthlyRoutingFlow = UnusedMonthlyRoutingFlow,
                paymentMethodSettings = UnusedPaymentMethodSettings,
                routingAccounts = UnusedRoutingAccounts,
                importBacklog = UnusedImportBacklog,
                chat = UnusedChat,
                contextAccess = UnusedContextAccess,
                searchMemory = UnusedSearchMemory,
                findTransactions = UnusedFindTransactions,
                todos = UnusedTodos,
                nudgeTodo = UnusedNudgeTodo,
                pushSubscriptions = UnusedPushSubscriptions,
            )
        }
        assertEquals(HttpStatusCode.NotFound, client.get("/episodes").status)
        assertEquals(HttpStatusCode.NotFound, client.get("/api/episode/tree").status)
        for (path in listOf("/knowledge", "/conversation")) {
            assertEquals(HttpStatusCode.OK, client.get(path).status)
        }
    }
}

/** Every caller of these tests is in a household. */
private val EVERYONE_IN_A_HOUSEHOLD = FixedHouseholdMemberships { true }
