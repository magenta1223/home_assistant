package com.homeassistant.feature.sourceimport.port.inbound

import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposal
import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposalId
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId

/**
 * Keeps what an agent proposes to remember until the user it was proposed to accepts or dismisses it. A user sees and
 * decides only their own proposals, and only while in the household they were proposed in.
 */
interface KnowledgeProposals {
    /** Keeps [statement], titled [title], as said by [userId] and returns it waiting for their decision. */
    fun propose(userId: UserId, title: String, statement: String): KnowledgeProposal

    /** The proposals waiting for [userId]'s decision, oldest first. */
    fun findWaiting(userId: UserId): List<KnowledgeProposal>

    /**
     * Submits [userId]'s proposal [id] as a source record readable as [access] and stops keeping it, both or neither.
     * Does nothing when no such proposal is waiting.
     */
    fun accept(userId: UserId, id: KnowledgeProposalId, access: AccessControl)

    /** Drops [userId]'s proposal [id] without saving it. Does nothing when no such proposal is waiting. */
    fun dismiss(userId: UserId, id: KnowledgeProposalId)
}
