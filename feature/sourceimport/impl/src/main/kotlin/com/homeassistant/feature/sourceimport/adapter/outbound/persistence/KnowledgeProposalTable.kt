package com.homeassistant.feature.sourceimport.adapter.outbound.persistence

import org.jetbrains.exposed.v1.core.Table

internal object KnowledgeProposalTable : Table("knowledge_proposals") {
    val id = text("id")
    val proposedTo = text("proposed_to")
    val householdId = text("household_id")
    val title = text("title")
    val content = text("content")
    val proposedAt = long("proposed_at")
    override val primaryKey = PrimaryKey(id)

    init {
        index(false, proposedTo, householdId)
    }
}
