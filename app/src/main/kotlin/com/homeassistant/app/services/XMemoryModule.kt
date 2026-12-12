package com.homeassistant.app.services

import com.homeassistant.adapter.outbound.memory.xmemory.componentextraction.ComponentExtractorImpl
import com.homeassistant.adapter.outbound.memory.xmemory.episodeextraction.EpisodeExtractorImpl
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.feature.memory.api.port.inbound.UpdateMemory
import com.homeassistant.feature.memory.xmemory.adapter.outbound.IdentityHouseholdMembers
import com.homeassistant.feature.memory.xmemory.domain.group.GroupMergePolicy
import com.homeassistant.feature.memory.xmemory.domain.group.GroupOrganizationPlanner
import com.homeassistant.feature.memory.xmemory.domain.group.GroupPlacementPolicy
import com.homeassistant.feature.memory.xmemory.domain.group.GroupPolicySettings
import com.homeassistant.feature.memory.xmemory.domain.group.GroupSplitPolicy
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.usecase.XMemorySearchService
import com.homeassistant.feature.memory.xmemory.usecase.XMemoryUpdateService
import com.homeassistant.feature.memory.xmemory.usecase.component.AssignEpisodeToComponents
import com.homeassistant.feature.memory.xmemory.usecase.component.ComponentSearcher
import com.homeassistant.feature.memory.xmemory.usecase.embedding.PrepareComponentEmbedding
import com.homeassistant.feature.memory.xmemory.usecase.embedding.PrepareEpisodeEmbedding
import com.homeassistant.feature.memory.xmemory.usecase.episode.EpisodeSearcher
import com.homeassistant.feature.memory.xmemory.usecase.episode.ExtractEpisodes
import com.homeassistant.feature.memory.xmemory.usecase.episode.QueueStoredSourceRecords
import com.homeassistant.feature.memory.xmemory.usecase.group.MergeSmallGroups
import com.homeassistant.feature.memory.xmemory.usecase.group.OrganizeComponentIntoGroups
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStoredListener
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceRecords
import com.homeassistant.platform.llm.CompletionClient

/**
 * Assembles the xMemory method: Episodes extracted from stored source records, Components and Groups built from them,
 * and the memory search agents call over both. Only [updateMemory], [sourceRecordsStored] and [searchMemory] leave this
 * module.
 */
internal class XMemoryModule(
    repositories: RepositoryStores,
    embeddings: EmbeddingGenerator,
    completionClient: CompletionClient,
    groupSettings: GroupPolicySettings,
    memberships: HouseholdMemberships,
    sourceRecords: SourceRecords,
) {
    private val episodeEmbeddings = PrepareEpisodeEmbedding(embeddings, repositories.episodeEmbeddings)
    private val componentEmbeddings = PrepareComponentEmbedding(embeddings, repositories.componentEmbeddings)

    /** Memorizes stored source records as Episodes, Components and Groups. */
    val updateMemory: UpdateMemory = XMemoryUpdateService(
        sourceRecords,
        repositories.episodeExtractionQueue,
        ExtractEpisodes(EpisodeExtractorImpl(completionClient), repositories.episodes),
        repositories.componentAssignmentOutbox,
        repositories.components,
        AssignEpisodeToComponents(
            repositories.components,
            episodeEmbeddings,
            componentEmbeddings,
            ComponentExtractorImpl(completionClient),
        ),
        OrganizeComponentIntoGroups(
            repositories.groups,
            componentEmbeddings,
            GroupOrganizationPlanner(GroupPlacementPolicy(groupSettings), GroupSplitPolicy(groupSettings)),
        ),
        MergeSmallGroups(repositories.groups, GroupMergePolicy(groupSettings)),
    )

    /** Queues the source records sourceimport announces for Episode extraction. */
    val sourceRecordsStored: SourceRecordsStoredListener = QueueStoredSourceRecords(repositories.episodeExtractionQueue)

    /** The memory search agents call during a turn: the Components and Episodes a user can read that relate to a query. */
    val searchMemory: SearchMemory = XMemorySearchService(
        ComponentSearcher(
            components = repositories.components,
            groups = repositories.groups,
            queries = embeddings,
            componentEmbeddings = componentEmbeddings,
        ),
        EpisodeSearcher(repositories.episodes, embeddings, episodeEmbeddings),
        IdentityHouseholdMembers(memberships),
    )
}
