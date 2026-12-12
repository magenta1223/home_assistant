package com.homeassistant.app.services

import com.homeassistant.adapter.inbound.scheduler.SourceImportWorker
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.adapter.outbound.reference.ModelSourceReferenceInterpreter
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.sourceimport.adapter.outbound.IdentityHouseholdMembers
import com.homeassistant.feature.sourceimport.adapter.outbound.IdentityPermissionPolicy
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStoredListener
import com.homeassistant.feature.sourceimport.usecase.AnalyzeSubmittedSourcesService
import com.homeassistant.feature.sourceimport.usecase.HouseholdImportBacklogService
import com.homeassistant.feature.sourceimport.usecase.SourceImportService
import com.homeassistant.platform.llm.CompletionClient
import com.homeassistant.platform.runtime.Runtime

/** Assembles source import and the worker that completes submitted import jobs. */
internal class SourceImportModule(
    repositories: RepositoryStores,
    completionClient: CompletionClient,
    households: Households,
    memberships: HouseholdMemberships,
    sourceRecordsStoredListeners: List<SourceRecordsStoredListener>,
) {
    private val householdMembers = IdentityHouseholdMembers(households, memberships)

    /** Accepts submitted source records. */
    val sourceImport = SourceImportService(
        sourceRecords = repositories.sourceRecords,
        jobs = repositories.sourceImportJobQueue,
        household = householdMembers,
    )

    /** Shows a household's admins how its members' imports are going. */
    val importBacklog = HouseholdImportBacklogService(
        jobs = repositories.sourceImportJobQueue,
        household = householdMembers,
        permissions = IdentityPermissionPolicy(memberships),
    )

    private val analyzeSubmittedSources = AnalyzeSubmittedSourcesService(
        jobs = repositories.sourceImportJobQueue,
        sourceRecords = repositories.sourceRecords,
        referenceInterpreter = ModelSourceReferenceInterpreter(completionClient),
        listeners = sourceRecordsStoredListeners,
    )

    /** The worker that completes submitted import jobs. */
    val runtimes: List<Runtime> = listOf(SourceImportWorker(analyzeSubmittedSources))
}
