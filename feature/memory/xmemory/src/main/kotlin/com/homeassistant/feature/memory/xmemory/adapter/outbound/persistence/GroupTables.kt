package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import org.jetbrains.exposed.v1.core.Table

internal object ComponentEmbeddingTable : Table("component_embeddings") {
    val key = text("cache_key")
    val componentId = integer("component_id").references(ComponentTable.id)
    val version = text("version")
    val model = text("model")
    val inputFormat = text("input_format")
    val vector = binary("vector")
    override val primaryKey = PrimaryKey(key)
}

internal object GroupTable : Table("component_groups") {
    val id = integer("id").autoIncrement()
    val householdId = text("household_id").index()
    val revision = long("revision")
    val centroid = binary("centroid")
    override val primaryKey = PrimaryKey(id)
}

internal object GroupMembershipTable : Table("component_group_memberships") {
    val componentId = integer("component_id").references(ComponentTable.id)
    val groupId = integer("group_id").references(GroupTable.id).index()
    val embeddingKey = text("embedding_key").references(ComponentEmbeddingTable.key)
    override val primaryKey = PrimaryKey(componentId)
}
