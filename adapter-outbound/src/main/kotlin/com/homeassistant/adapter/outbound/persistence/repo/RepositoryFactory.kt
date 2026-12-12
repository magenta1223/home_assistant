package com.homeassistant.adapter.outbound.persistence.repo

import com.homeassistant.adapter.outbound.persistence.repo.chat.ChatSessionRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.finance.FinanceTransactionRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.finance.PaymentMethodSettingRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.finance.RoutingAccountRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.component.ComponentAssignmentOutboxRepository
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.component.ComponentRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.embedding.ComponentEmbeddingRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.embedding.EpisodeEmbeddingRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode.EpisodeExtractionQueueRepository
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode.EpisodeRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.group.GroupRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.source.SourceRecordRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.sourceimport.SourceImportJobQueueRepository
import com.homeassistant.platform.persistence.SqliteDatabases

object RepositoryFactory {
    /** Builds the repositories that read and write [db]. */
    fun create(db: SqliteDatabases): RepositoryStores {
        return RepositoryStores(
            sourceRecords = SourceRecordRepositoryImpl(db),
            episodes = EpisodeRepositoryImpl(db),
            episodeExtractionQueue = EpisodeExtractionQueueRepository(db),
            sourceImportJobQueue = SourceImportJobQueueRepository(db),
            components = ComponentRepositoryImpl(db),
            componentEmbeddings = ComponentEmbeddingRepositoryImpl(db),
            groups = GroupRepositoryImpl(db),
            componentAssignmentOutbox = ComponentAssignmentOutboxRepository(db),
            episodeEmbeddings = EpisodeEmbeddingRepositoryImpl(db),
            chatSessions = ChatSessionRepositoryImpl(db),
            financeTransactions = FinanceTransactionRepositoryImpl(db),
            paymentMethodSettings = PaymentMethodSettingRepositoryImpl(db),
            routingAccounts = RoutingAccountRepositoryImpl(db),
        )
    }
}
