package com.homeassistant.app.services

import com.homeassistant.adapter.inbound.scheduler.SourceImportWorker
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.adapter.outbound.reference.ModelSourceReferenceInterpreter
import com.homeassistant.feature.sourceimport.usecase.AnalyzeSubmittedSourcesService
import com.homeassistant.feature.sourceimport.usecase.HouseholdImportBacklogService
import com.homeassistant.feature.sourceimport.usecase.SourceImportService
import com.homeassistant.platform.llm.CompletionClient
import com.homeassistant.platform.runtime.Runtime

/** Assembles source import and the worker that completes submitted import jobs. */
internal class SourceImportModule(
    repositories: RepositoryStores,
    completionClient: CompletionClient,
) {
    /** Accepts submitted source records. */
    val sourceImport = SourceImportService(
        sourceRecords = repositories.sourceRecords,
        jobs = repositories.sourceImportJobQueue,
        household = repositories.sourceImportHouseholdMembers,
    )

    /** Shows a household's admins how its members' imports are going. */
    val importBacklog = HouseholdImportBacklogService(
        jobs = repositories.sourceImportJobQueue,
        household = repositories.sourceImportHouseholdMembers,
        permissions = repositories.sourceImportPermissions,
    )

    private val analyzeSubmittedSources = AnalyzeSubmittedSourcesService(
        jobs = repositories.sourceImportJobQueue,
        sourceRecords = repositories.sourceRecords,
        referenceInterpreter = ModelSourceReferenceInterpreter(completionClient),
    )

    /** The worker that completes submitted import jobs. */
    val runtimes: List<Runtime> = listOf(SourceImportWorker(analyzeSubmittedSources))
}
