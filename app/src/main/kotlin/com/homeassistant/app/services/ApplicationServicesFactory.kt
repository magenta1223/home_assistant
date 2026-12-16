package com.homeassistant.app.services

import com.homeassistant.feature.memory.xmemory.adapter.inbound.UpdateMemoryWorker
import com.homeassistant.feature.memory.xmemory.domain.group.GroupPolicySettings
import com.homeassistant.feature.sourceimport.adapter.outbound.SourceRecordRepositoryImpl
import com.homeassistant.feature.sourceimport.usecase.SourceRecordsService
import com.homeassistant.platform.config.Env
import com.homeassistant.platform.llm.AgentClientFactory
import com.homeassistant.platform.persistence.DatabaseFactory

/** Composition root: builds each feature module once and hands their use cases and runtimes to [ApplicationServices]. */
object ApplicationServicesFactory {
    /**
     * Builds every module over the database at [dbPath]: the chat agent reaches the context tools at [contextToolUrl], and
     * pushed notifications name [webPushSubject] as who push services may contact.
     */
    fun create(
        dbPath: String,
        contextToolUrl: String,
        webPushSubject: String,
        groupSettings: GroupPolicySettings = GroupPolicySettings(),
    ): ApplicationServices {
        val completionClient = AgentClientFactory.completion()
        val db = DatabaseFactory.init(dbPath)
        val identity = IdentityModule(db)
        val embeddings = EmbeddingModule()
        val sourceRecords = SourceRecordsService(SourceRecordRepositoryImpl(db))
        val memory = when (memoryMethod()) {
            MemoryMethod.XMEMORY ->
                XMemoryModule(
                    db,
                    embeddings.generator,
                    completionClient,
                    groupSettings,
                    identity.households,
                    sourceRecords,
                )
        }
        val sourceImport = SourceImportModule(
            db,
            completionClient,
            identity.households,
            identity.households,
            listOf(memory.sourceRecordsStored),
        )
        val chat = ChatModule(db, identity.households, contextToolUrl)
        val finance = FinanceModule(db, identity.households)
        val notification = NotificationModule(db, webPushSubject)
        val todo = TodoModule(db, notification.enqueueNotifications, identity.households, identity.households)
        return ApplicationServices(
            sourceImport = sourceImport.sourceImport,
            householdMemberships = identity.households,
            importBacklog = sourceImport.importBacklog,
            chat = chat.chat,
            authentication = identity.authentication,
            households = identity.households,
            importFinanceTransactions = finance.importTransactions,
            findMonthlySpending = finance.findMonthlySpending,
            findMonthlyRoutingFlow = finance.findMonthlyRoutingFlow,
            paymentMethodSettings = finance.paymentMethodSettings,
            routingAccounts = finance.routingAccounts,
            contextAccess = chat.contextAccess,
            searchMemory = memory.searchMemory,
            findTransactions = finance.findTransactions,
            todos = todo.todos,
            pushSubscriptions = notification.pushSubscriptions,
            runtimes = embeddings.runtimes + sourceImport.runtimes + UpdateMemoryWorker(memory.updateMemory) + chat.runtimes +
                todo.runtimes + notification.runtimes,
        )
    }

    /** Reads [ENV_VAR_MEMORY_METHOD]; an unknown value stops startup instead of silently using the default. */
    private fun memoryMethod(): MemoryMethod {
        val value = Env[ENV_VAR_MEMORY_METHOD] ?: DEFAULT_MEMORY_METHOD
        return MemoryMethod.entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
            ?: error("Unknown $ENV_VAR_MEMORY_METHOD: $value (expected one of ${MemoryMethod.entries.joinToString { it.name.lowercase() }})")
    }

    private const val ENV_VAR_MEMORY_METHOD = "MEMORY_METHOD"
    private const val DEFAULT_MEMORY_METHOD = "xmemory"
}
