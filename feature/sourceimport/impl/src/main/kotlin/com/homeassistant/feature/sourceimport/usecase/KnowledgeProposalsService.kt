package com.homeassistant.feature.sourceimport.usecase

import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposal
import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposalId
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceDocumentDraft
import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportRequest
import com.homeassistant.feature.sourceimport.collaborator.IMPORT_JOBS
import com.homeassistant.feature.sourceimport.port.inbound.KnowledgeProposals
import com.homeassistant.feature.sourceimport.port.outbound.HouseholdMembers
import com.homeassistant.feature.sourceimport.port.outbound.KnowledgeProposalRepository
import com.homeassistant.feature.sourceimport.port.outbound.ProposalOwner
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UnitOfWork
import com.homeassistant.sharedkernel.UserAccessDeniedException
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.util.UUID

/**
 * Keeps proposals in [proposals] and submits an accepted one through [sourceImport]. Submitting it and deleting the
 * proposal run as one [unitOfWork], so a failure keeps the proposal and stores nothing. The user's open pages are
 * told through [publishLiveUpdate] once that is committed, because [sourceImport] tells them before the commit, when
 * they could still read the old import jobs.
 */
class KnowledgeProposalsService(
    private val proposals: KnowledgeProposalRepository,
    private val sourceImport: SourceImport,
    private val household: HouseholdMembers,
    private val unitOfWork: UnitOfWork,
    private val publishLiveUpdate: PublishLiveUpdate,
    private val clock: Clock = Clock.systemUTC(),
) : KnowledgeProposals {
    override fun propose(userId: UserId, title: String, statement: String): KnowledgeProposal {
        val proposal = KnowledgeProposal(
            id = KnowledgeProposalId(UUID.randomUUID().toString()),
            title = title,
            content = "${displayNameOf(userId)}: $statement",
            proposedAt = clock.millis(),
        )
        proposals.save(ownerOf(userId), proposal)
        return proposal
    }

    override fun findWaiting(userId: UserId): List<KnowledgeProposal> = proposals.findByOwner(ownerOf(userId))

    override fun accept(userId: UserId, id: KnowledgeProposalId, access: AccessControl) {
        val saved = unitOfWork.execute {
            val owner = ownerOf(userId)
            val proposal = proposals.findByOwnerAndId(owner, id) ?: return@execute false
            sourceImport.submit(SourceImportRequest(userId, proposal.toSourceDocument(), access))
            proposals.deleteByOwnerAndId(owner, id)
            true
        }
        if (saved) publishLiveUpdate.publish(IMPORT_JOBS, setOf(userId))
    }

    override fun dismiss(userId: UserId, id: KnowledgeProposalId) = proposals.deleteByOwnerAndId(ownerOf(userId), id)

    /** [userId] in the household they are in now. */
    private fun ownerOf(userId: UserId): ProposalOwner =
        ProposalOwner(userId, household.findHouseholdOf(userId) ?: throw UserAccessDeniedException())

    private fun displayNameOf(userId: UserId): String =
        household.findMembersOf(userId).firstOrNull { it.userId == userId }?.displayName
            ?: throw UserAccessDeniedException()

    /**
     * The one record this proposal becomes; its id is the deduplication key, so saying the same again is a new record.
     */
    private fun KnowledgeProposal.toSourceDocument() = SourceDocumentDraft(
        source = SourceDescriptor(type = SOURCE_TYPE, name = title),
        records = listOf(SourceRecordDraft(deduplicationKey = id.value, content = content, recordedAt = proposedAt)),
    )

    private companion object {
        const val SOURCE_TYPE = "chat"
    }
}
