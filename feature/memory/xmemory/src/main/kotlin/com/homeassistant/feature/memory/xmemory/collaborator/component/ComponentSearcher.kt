package com.homeassistant.feature.memory.xmemory.collaborator.component

import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareComponentEmbedding
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.component.Component
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingGeometry
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import com.homeassistant.feature.memory.xmemory.domain.retrieval.BackboneSelection
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupRepository

/**
 * xMemory-style search. Candidate Groups are the nearest Groups and their kNN neighbor Groups, which reach context
 * next to the question that the question itself is not near. Candidate Components are the Components of the backbone Groups,
 * plus the nearest Components directly, so a Component not yet in a Group is still found. Candidates are only Components
 * whose source episode the requester can read, and of them the backbone Components are kept.
 */
class ComponentSearcher(
    private val components: ComponentRepository,
    private val groups: GroupRepository,
    private val queries: EmbeddingGenerator,
    private val componentEmbeddings: PrepareComponentEmbedding,
    private val settings: ComponentSearchSettings = ComponentSearchSettings(),
    private val backbone: BackboneSelection = BackboneSelection(),
) {
    /** The backbone Components [viewer] can read for [query]. */
    fun search(viewer: Viewer, query: String): List<Component> {
        val readable = components.findVisibleTo(viewer)
        val vectors = readable.associate { it.id to componentEmbeddings.prepare(it).vector }
        if (vectors.isEmpty()) return emptyList()
        val question = queries.embedQuery(query.trim())
        val kept = backbone.select(candidateComponents(viewer, question, vectors), vectors, question, settings.componentLimit)
        val byId = readable.associateBy { it.id }
        return kept.map { byId.getValue(it) }
    }

    /**
     * The readable Components of the backbone candidate Groups, and the nearest [ComponentSearchSettings.componentPool]
     * readable Components.
     */
    private fun candidateComponents(viewer: Viewer, question: EmbeddingVector, vectors: Map<Int, EmbeddingVector>): Set<Int> {
        val byId = groups.findVisibleTo(viewer).associateBy { it.group.id }
        val groupCentroids = byId.mapValues { it.value.centroid }
        val candidates = candidateGroups(question, groupCentroids)
        val backboneGroups = backbone.select(candidates, groupCentroids, question, settings.groupLimit)
        return backboneGroups
            .flatMap { byId.getValue(it).group.componentIds }.toSet() +
                nearest(question, vectors, settings.componentPool)
    }

    /**
     * The nearest [ComponentSearchSettings.groupPool] Groups, then their neighbors most similar to the Group they neighbor,
     * up to [ComponentSearchSettings.groupCandidates]. Neighbors are not ranked by the question, which would drop first the
     * context next to the question that the expansion is for.
     */
    private fun candidateGroups(question: EmbeddingVector, groupCentroids: Map<Int, EmbeddingVector>): Set<Int> {
        val nearGroups = nearest(question, groupCentroids, settings.groupPool)
        val linked = nearGroups.flatMap { backbone.neighborsOf(it, groupCentroids) }
            .filter { it.first !in nearGroups }
            .sortedWith(compareByDescending<Pair<Int, Double>> { it.second }.thenBy { it.first })
            .map { it.first }
        return (nearGroups + linked).distinct().take(settings.groupCandidates).toSet()
    }

    private fun nearest(question: EmbeddingVector, vectors: Map<Int, EmbeddingVector>, limit: Int): List<Int> =
        EmbeddingGeometry.nearest(question, vectors, limit).map { it.first }
}
