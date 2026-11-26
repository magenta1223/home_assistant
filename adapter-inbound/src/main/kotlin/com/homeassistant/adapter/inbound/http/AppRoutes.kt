package com.homeassistant.adapter.inbound.http

import com.homeassistant.application.port.inbound.sourceimport.HouseholdImportBacklog
import com.homeassistant.application.port.inbound.sourceimport.KnowledgeAudience
import com.homeassistant.application.port.inbound.sourceimport.SourceImport
import com.homeassistant.application.port.inbound.identity.UserAuthentication
import com.homeassistant.application.port.inbound.identity.UserRegistry
import com.homeassistant.application.port.inbound.chat.Chat
import com.homeassistant.application.port.inbound.chat.ContextAccess
import com.homeassistant.application.port.inbound.finance.FindMonthlySpending
import com.homeassistant.application.port.inbound.finance.FindTransactions
import com.homeassistant.application.port.inbound.chat.SearchMemory
import com.homeassistant.adapter.inbound.mcp.contextToolServer
import com.homeassistant.application.port.inbound.finance.ImportFinanceTransactions
import com.homeassistant.application.port.inbound.finance.PaymentMethodSettings
import com.homeassistant.application.port.inbound.household.HouseholdMembershipCheck
import com.homeassistant.application.port.inbound.household.Households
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
    knowledgeAudience: KnowledgeAudience = KnowledgeAudience.NONE,
    httpApiKeys: Map<String, UserId> = emptyMap(),
    users: UserRegistry = UserRegistry.NONE,
    authentication: UserAuthentication = UserAuthentication.NONE,
    chat: Chat? = null,
    importFinanceTransactions: ImportFinanceTransactions? = null,
    findMonthlySpending: FindMonthlySpending? = null,
    paymentMethodSettings: PaymentMethodSettings? = null,
    households: Households? = null,
    importBacklog: HouseholdImportBacklog? = null,
    contextAccess: ContextAccess? = null,
    searchMemory: SearchMemory? = null,
    findTransactions: FindTransactions? = null,
    readiness: () -> Boolean = { true },
) {
    validateHttpUsers(httpApiKeys.values, users)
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
                knowledgeInjectionRoutes(sourceImport, knowledgeAudience)
                chatRoutes(chat)
                financeImportRoutes(importFinanceTransactions)
                financeSpendingRoutes(findMonthlySpending)
                paymentMethodSettingRoutes(paymentMethodSettings)
                importBacklogRoutes(importBacklog)
            }
        }
    }
    // Context tools authenticate with the per-turn context token instead of a user login.
    if (contextAccess != null && searchMemory != null && findTransactions != null) {
        contextToolServer(contextAccess, householdMembership, searchMemory, findTransactions)
    }
}

private fun validateHttpUsers(
    configuredUserIds: Collection<UserId>,
    users: UserRegistry,
) {
    if (configuredUserIds.isEmpty()) return
    val registeredUserIds = users.list().mapTo(mutableSetOf()) { it.userId }
    val unregisteredUserIds = configuredUserIds.toSet() - registeredUserIds
    require(unregisteredUserIds.isEmpty()) {
        "HTTP API users must be registered application users: " +
            unregisteredUserIds.map { it.value }.sorted().joinToString()
    }
}
