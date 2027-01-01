package com.homeassistant.app

import com.homeassistant.app.http.configureRoutes
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.sharedkernel.UserId
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import java.lang.reflect.Proxy

/**
 * Serves every route of the application with its JSON content negotiation. A test passes only the use cases it reaches;
 * every other one is [unused].
 */
internal fun Application.serveAppRoutes(
    sourceImport: SourceImport = unused(),
    householdMemberships: HouseholdMemberships = unused(),
    httpApiKeys: Map<String, UserId> = emptyMap(),
) {
    install(ContentNegotiation) { json(JsonSerializer.json) }
    configureRoutes(
        sourceImport = sourceImport,
        knowledgeProposals = unused(),
        householdMemberships = householdMemberships,
        httpApiKeys = httpApiKeys,
        authentication = unused(),
        chat = unused(),
        importFinanceTransactions = unused(),
        findMonthlySpending = unused(),
        findMonthlyRoutingFlow = unused(),
        paymentMethodSettings = unused(),
        routingAccounts = unused(),
        households = unused(),
        importBacklog = unused(),
        contextAccess = unused(),
        searchMemory = unused(),
        findTransactions = unused(),
        todos = unused(),
        nudgeTodo = unused(),
        calendarEvents = unused(),
        notificationCenter = unused(),
        pushSubscriptions = unused(),
        watchLiveUpdates = unused(),
    )
}

/** An implementation of [T] whose every call fails. */
private inline fun <reified T : Any> unused(): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
        error("unused: ${method.name}")
    } as T
