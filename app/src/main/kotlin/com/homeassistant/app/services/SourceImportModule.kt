package com.homeassistant.app.services

import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.sourceimport.adapter.inbound.scheduler.SourceImportWorker
import com.homeassistant.feature.sourceimport.adapter.outbound.identity.IdentityHouseholdMembers
import com.homeassistant.feature.sourceimport.adapter.outbound.identity.IdentityPermissionPolicy
import com.homeassistant.feature.sourceimport.adapter.outbound.persistence.KnowledgeProposalRepositoryImpl
import com.homeassistant.feature.sourceimport.adapter.outbound.persistence.SourceImportJobQueueRepository
import com.homeassistant.feature.sourceimport.adapter.outbound.persistence.SourceRecordRepositoryImpl
import com.homeassistant.feature.sourceimport.adapter.outbound.reference.ModelSourceReferenceInterpreter
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStoredListener
import com.homeassistant.feature.sourceimport.usecase.AnalyzeSubmittedSourcesService
import com.homeassistant.feature.sourceimport.usecase.HouseholdImportBacklogService
import com.homeassistant.feature.sourceimport.usecase.KnowledgeProposalsService
import com.homeassistant.feature.sourceimport.usecase.SourceImportService
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.platform.llm.CompletionClient
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.platform.runtime.Runtime

/**
 * Assembles source import over [db] and the worker that completes submitted import jobs, whose progress open pages are
 * told of through [publishLiveUpdate].
 */
internal class SourceImportModule(
    db: SqliteDatabases,
    completionClient: CompletionClient,
    households: Households,
    memberships: HouseholdMemberships,
    sourceRecordsStoredListeners: List<SourceRecordsStoredListener>,
    publishLiveUpdate: PublishLiveUpdate,
) {
    private val householdMembers = IdentityHouseholdMembers(households, memberships)
    private val sourceRecords = SourceRecordRepositoryImpl(db)
    private val jobs = SourceImportJobQueueRepository(db)

    /** Accepts submitted source records. */
    val sourceImport = SourceImportService(
        sourceRecords = sourceRecords,
        jobs = jobs,
        household = householdMembers,
        publishLiveUpdate = publishLiveUpdate,
    )

    /** Keeps what the chat agent proposes to remember until its user decides. */
    val knowledgeProposals = KnowledgeProposalsService(
        proposals = KnowledgeProposalRepositoryImpl(db),
        sourceImport = sourceImport,
        household = householdMembers,
        unitOfWork = db,
        publishLiveUpdate = publishLiveUpdate,
    )

    /** Shows a household's admins how its members' imports are going. */
    val importBacklog = HouseholdImportBacklogService(
        jobs = jobs,
        household = householdMembers,
        permissions = IdentityPermissionPolicy(memberships),
    )

    private val analyzeSubmittedSources = AnalyzeSubmittedSourcesService(
        jobs = jobs,
        sourceRecords = sourceRecords,
        referenceInterpreter = ModelSourceReferenceInterpreter(completionClient),
        listeners = sourceRecordsStoredListeners,
        publishLiveUpdate = publishLiveUpdate,
    )

    /** The worker that completes submitted import jobs. */
    val runtimes: List<Runtime> = listOf(SourceImportWorker(analyzeSubmittedSources))
}
