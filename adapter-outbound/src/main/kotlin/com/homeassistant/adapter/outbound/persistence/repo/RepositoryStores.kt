package com.homeassistant.adapter.outbound.persistence.repo

import com.homeassistant.feature.chat.port.outbound.ChatSessionRepository
import com.homeassistant.feature.finance.port.outbound.FinanceTransactionRepository
import com.homeassistant.feature.finance.port.outbound.HouseholdMembers as FinanceHouseholdMembers
import com.homeassistant.feature.finance.port.outbound.PaymentMethodSettingRepository
import com.homeassistant.feature.finance.port.outbound.RoutingAccountRepository
import com.homeassistant.feature.identity.port.outbound.HouseholdRepository
import com.homeassistant.feature.identity.port.outbound.UserRepository
import com.homeassistant.feature.identity.port.outbound.UserSessionRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentOutbox
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.ComponentEmbeddingRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EpisodeEmbeddingRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupRepository
import com.homeassistant.feature.sourceimport.port.outbound.HouseholdMembers as SourceImportHouseholdMembers
import com.homeassistant.feature.sourceimport.port.outbound.PermissionPolicy as SourceImportPermissionPolicy
import com.homeassistant.feature.sourceimport.port.outbound.SourceImportJobQueue
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordRepository
import com.homeassistant.feature.todo.port.outbound.HouseholdMembers as TodoHouseholdMembers
import com.homeassistant.feature.todo.port.outbound.PermissionPolicy as TodoPermissionPolicy
import com.homeassistant.feature.todo.port.outbound.TodoRepository
import com.homeassistant.platform.notification.port.outbound.NotificationOutbox
import com.homeassistant.platform.notification.port.outbound.PushSender
import com.homeassistant.platform.notification.port.outbound.PushSubscriptionRepository

data class RepositoryStores(
    val sourceRecords: SourceRecordRepository,
    val episodes: EpisodeRepository,
    val episodeExtractionQueue: EpisodeExtractionQueue,
    val sourceImportJobQueue: SourceImportJobQueue,
    val components: ComponentRepository,
    val componentEmbeddings: ComponentEmbeddingRepository,
    val groups: GroupRepository,
    val componentAssignmentOutbox: ComponentAssignmentOutbox,
    val episodeEmbeddings: EpisodeEmbeddingRepository,
    val chatSessions: ChatSessionRepository,
    val users: UserRepository,
    val userSessions: UserSessionRepository,
    val households: HouseholdRepository,
    val financeTransactions: FinanceTransactionRepository,
    val financeHouseholdMembers: FinanceHouseholdMembers,
    val sourceImportHouseholdMembers: SourceImportHouseholdMembers,
    val sourceImportPermissions: SourceImportPermissionPolicy,
    val todoHouseholdMembers: TodoHouseholdMembers,
    val todoPermissions: TodoPermissionPolicy,
    val paymentMethodSettings: PaymentMethodSettingRepository,
    val routingAccounts: RoutingAccountRepository,
    val todos: TodoRepository,
    val pushSubscriptions: PushSubscriptionRepository,
    val notificationOutbox: NotificationOutbox,
    /** Pushes notifications, signed with the key pair kept in the same database. */
    val pushSender: PushSender,
)
