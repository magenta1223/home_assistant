package com.homeassistant.feature.memory.xmemory.collaborator.embedding

import com.homeassistant.feature.memory.xmemory.domain.component.Component
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.ComponentEmbeddingKey
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.ComponentEmbeddingRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.Embedding
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingSpace

/**
 * Provides a Component's vector for Group organization, generating and storing it only when its statement is not stored yet.
 * The vector embeds the Component's statement as a document, so Components compare with episodes and questions.
 */
class PrepareComponentEmbedding(
    private val generator: EmbeddingGenerator,
    private val store: ComponentEmbeddingRepository,
) {
    /** The model and input format every prepared vector belongs to. */
    val space: EmbeddingSpace get() = generator.space

    /** The stored vector of [component]'s statement in [space], generated and stored first when missing. */
    fun prepare(component: Component): Embedding<ComponentEmbeddingKey> = prepareAll(listOf(component)).single()

    /**
     * The stored vectors of [components]' statements in [space], in their order. The stored ones are read in one lookup,
     * and only the missing ones are generated and stored.
     */
    fun prepareAll(components: Collection<Component>): List<Embedding<ComponentEmbeddingKey>> {
        val statements = components.associate { ComponentEmbeddingKey.of(it.id, it.statement, space) to it.statement }
        val stored = store.findAll(statements.keys).associateBy { it.key }
        return statements.map { (key, statement) -> stored[key] ?: store.save(Embedding(key, generator.embedDocument(statement))) }
    }
}
