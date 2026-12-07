package com.homeassistant.adapter.inbound.http

import com.homeassistant.application.port.inbound.sourceimport.HouseholdImportBacklog
import com.homeassistant.application.port.inbound.sourceimport.SourceImport
import com.homeassistant.application.port.inbound.identity.UserAuthentication
import com.homeassistant.application.port.inbound.chat.Chat
import com.homeassistant.application.port.inbound.chat.ContextAccess
import com.homeassistant.application.port.inbound.finance.FindMonthlyRoutingFlow
import com.homeassistant.application.port.inbound.finance.FindMonthlySpending
import com.homeassistant.application.port.inbound.finance.FindTransactions
import com.homeassistant.application.port.inbound.memory.SearchMemory
import com.homeassistant.adapter.inbound.mcp.contextToolServer
import com.homeassistant.application.port.inbound.finance.ImportFinanceTransactions
import com.homeassistant.application.port.inbound.finance.PaymentMethodSettings
import com.homeassistant.application.port.inbound.finance.RoutingAccounts
import com.homeassistant.application.port.inbound.household.HouseholdMembershipCheck
import com.homeassistant.application.port.inbound.household.Households
import com.homeassistant.application.port.inbound.todo.Todos
import com.homeassistant.application.port.inbound.notification.PushSubscriptions
import com.homeassistant.domain.identity.UserId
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
    configureHttpAuthentication(httpApiKeys, authentication)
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
    contextToolServer(contextAccess, householdMembership, searchMemory, findTransactions, todos, households)
}
