package com.homeassistant.app.services

import com.homeassistant.adapter.outbound.persistence.repo.RepositoryFactory
import com.homeassistant.feature.memory.xmemory.adapter.inbound.scheduler.UpdateMemoryWorker
import com.homeassistant.feature.memory.xmemory.domain.group.GroupPolicySettings
import com.homeassistant.feature.sourceimport.adapter.outbound.persistence.SourceRecordRepositoryImpl
import com.homeassistant.feature.sourceimport.usecase.SourceRecordsService
import com.homeassistant.platform.config.AppConfig
import com.homeassistant.platform.config.Env
import com.homeassistant.platform.llm.AgentClientFactory
import com.homeassistant.platform.persistence.DatabaseFactory

/** Composition root: builds each feature module once and hands their use cases and runtimes to [ApplicationServices]. */
object ApplicationServicesFactory {
    fun create(
        dbPath: String,
        groupSettings: GroupPolicySettings = GroupPolicySettings(),
    ): ApplicationServices {
        val completionClient = AgentClientFactory.completion()
        val db = DatabaseFactory.init(dbPath)
        val repositories = RepositoryFactory.create(db)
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
        val chat = ChatModule(repositories)
        val finance = FinanceModule(repositories, identity.households)
        val notification = NotificationModule(db)
        val todo = TodoModule(db, notification.enqueueNotifications, identity.households, identity.households)
        return ApplicationServices(
            sourceImport = sourceImport.sourceImport,
            householdMembership = identity.households,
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

    /** Reads [AppConfig.ENV_VAR_MEMORY_METHOD]; an unknown value stops startup instead of silently using the default. */
    private fun memoryMethod(): MemoryMethod {
        val value = Env[AppConfig.ENV_VAR_MEMORY_METHOD] ?: AppConfig.DEFAULT_MEMORY_METHOD
        return MemoryMethod.entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
            ?: error("Unknown ${AppConfig.ENV_VAR_MEMORY_METHOD}: $value (expected one of ${MemoryMethod.entries.joinToString { it.name.lowercase() }})")
    }
}
