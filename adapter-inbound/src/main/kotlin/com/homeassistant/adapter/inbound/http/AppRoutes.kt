package com.homeassistant.adapter.inbound.http

import com.homeassistant.feature.chat.adapter.inbound.http.chatRoutes
import com.homeassistant.feature.chat.adapter.inbound.mcp.HouseholdContextToolAccess
import com.homeassistant.feature.chat.api.port.inbound.Chat
import com.homeassistant.feature.chat.api.port.inbound.ContextAccess
import com.homeassistant.feature.finance.adapter.inbound.http.financeImportRoutes
import com.homeassistant.feature.finance.adapter.inbound.http.financeRoutingFlowRoutes
import com.homeassistant.feature.finance.adapter.inbound.http.financeSpendingRoutes
import com.homeassistant.feature.finance.adapter.inbound.http.paymentMethodSettingRoutes
import com.homeassistant.feature.finance.adapter.inbound.http.routingAccountRoutes
import com.homeassistant.feature.finance.adapter.inbound.mcp.FinanceMcpTools
import com.homeassistant.feature.finance.api.port.inbound.FindMonthlyRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.FindMonthlySpending
import com.homeassistant.feature.finance.api.port.inbound.FindTransactions
import com.homeassistant.feature.finance.api.port.inbound.ImportFinanceTransactions
import com.homeassistant.feature.finance.api.port.inbound.PaymentMethodSettings
import com.homeassistant.feature.finance.api.port.inbound.RoutingAccounts
import com.homeassistant.feature.identity.adapter.inbound.http.householdMembersOnly
import com.homeassistant.feature.identity.adapter.inbound.http.householdRoutes
import com.homeassistant.feature.identity.adapter.inbound.http.publicLoginRoutes
import com.homeassistant.feature.identity.adapter.inbound.http.sessionStatusRoute
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMembershipCheck
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.identity.api.port.inbound.UserAuthentication
import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.feature.memory.xmemory.adapter.inbound.mcp.MemoryMcpTools
import com.homeassistant.feature.sourceimport.adapter.inbound.http.importBacklogRoutes
import com.homeassistant.feature.sourceimport.adapter.inbound.http.knowledgeInjectionRoutes
import com.homeassistant.feature.sourceimport.api.port.inbound.HouseholdImportBacklog
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.todo.adapter.inbound.http.todoRoutes
import com.homeassistant.feature.todo.adapter.inbound.mcp.TodoMcpTools
import com.homeassistant.feature.todo.api.port.inbound.Todos
import com.homeassistant.platform.config.AppConfig
import com.homeassistant.platform.llm.mcp.contextToolServer
import com.homeassistant.platform.notification.adapter.inbound.http.pushSubscriptionRoutes
import com.homeassistant.platform.notification.api.port.inbound.PushSubscriptions
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.UserId
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.http.content.staticResources
import io.ktor.server.routing.routing

/**
 * Serves the pages, sign-in, and the protected API. Every protected route except the session check and the household
 * routes, which let a caller join a household, is served only to callers in a household as [householdMembership] tells;
 * so are the context tools.
 */
fun Application.configureRoutes(
    sourceImport: SourceImport,
    householdMembership: HouseholdMembershipCheck,
    httpApiKeys: Map<String, UserId> = emptyMap(),
    authentication: UserAuthentication,
    chat: Chat,
    importFinanceTransactions: ImportFinanceTransactions,
    findMonthlySpending: FindMonthlySpending,
    findMonthlyRoutingFlow: FindMonthlyRoutingFlow,
    paymentMethodSettings: PaymentMethodSettings,
    routingAccounts: RoutingAccounts,
    households: Households,
    importBacklog: HouseholdImportBacklog,
    contextAccess: ContextAccess,
    searchMemory: SearchMemory,
    findTransactions: FindTransactions,
    todos: Todos,
    pushSubscriptions: PushSubscriptions,
    readiness: () -> Boolean = { true },
) {
    configureHttpAuthentication(httpApiKeys, authentication::resolveSession)
    routing {
        healthRoutes(readiness)
        // The pages and their scripts under resources/static, served at their own paths without the .html suffix.
        staticResources("/", "static") { extensions("html") }
        publicLoginRoutes(authentication)
        authenticate(*HTTP_AUTHENTICATION_NAMES) {
            sessionStatusRoute()
            householdRoutes(households)
            householdMembersOnly(householdMembership) {
                knowledgeInjectionRoutes(sourceImport, households)
                chatRoutes(chat)
                financeImportRoutes(importFinanceTransactions)
                financeSpendingRoutes(findMonthlySpending)
                financeRoutingFlowRoutes(findMonthlyRoutingFlow)
                paymentMethodSettingRoutes(paymentMethodSettings)
                routingAccountRoutes(routingAccounts)
                importBacklogRoutes(importBacklog)
                todoRoutes(todos)
                pushSubscriptionRoutes(pushSubscriptions)
            }
        }
    }
    // Context tools authenticate with the per-turn context token instead of a user login.
    contextToolServer(
        AppConfig.ROUTE_CONTEXT_TOOLS,
        HouseholdContextToolAccess(contextAccess, householdMembership),
        listOf(MemoryMcpTools(searchMemory), FinanceMcpTools(findTransactions), TodoMcpTools(todos, households)),
    )
}
