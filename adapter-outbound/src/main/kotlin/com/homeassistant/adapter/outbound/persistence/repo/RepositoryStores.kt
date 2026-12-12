package com.homeassistant.adapter.outbound.persistence.repo

import com.homeassistant.feature.chat.port.outbound.ChatSessionRepository
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentOutbox
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.ComponentEmbeddingRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EpisodeEmbeddingRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupRepository

data class RepositoryStores(
    val episodes: EpisodeRepository,
    val episodeExtractionQueue: EpisodeExtractionQueue,
    val components: ComponentRepository,
    val componentEmbeddings: ComponentEmbeddingRepository,
    val groups: GroupRepository,
    val componentAssignmentOutbox: ComponentAssignmentOutbox,
    val episodeEmbeddings: EpisodeEmbeddingRepository,
    val chatSessions: ChatSessionRepository,
    val financeTransactions: FinanceTransactionRepository,
    val paymentMethodSettings: PaymentMethodSettingRepository,
    val routingAccounts: RoutingAccountRepository,
)
