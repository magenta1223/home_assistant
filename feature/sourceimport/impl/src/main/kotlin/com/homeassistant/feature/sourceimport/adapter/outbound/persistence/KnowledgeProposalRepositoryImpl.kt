package com.homeassistant.feature.sourceimport.adapter.outbound.persistence

import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposal
import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposalId
import com.homeassistant.feature.sourceimport.port.outbound.KnowledgeProposalRepository
import com.homeassistant.feature.sourceimport.port.outbound.ProposalOwner
import com.homeassistant.platform.persistence.SqliteDatabases
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll

/** Keeps the waiting proposals in [db]. */
class KnowledgeProposalRepositoryImpl(private val db: SqliteDatabases) : KnowledgeProposalRepository {
    override fun save(owner: ProposalOwner, proposal: KnowledgeProposal) {
        db.write {
            KnowledgeProposalTable.insert {
                it[id] = proposal.id.value
                it[proposedTo] = owner.userId.value
                it[householdId] = owner.household.value
                it[title] = proposal.title
                it[content] = proposal.content
                it[proposedAt] = proposal.proposedAt
            }
        }
    }

    override fun findByOwner(owner: ProposalOwner): List<KnowledgeProposal> = db.read {
        KnowledgeProposalTable.selectAll()
            .where { ownedBy(owner) }
            .orderBy(KnowledgeProposalTable.proposedAt, SortOrder.ASC)
            .map { it.toProposal() }
    }

    override fun findByOwnerAndId(owner: ProposalOwner, id: KnowledgeProposalId): KnowledgeProposal? = db.read {
        KnowledgeProposalTable.selectAll()
            .where { ownedBy(owner) and (KnowledgeProposalTable.id eq id.value) }
            .singleOrNull()
            ?.toProposal()
    }

    override fun deleteByOwnerAndId(owner: ProposalOwner, id: KnowledgeProposalId) {
        db.write {
            KnowledgeProposalTable.deleteWhere { ownedBy(owner) and (KnowledgeProposalTable.id eq id.value) }
        }
    }

    private fun ownedBy(owner: ProposalOwner): Op<Boolean> =
        (KnowledgeProposalTable.proposedTo eq owner.userId.value) and
            (KnowledgeProposalTable.householdId eq owner.household.value)

    private fun ResultRow.toProposal() = KnowledgeProposal(
        id = KnowledgeProposalId(this[KnowledgeProposalTable.id]),
        title = this[KnowledgeProposalTable.title],
        content = this[KnowledgeProposalTable.content],
        proposedAt = this[KnowledgeProposalTable.proposedAt],
    )
}
