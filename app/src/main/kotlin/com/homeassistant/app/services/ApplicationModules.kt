package com.homeassistant.app.services

import com.homeassistant.feature.memory.xmemory.adapter.inbound.scheduler.UpdateMemoryWorker
import com.homeassistant.feature.memory.xmemory.domain.group.GroupPolicySettings
import com.homeassistant.feature.sourceimport.adapter.outbound.persistence.SourceRecordRepositoryImpl
import com.homeassistant.feature.sourceimport.usecase.SourceRecordsService
import com.homeassistant.platform.liveupdate.usecase.LiveUpdateService
import com.homeassistant.platform.llm.AgentClientFactory
import com.homeassistant.platform.persistence.DatabaseFactory
import java.time.Duration

/**
 * Composition root: builds each feature module once over the database at [dbPath], memorizing with [memoryMethod] on
 * the embedding [embeddingModel]. The chat agent reaches the context tools at [contextToolUrl] and answers within
 * [agentTimeout], and pushed notifications name [webPushSubject] as who push services may contact.
 */
internal class ApplicationModules(
    dbPath: String,
    memoryMethod: MemoryMethod,
    embeddingModel: String,
    contextToolUrl: String,
    agentTimeout: Duration,
    webPushSubject: String,
    groupSettings: GroupPolicySettings = GroupPolicySettings(),
) {
    private val completionClient = AgentClientFactory.completion()
    private val db = DatabaseFactory.init(dbPath)

    /** User registration, authentication, and households. */
    val identity = IdentityModule(db)

    /** Tells open pages which data changed. */
    val liveUpdates = LiveUpdateService()

    private val embeddings = EmbeddingModule(embeddingModel)
    private val sourceRecords = SourceRecordsService(SourceRecordRepositoryImpl(db))

    /** Memory built from stored source records, and its search. */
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

    /** Source import and its progress. */
    val sourceImport = SourceImportModule(
        db,
        completionClient,
        identity.households,
        identity.households,
        listOf(memory.sourceRecordsStored),
        liveUpdates,
    )

    /** Memory-backed conversations. */
    val chat = ChatModule(db, identity.households, contextToolUrl, agentTimeout)

    /** The household finance ledger. */
    val finance = FinanceModule(db, identity.households, liveUpdates)

    /** Notifications pushed to members' browsers. */
    val notification = NotificationModule(db, webPushSubject)

    /** The household todos. */
    val todo = TodoModule(
        db,
        notification.enqueueNotifications,
        notification.pushSubscriptions,
        liveUpdates,
        identity.households,
        identity.households,
    )

    /** The household calendar. */
    val calendar = CalendarModule(
        db,
        notification.enqueueNotifications,
        liveUpdates,
        identity.households,
        identity.households,
    )

    /** The managed processes and workers of every module, in the order they start. */
    val runtimes = ApplicationRuntimes(
        embeddings.runtimes + sourceImport.runtimes + UpdateMemoryWorker(memory.updateMemory) + chat.runtimes +
            todo.runtimes + calendar.runtimes + notification.runtimes,
    )
}
