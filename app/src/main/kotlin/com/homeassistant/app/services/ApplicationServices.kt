package com.homeassistant.app.services

import com.homeassistant.application.port.inbound.sourceimport.HouseholdImportBacklog
import com.homeassistant.application.port.inbound.identity.UserAuthentication
import com.homeassistant.application.port.inbound.identity.UserRegistry
import com.homeassistant.application.port.inbound.sourceimport.KnowledgeAudience
import com.homeassistant.application.port.inbound.sourceimport.SourceImport
import com.homeassistant.application.port.inbound.chat.Chat
import com.homeassistant.application.port.inbound.chat.ContextAccess
import com.homeassistant.application.port.inbound.finance.FindMonthlySpending
import com.homeassistant.application.port.inbound.finance.FindTransactions
import com.homeassistant.application.port.inbound.chat.SearchMemory
import com.homeassistant.application.port.inbound.finance.ImportFinanceTransactions
import com.homeassistant.application.port.inbound.finance.PaymentMethodSettings
import com.homeassistant.application.port.inbound.household.HouseholdMembershipCheck
import com.homeassistant.application.port.inbound.household.Households
import com.homeassistant.infrastructure.runtime.Runtime
import com.homeassistant.infrastructure.runtime.RuntimeState

/** Serves the application's top-level use cases while [runtimes] run: they start in order and stop in reverse order. */
class ApplicationServices internal constructor(
    /** The source import use case. */
    val sourceImport: SourceImport,
    /** Whether a user is in a household, which every protected feature but joining one requires. */
    val householdMembership: HouseholdMembershipCheck,
    /** Whom a user may let read the knowledge they submit. */
    val knowledgeAudience: KnowledgeAudience = KnowledgeAudience.NONE,
    /** How the imports a household's members submitted are going, for its admins. */
    val importBacklog: HouseholdImportBacklog? = null,
    /** Episode-backed conversations, or null when the selected agent backend CLI is unavailable. */
    val chat: Chat? = null,
    /** Registered application users, which HTTP API keys must belong to. */
    val users: UserRegistry = UserRegistry.NONE,
    /** Registers people and keeps them logged in with sessions. */
    val authentication: UserAuthentication = UserAuthentication.NONE,
    /** Imports household finance ledgers. */
    val importFinanceTransactions: ImportFinanceTransactions? = null,
    /** Shows the spending of a month of a user or of their household. */
    val findMonthlySpending: FindMonthlySpending? = null,
    /** Keeps which payment methods each user shares with their household and what they call them. */
    val paymentMethodSettings: PaymentMethodSettings? = null,
    /** Forms households by invitation. */
    val households: Households? = null,
    /** Whose context an agent's context token reads, or null when chats receive their context up front. */
    val contextAccess: ContextAccess? = null,
    /** Searches stored memory for an agent during a chat turn, or null when chats receive their context up front. */
    val searchMemory: SearchMemory? = null,
    /** Finds transactions for an agent during a chat turn, or null when chats receive their context up front. */
    val findTransactions: FindTransactions? = null,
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
