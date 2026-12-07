package com.homeassistant.app.services

import com.homeassistant.application.port.inbound.sourceimport.HouseholdImportBacklog
import com.homeassistant.application.port.inbound.identity.UserAuthentication
import com.homeassistant.application.port.inbound.sourceimport.SourceImport
import com.homeassistant.application.port.inbound.chat.Chat
import com.homeassistant.application.port.inbound.chat.ContextAccess
import com.homeassistant.application.port.inbound.finance.FindMonthlyRoutingFlow
import com.homeassistant.application.port.inbound.finance.FindMonthlySpending
import com.homeassistant.application.port.inbound.finance.FindTransactions
import com.homeassistant.application.port.inbound.memory.SearchMemory
import com.homeassistant.application.port.inbound.finance.ImportFinanceTransactions
import com.homeassistant.application.port.inbound.finance.PaymentMethodSettings
import com.homeassistant.application.port.inbound.finance.RoutingAccounts
import com.homeassistant.application.port.inbound.household.HouseholdMembershipCheck
import com.homeassistant.application.port.inbound.household.Households
import com.homeassistant.application.port.inbound.todo.Todos
import com.homeassistant.application.port.inbound.notification.PushSubscriptions
import com.homeassistant.infrastructure.runtime.Runtime
import com.homeassistant.infrastructure.runtime.RuntimeState

/** Serves the application's top-level use cases while [runtimes] run: they start in order and stop in reverse order. */
class ApplicationServices internal constructor(
    /** The source import use case. */
    val sourceImport: SourceImport,
    /** Whether a user is in a household, which every protected feature but joining one requires. */
    val householdMembership: HouseholdMembershipCheck,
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
    /** Keeps which payment methods each user shares with their household and what they call them. */
    val paymentMethodSettings: PaymentMethodSettings,
    /** Keeps the routing account each user designated. */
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
