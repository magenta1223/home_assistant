package com.homeassistant.app.services

import com.homeassistant.feature.chat.api.port.inbound.Chat
import com.homeassistant.feature.chat.port.inbound.ContextAccess
import com.homeassistant.feature.finance.api.port.inbound.FindMonthlyRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.FindMonthlySpending
import com.homeassistant.feature.finance.api.port.inbound.FindTransactions
import com.homeassistant.feature.finance.api.port.inbound.ImportFinanceTransactions
import com.homeassistant.feature.finance.api.port.inbound.PaymentMethodSettings
import com.homeassistant.feature.finance.api.port.inbound.RoutingAccounts
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.identity.api.port.inbound.UserAuthentication
import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.feature.sourceimport.api.port.inbound.HouseholdImportBacklog
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.todo.api.port.inbound.Todos
import com.homeassistant.feature.todo.port.inbound.NudgeTodo
import com.homeassistant.platform.notification.api.port.inbound.PushSubscriptions
import com.homeassistant.platform.runtime.Runtime
import com.homeassistant.platform.runtime.RuntimeState

/** Serves the application's top-level use cases while [runtimes] run: they start in order and stop in reverse order. */
class ApplicationServices internal constructor(
    /** The source import use case. */
    val sourceImport: SourceImport,
    /** Which household a user is in, which every protected feature but joining one requires. */
    val householdMemberships: HouseholdMemberships,
    /** How the imports a household's members submitted are going, for its admins. */
    val importBacklog: HouseholdImportBacklog,
    /** Memory-backed conversations. */
    val chat: Chat,
    /** Registers people and keeps them logged in with sessions. */
    val authentication: UserAuthentication,
    /** Imports household finance ledgers. */
    val importFinanceTransactions: ImportFinanceTransactions,
    /** Shows the spending of a month of a user or of their household. */
    val findMonthlySpending: FindMonthlySpending,
    /** Shows how money flowed through the routing account of a user, or of each member of their household, in a month. */
    val findMonthlyRoutingFlow: FindMonthlyRoutingFlow,
    /**
     * Keeps which payment methods each user shares with their household, what they call them, and which one is their
     * routing account.
     */
    val paymentMethodSettings: PaymentMethodSettings,
    /** Tells which routing account each user designated. */
    val routingAccounts: RoutingAccounts,
    /** Forms households by invitation. */
    val households: Households,
    /** Whose context an agent's context token reads. */
    val contextAccess: ContextAccess,
    /** Searches stored memory for an agent during a chat turn. */
    val searchMemory: SearchMemory,
    /** Finds transactions for an agent during a chat turn. */
    val findTransactions: FindTransactions,
    /** Keeps the todos of each household. */
    val todos: Todos,
    /** Has members press each other to do a todo. */
    val nudgeTodo: NudgeTodo,
    /** Keeps the browsers each user has notifications pushed to. */
    val pushSubscriptions: PushSubscriptions,
    private val runtimes: List<Runtime>,
) : AutoCloseable {
    /** Whether every managed runtime is running. */
    val isReady: Boolean
        get() = runtimes.all { it.state == RuntimeState.RUNNING }

    /** Starts the managed runtimes in order. */
    fun start() {
        runtimes.forEach(Runtime::start)
    }

    /** Stops every runtime even when one fails, then throws the first failure with the others suppressed. */
    override fun close() {
        val failures = runtimes.asReversed().mapNotNull { runCatching(it::stop).exceptionOrNull() }
        failures.firstOrNull()?.let { first ->
            failures.drop(1).forEach(first::addSuppressed)
            throw first
        }
    }
}
