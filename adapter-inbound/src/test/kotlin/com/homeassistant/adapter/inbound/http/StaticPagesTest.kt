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
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMembershipCheck
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportRequest
import com.homeassistant.platform.config.AppConfig
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StaticPagesTest {
    @Test
    fun `pages and their shared assets are served from the static folder`() = testApplication {
        application {
            configureRoutes(
                unusedAnalysis,
                householdMembership = EVERYONE_IN_A_HOUSEHOLD,
                households = FixedHouseholds(),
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

        val page = client.get("/knowledge")
        assertEquals(HttpStatusCode.OK, page.status)
        assertTrue(page.contentType()!!.match(ContentType.Text.Html))
        val script = client.get("/assets/http-auth-session.js")
        assertEquals(HttpStatusCode.OK, script.status)
        assertTrue(script.contentType()!!.match(ContentType.Text.JavaScript))
        val menuScript = client.get("/assets/app-menu.js")
        assertEquals(HttpStatusCode.OK, menuScript.status)
        assertTrue(menuScript.contentType()!!.match(ContentType.Text.JavaScript))
        val menuStyle = client.get("/assets/app-menu.css")
        assertEquals(HttpStatusCode.OK, menuStyle.status)
        assertTrue(menuStyle.contentType()!!.match(ContentType.Text.CSS))
    }

    @Test
    fun `classpath files outside the static folder are not served`() = testApplication {
        application {
            configureRoutes(
                unusedAnalysis,
                householdMembership = EVERYONE_IN_A_HOUSEHOLD,
                households = FixedHouseholds(),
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

        for (path in listOf(
            "/com/homeassistant/adapter/inbound/http/AppRoutesKt.class",
            "/assets/%2E%2E/%2E%2E/com/homeassistant/adapter/inbound/http/AppRoutesKt.class",
        )) {
            assertFalse(client.get(path).status.isSuccess(), path)
        }
    }

    @Test
    fun `episode answers are not exposed over HTTP`() = testApplication {
        application {
            configureRoutes(
                unusedAnalysis,
                householdMembership = EVERYONE_IN_A_HOUSEHOLD,
                households = FixedHouseholds(),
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

        assertEquals(HttpStatusCode.NotFound, client.post("/api/episodes/answer").status)
    }

    @Test
    fun `knowledge page is hosted without exposing data`() = testApplication {
        application {
            configureRoutes(
                unusedAnalysis,
                householdMembership = EVERYONE_IN_A_HOUSEHOLD,
                households = FixedHouseholds(),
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

        val response = client.get("/knowledge")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("지식 주입"))
        assertTrue(response.bodyAsText().contains("/assets/app-menu.js"))
        assertTrue(response.bodyAsText().contains("/assets/http-auth-session.js"))
        assertTrue(!response.bodyAsText().contains("localStorage"))
        assertTrue(!response.bodyAsText().contains("sessionStorage"))
    }

    @Test
    fun `conversation page is hosted without authentication or embedded credentials`() = testApplication {
        application {
            configureRoutes(
                unusedAnalysis,
                householdMembership = EVERYONE_IN_A_HOUSEHOLD,
                households = FixedHouseholds(),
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

        val response = client.get("/conversation")
        val html = response.bodyAsText()

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(html.contains("<title>Home Second Brain · 대화</title>"))
        assertTrue(html.contains(AppConfig.ROUTE_EPISODE_CONVERSATION))
        assertTrue(html.contains("/assets/http-auth-session.js"))
        assertTrue(!html.contains("localStorage"))
        assertTrue(!html.contains("sessionStorage"))
    }

    private val unusedAnalysis = object : SourceImport {
        override fun submit(request: SourceImportRequest) = error("unused")
        override fun findJob(userId: String, jobId: Int) = error("unused")
    }
}

/** Every caller of these tests is in a household. */
private val EVERYONE_IN_A_HOUSEHOLD = HouseholdMembershipCheck { true }
