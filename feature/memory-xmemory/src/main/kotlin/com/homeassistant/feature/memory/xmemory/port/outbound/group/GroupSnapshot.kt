package com.homeassistant.feature.memory.xmemory.port.outbound.group

import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import com.homeassistant.feature.memory.xmemory.domain.group.Group
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.ComponentEmbeddingKey
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.Embedding

data class StoredGroup(val group: Group, val revision: Long, val centroid: EmbeddingVector) {
    init { require(revision > 0) }
}

data class GroupSnapshot(
    val groups: List<StoredGroup>,
    val embeddings: Map<Int, Embedding<ComponentEmbeddingKey>>,
)
