package com.homeassistant.adapter.inbound.http

import com.homeassistant.adapter.inbound.common.FixedHouseholds
import com.homeassistant.adapter.inbound.common.UnusedAuthentication
import com.homeassistant.adapter.inbound.common.UnusedChat
import com.homeassistant.adapter.inbound.common.UnusedContextAccess
import com.homeassistant.adapter.inbound.common.UnusedFinanceImport
import com.homeassistant.adapter.inbound.common.UnusedFindTransactions
import com.homeassistant.adapter.inbound.common.UnusedImportBacklog
import com.homeassistant.adapter.inbound.common.UnusedMonthlyRoutingFlow
import com.homeassistant.adapter.inbound.common.UnusedMonthlySpending
import com.homeassistant.adapter.inbound.common.UnusedPaymentMethodSettings
import com.homeassistant.adapter.inbound.common.UnusedPushSubscriptions
import com.homeassistant.adapter.inbound.common.UnusedRoutingAccounts
import com.homeassistant.adapter.inbound.common.UnusedSearchMemory
import com.homeassistant.adapter.inbound.common.UnusedTodos
import com.homeassistant.feature.identity.adapter.inbound.http.HTTP_LOGIN_ROUTE
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMembershipCheck
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportRequest
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.*

class RetiredEpisodeTreeRoutesTest {
    @Test
    fun `tree routes are retired but shared auth and remaining pages stay available`() = testApplication {
        application {
            configureRoutes(
                object : SourceImport {
                    override fun submit(request: SourceImportRequest) = error("unused")
                    override fun findJob(userId: String, jobId: Int) = error("unused")
                }, householdMembership = EVERYONE_IN_A_HOUSEHOLD, households = FixedHouseholds(),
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
                pushSubscriptions = UnusedPushSubscriptions,
            )
        }
        assertEquals(HttpStatusCode.NotFound, client.get("/episodes").status)
        assertEquals(HttpStatusCode.NotFound, client.get("/api/episode/tree").status)
        val script = client.get("/assets/http-auth-session.js")
        assertEquals(HttpStatusCode.OK, script.status)
        assertContains(script.bodyAsText(), HTTP_LOGIN_ROUTE)
        assertFalse(script.bodyAsText().contains("localStorage"))
        for (path in listOf("/knowledge", "/conversation")) {
            val page = client.get(path)
            assertEquals(HttpStatusCode.OK, page.status)
            assertContains(page.bodyAsText(), "/assets/http-auth-session.js")
            assertFalse(page.bodyAsText().contains("href=\"/episodes\""))
        }
        assertFalse(client.get("/assets/app-menu.js").bodyAsText().contains("/episodes"))
    }
}

/** Every caller of these tests is in a household. */
private val EVERYONE_IN_A_HOUSEHOLD = HouseholdMembershipCheck { true }
