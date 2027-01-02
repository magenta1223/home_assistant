package com.homeassistant.app.http

import com.homeassistant.app.services.HOUSEHOLD_ZONE
import com.homeassistant.feature.calendar.adapter.inbound.http.calendarRoutes
import com.homeassistant.feature.calendar.adapter.inbound.mcp.CalendarMcpTools
import com.homeassistant.feature.calendar.api.port.inbound.CalendarEvents
import com.homeassistant.feature.chat.adapter.inbound.http.chatRoutes
import com.homeassistant.feature.chat.adapter.inbound.mcp.ChatContextToolAccess
import com.homeassistant.feature.chat.api.port.inbound.Chat
import com.homeassistant.feature.chat.port.inbound.ContextAccess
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
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.identity.api.port.inbound.UserAuthentication
import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.feature.memory.xmemory.adapter.inbound.mcp.MemoryMcpTools
import com.homeassistant.feature.sourceimport.adapter.inbound.http.importBacklogRoutes
import com.homeassistant.feature.sourceimport.adapter.inbound.http.knowledgeInjectionRoutes
import com.homeassistant.feature.sourceimport.adapter.inbound.http.knowledgeProposalRoutes
import com.homeassistant.feature.sourceimport.adapter.inbound.mcp.KnowledgeMcpTools
import com.homeassistant.feature.sourceimport.api.port.inbound.HouseholdImportBacklog
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.sourceimport.port.inbound.KnowledgeProposals
import com.homeassistant.feature.todo.adapter.inbound.http.todoNudgeRoutes
import com.homeassistant.feature.todo.adapter.inbound.http.todoRoutes
import com.homeassistant.feature.todo.adapter.inbound.mcp.TodoMcpTools
import com.homeassistant.feature.todo.api.port.inbound.Todos
import com.homeassistant.feature.todo.port.inbound.NudgeTodo
import com.homeassistant.platform.liveupdate.adapter.inbound.http.liveUpdateRoutes
import com.homeassistant.platform.liveupdate.port.inbound.WatchLiveUpdates
import com.homeassistant.platform.llm.mcp.contextToolServer
import com.homeassistant.platform.notification.adapter.inbound.http.notificationCenterRoutes
import com.homeassistant.platform.notification.adapter.inbound.http.pushSubscriptionRoutes
import com.homeassistant.platform.notification.api.port.inbound.PushSubscriptions
import com.homeassistant.platform.notification.port.inbound.NotificationCenter
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.UserId
import io.ktor.http.CacheControl
import io.ktor.http.HttpHeaders
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.http.content.resolveResource
import io.ktor.server.http.content.staticResources
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

internal const val ROUTE_CONTEXT_TOOLS = "/mcp"

/** The page a visitor lands on when they open the bare address. */
internal const val ROUTE_HOME_PAGE = "/conversation"

/** The paths of the web app built from web/, all answered by its one document, which routes them in the browser. */
private val WEB_APP_PAGES = listOf(
    "/login",
    "/conversation",
    "/finance",
    "/schedule",
    "/schedule/calendar",
    "/schedule/todos",
    "/todo",
    "/family",
    "/knowledge",
    "/admin",
)

/** Where the web app's bundles are in resources/static; a bundle's name changes with its content. */
private const val BUNDLES = "/static/app/"

/** Lets a browser keep a bundle for a year without asking again. */
private val BUNDLE_CACHING = listOf(CacheControl.MaxAge(maxAgeSeconds = 365 * 24 * 60 * 60), Immutable)

private object Immutable : CacheControl(null) {
    override fun toString() = "immutable"
}

/**
 * Serves the pages, sign-in, and the protected API. Every protected route except the session check and the household
 * routes, which let a caller join a household, is served only to callers in a household as [householdMemberships] tells;
 * so are the context tools.
 */
fun Application.configureRoutes(
    sourceImport: SourceImport,
    knowledgeProposals: KnowledgeProposals,
    householdMemberships: HouseholdMemberships,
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
    nudgeTodo: NudgeTodo,
    calendarEvents: CalendarEvents,
    notificationCenter: NotificationCenter,
    pushSubscriptions: PushSubscriptions,
    watchLiveUpdates: WatchLiveUpdates,
    readiness: () -> Boolean = { true },
) {
    configureHttpAuthentication(httpApiKeys, authentication::resolveSession)
    // Context tools authenticate with the per-turn context token instead of a user login. The MCP SDK installs
    // Ktor's SSE plugin, which can be installed only once and which the live updates below need, so they come first.
    contextToolServer(
        ROUTE_CONTEXT_TOOLS,
        ChatContextToolAccess(contextAccess),
        listOf(
            MemoryMcpTools(searchMemory, HOUSEHOLD_ZONE),
            FinanceMcpTools(findTransactions),
            TodoMcpTools(todos),
            CalendarMcpTools(calendarEvents),
            KnowledgeMcpTools(knowledgeProposals),
        ),
    )
    routing {
        healthRoutes(readiness)
        // The web app's bundles, the icons, the manifest and the service worker under resources/static.
        staticResources("/", "static") {
            cacheControl { resource -> if (BUNDLES in resource.path) BUNDLE_CACHING else emptyList() }
        }
        // The document names this build's bundles, so a browser asks for it again on every visit and picks up a deploy.
        for (page in WEB_APP_PAGES) get(page) {
            call.response.header(HttpHeaders.CacheControl, "no-cache")
            call.respond(call.resolveResource("index.html", "static")!!)
        }
        get("/") { call.respondRedirect(ROUTE_HOME_PAGE) }
        publicLoginRoutes(authentication)
        authenticate(*HTTP_AUTHENTICATION_NAMES) {
            sessionStatusRoute(householdMemberships)
            householdRoutes(households)
            householdMembersOnly(householdMemberships) {
                knowledgeInjectionRoutes(sourceImport)
                knowledgeProposalRoutes(knowledgeProposals)
                chatRoutes(chat)
                financeImportRoutes(importFinanceTransactions)
                financeSpendingRoutes(findMonthlySpending)
                financeRoutingFlowRoutes(findMonthlyRoutingFlow)
                paymentMethodSettingRoutes(paymentMethodSettings)
                routingAccountRoutes(routingAccounts)
                importBacklogRoutes(importBacklog)
                todoRoutes(todos)
                todoNudgeRoutes(nudgeTodo)
                calendarRoutes(calendarEvents)
                notificationCenterRoutes(notificationCenter)
                pushSubscriptionRoutes(pushSubscriptions)
                liveUpdateRoutes(watchLiveUpdates)
            }
        }
    }
}
