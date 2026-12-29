package com.homeassistant.feature.sourceimport.port.outbound

import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposal
import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposalId
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/** The user a proposal waits for and the household it was proposed in. */
data class ProposalOwner(val userId: UserId, val household: HouseholdId)

/** Stores the proposals waiting for their owner's decision. */
interface KnowledgeProposalRepository {
    /** Stores [proposal] as waiting for [owner]. */
    fun save(owner: ProposalOwner, proposal: KnowledgeProposal)

    /** The proposals waiting for [owner], oldest first. */
    fun findByOwner(owner: ProposalOwner): List<KnowledgeProposal>

    /** [owner]'s proposal [id], or null when it is not waiting. */
    fun findByOwnerAndId(owner: ProposalOwner, id: KnowledgeProposalId): KnowledgeProposal?

    /** Deletes [owner]'s proposal [id], if it is waiting. */
    fun deleteByOwnerAndId(owner: ProposalOwner, id: KnowledgeProposalId)
}
