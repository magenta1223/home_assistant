package com.homeassistant.app.services

import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.feature.memory.api.port.inbound.UpdateMemory
import com.homeassistant.feature.memory.xmemory.adapter.inbound.event.SourceRecordsStoredSubscriber
import com.homeassistant.feature.memory.xmemory.adapter.outbound.componentextraction.ComponentExtractorImpl
import com.homeassistant.feature.memory.xmemory.adapter.outbound.episodeextraction.EpisodeExtractorImpl
import com.homeassistant.feature.memory.xmemory.adapter.outbound.identity.IdentityHouseholdMembers
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.ComponentAssignmentQueueRepository
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.ComponentEmbeddingRepositoryImpl
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.ComponentRepositoryImpl
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.EpisodeEmbeddingRepositoryImpl
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.EpisodeExtractionQueueRepository
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.EpisodeRepositoryImpl
import com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence.GroupRepositoryImpl
import com.homeassistant.feature.memory.xmemory.adapter.outbound.source.SourceImportRecordContents
import com.homeassistant.feature.memory.xmemory.collaborator.component.AssignEpisodeToComponents
import com.homeassistant.feature.memory.xmemory.collaborator.component.AssignWaitingEpisodes
import com.homeassistant.feature.memory.xmemory.collaborator.component.ComponentSearcher
import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareComponentEmbedding
import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareEpisodeEmbedding
import com.homeassistant.feature.memory.xmemory.collaborator.episode.EpisodeSearcher
import com.homeassistant.feature.memory.xmemory.collaborator.episode.ExtractEpisodes
import com.homeassistant.feature.memory.xmemory.collaborator.episode.ExtractWaitingSources
import com.homeassistant.feature.memory.xmemory.collaborator.group.MergeSmallGroups
import com.homeassistant.feature.memory.xmemory.collaborator.group.OrganizeComponentIntoGroups
import com.homeassistant.feature.memory.xmemory.collaborator.group.PlaceUnplacedComponents
import com.homeassistant.feature.memory.xmemory.domain.group.GroupMergePolicy
import com.homeassistant.feature.memory.xmemory.domain.group.GroupOrganizationPlanner
import com.homeassistant.feature.memory.xmemory.domain.group.GroupPlacementPolicy
import com.homeassistant.feature.memory.xmemory.domain.group.GroupPolicySettings
import com.homeassistant.feature.memory.xmemory.domain.group.GroupSplitPolicy
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.usecase.QueueStoredSourceRecords
import com.homeassistant.feature.memory.xmemory.usecase.XMemorySearchService
import com.homeassistant.feature.memory.xmemory.usecase.XMemoryUpdateService
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStoredListener
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceRecords
import com.homeassistant.platform.llm.CompletionClient
import com.homeassistant.platform.persistence.SqliteDatabases

/**
 * Assembles the xMemory method: Episodes extracted from stored source records, Components and Groups built from them,
 * and the memory search agents call over both. Only [updateMemory], [sourceRecordsStored] and [searchMemory] leave this
 * module.
 */
internal class XMemoryModule(
    db: SqliteDatabases,
    embeddings: EmbeddingGenerator,
    completionClient: CompletionClient,
    groupSettings: GroupPolicySettings,
    memberships: HouseholdMemberships,
    sourceRecords: SourceRecords,
) {
    private val episodes = EpisodeRepositoryImpl(db)
    private val episodeExtractionQueue = EpisodeExtractionQueueRepository(db)
    private val componentAssignmentQueue = ComponentAssignmentQueueRepository(db)
    private val sourceRecordContents = SourceImportRecordContents(sourceRecords)
    private val components = ComponentRepositoryImpl(db)
    private val groups = GroupRepositoryImpl(db)
    private val episodeEmbeddings = PrepareEpisodeEmbedding(embeddings, EpisodeEmbeddingRepositoryImpl(db))
    private val componentEmbeddings = PrepareComponentEmbedding(embeddings, ComponentEmbeddingRepositoryImpl(db))

    /** Memorizes stored source records as Episodes, Components and Groups. */
    val updateMemory: UpdateMemory = XMemoryUpdateService(
        ExtractWaitingSources(
            sourceRecordContents,
            episodeExtractionQueue,
            ExtractEpisodes(
                EpisodeExtractorImpl(completionClient),
                episodes,
                componentAssignmentQueue,
                episodeExtractionQueue,
                db,
            ),
        ),
        AssignWaitingEpisodes(
            sourceRecordContents,
            componentAssignmentQueue,
            AssignEpisodeToComponents(
                components,
                episodeEmbeddings,
                componentEmbeddings,
                ComponentExtractorImpl(completionClient),
            ),
        ),
        PlaceUnplacedComponents(
            components,
            OrganizeComponentIntoGroups(
                groups,
                componentEmbeddings,
                GroupOrganizationPlanner(GroupPlacementPolicy(groupSettings), GroupSplitPolicy(groupSettings)),
            ),
        ),
        MergeSmallGroups(groups, GroupMergePolicy(groupSettings)),
    )

    /** Queues the source records sourceimport announces for Episode extraction. */
    val sourceRecordsStored: SourceRecordsStoredListener =
        SourceRecordsStoredSubscriber(QueueStoredSourceRecords(sourceRecordContents, episodeExtractionQueue))

    /** The memory search agents call during a turn: the Components and Episodes a user can read that relate to a query. */
    val searchMemory: SearchMemory = XMemorySearchService(
        ComponentSearcher(
            components = components,
            groups = groups,
            queries = embeddings,
            componentEmbeddings = componentEmbeddings,
        ),
        EpisodeSearcher(episodes, embeddings, episodeEmbeddings),
        IdentityHouseholdMembers(memberships),
    )
}
