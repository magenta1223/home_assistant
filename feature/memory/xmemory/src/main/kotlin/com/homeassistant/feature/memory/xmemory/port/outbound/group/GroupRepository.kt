package com.homeassistant.feature.memory.xmemory.port.outbound.group

import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.group.Group
import com.homeassistant.sharedkernel.HouseholdId

/** A [GroupChange] lost to a concurrent change: an expected Group revision no longer matches or another write held the store. */
class GroupChangeConflict(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

/** Stored Groups. Trusted internal metadata only; this is not an ACL-filtered user projection. */
interface GroupRepository {
    /**
     * Every Group of [household] with its revision, centroid and the Component vectors it used, read at one point in
     * time. Placement takes the nearest centroid of every Group of the household, and split and merge score its whole
     * partition, so every Group of the household is an input to the decision and no other is.
     */
    fun findSnapshot(household: HouseholdId): GroupSnapshot

    /** The households that have at least one Group. */
    fun findGroupedHouseholds(): List<HouseholdId>

    /**
     * Every Group holding a Component [viewer] can read, with only those Components and its stored centroid, for
     * search.
     * A Group with no such Component is left out, since nothing in it could be returned.
     */
    fun findVisibleTo(viewer: Viewer): List<StoredGroup>

    /**
     * Atomically checks revisions, validates the exact partition within [GroupChange.household] and replaces membership
     * and centroids; returns the resulting Groups in [GroupChange.resultingGroups] order.
     * @throws GroupChangeConflict when an expected Group revision changed or a concurrent write held the database.
     */
    fun save(change: GroupChange): List<Group>
}
