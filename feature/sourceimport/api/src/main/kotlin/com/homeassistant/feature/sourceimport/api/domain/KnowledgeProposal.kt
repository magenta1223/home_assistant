package com.homeassistant.feature.sourceimport.api.domain

/** Identifies a knowledge proposal. */
@JvmInline
value class KnowledgeProposalId(val value: String)

/** The [content] proposed at [proposedAt], in epoch milliseconds, to be saved word for word under the name [title]. */
data class KnowledgeProposal(
    val id: KnowledgeProposalId,
    val title: String,
    val content: String,
    val proposedAt: Long,
)
