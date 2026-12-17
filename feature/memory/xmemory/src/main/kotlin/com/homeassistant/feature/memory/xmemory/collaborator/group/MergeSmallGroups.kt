package com.homeassistant.feature.memory.xmemory.collaborator.group

import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingGeometry
import com.homeassistant.feature.memory.xmemory.domain.group.GroupMerge
import com.homeassistant.feature.memory.xmemory.domain.group.GroupMergePolicy
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupChange
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupChangeConflict
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupSnapshot
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupTarget
import com.homeassistant.feature.memory.xmemory.port.outbound.group.ResultingGroup
import com.homeassistant.sharedkernel.HouseholdId

/**
 * Merges single-Component Groups into neighbors of the same household, one merge at a time on a fresh snapshot of that
 * household, until the policy finds none or [maxConflicts] writes lost to concurrent changes. Every merge removes a
 * Group, so the loop ends.
 * It must run after Group vectors were refreshed: scores from outdated Component vectors would merge the wrong Groups.
 */
class MergeSmallGroups(
    private val groups: GroupRepository,
    private val policy: GroupMergePolicy,
    private val maxConflicts: Int = 3,
) {
    init { require(maxConflicts > 0) }

    /**
     * Merges in every household until no single-Component Group has a neighbor worth merging into, or concurrent changes
     * won [maxConflicts] writes.
     * @throws IllegalStateException when a Group still holds an outdated Component vector.
     */
    fun execute() = groups.findGroupedHouseholds().forEach(::mergeWithin)

    /** Merges within [household], one merge per fresh snapshot. */
    private fun mergeWithin(household: HouseholdId) {
        var conflicts = 0
        while (true) {
            val snapshot = groups.findSnapshot(household)
            val merge = policy.decide(
                snapshot.groups.map { it.group },
                snapshot.groups.associate { it.group.id to it.centroid },
                snapshot.embeddings.mapValues { it.value.vector },
            ) ?: break
            runCatching { groups.save(changeFor(household, snapshot, merge)) }.onFailure { error ->
                if (error !is GroupChangeConflict) throw error
                if (++conflicts == maxConflicts) return
            }
        }
    }

    private fun changeFor(household: HouseholdId, snapshot: GroupSnapshot, merge: GroupMerge): GroupChange {
        val selected = snapshot.groups.filter { it.group.id == merge.survivor || it.group.id == merge.absorbed }
        val componentIds = selected.flatMap { it.group.componentIds }.toSet()
        val embeddings = snapshot.embeddings.filterKeys { it in componentIds }
        return GroupChange(
            household,
            selected.associate { it.group.id to it.revision }, emptySet(),
            listOf(
                ResultingGroup(
                    GroupTarget.Existing(merge.survivor), componentIds,
                    EmbeddingGeometry.centroid(componentIds.sorted().map { embeddings.getValue(it).vector })
                )
            ),
            embeddings,
        )
    }
}
