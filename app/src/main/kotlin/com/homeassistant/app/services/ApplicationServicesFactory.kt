package com.homeassistant.app.services

import com.homeassistant.feature.memory.xmemory.adapter.inbound.scheduler.UpdateMemoryWorker
import com.homeassistant.feature.memory.xmemory.domain.group.GroupPolicySettings
import com.homeassistant.feature.sourceimport.adapter.outbound.persistence.SourceRecordRepositoryImpl
import com.homeassistant.feature.sourceimport.usecase.SourceRecordsService
import com.homeassistant.platform.llm.AgentClientFactory
import com.homeassistant.platform.persistence.DatabaseFactory
import java.time.Duration

/** Composition root: builds each feature module once and hands their use cases and runtimes to [ApplicationServices]. */
internal object ApplicationServicesFactory {
    /**
     * Builds every module over the database at [dbPath], memorizing with [memoryMethod] on the embedding [embeddingModel]:
     * the chat agent reaches the context tools at [contextToolUrl] and answers within [agentTimeout], and pushed
     * notifications name [webPushSubject] as who push services may contact.
     */
    fun create(
        dbPath: String,
        memoryMethod: MemoryMethod,
        embeddingModel: String,
        contextToolUrl: String,
        agentTimeout: Duration,
        webPushSubject: String,
        groupSettings: GroupPolicySettings = GroupPolicySettings(),
    ): ApplicationServices {
        val completionClient = AgentClientFactory.completion()
        val db = DatabaseFactory.init(dbPath)
        val identity = IdentityModule(db)
        val embeddings = EmbeddingModule(embeddingModel)
        val sourceRecords = SourceRecordsService(SourceRecordRepositoryImpl(db))
        val memory = when (memoryMethod) {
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
        val chat = ChatModule(db, identity.households, contextToolUrl, agentTimeout)
        val finance = FinanceModule(db, identity.households)
        val notification = NotificationModule(db, webPushSubject)
        val todo = TodoModule(
            db,
            notification.enqueueNotifications,
            notification.pushSubscriptions,
            identity.households,
            identity.households,
        )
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
            nudgeTodo = todo.nudgeTodo,
            pushSubscriptions = notification.pushSubscriptions,
            runtimes = embeddings.runtimes + sourceImport.runtimes + UpdateMemoryWorker(memory.updateMemory) + chat.runtimes +
                todo.runtimes + notification.runtimes,
        )
    }
}
