package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.group

import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.*
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.EpisodeTable
import com.homeassistant.adapter.outbound.persistence.repo.embedding.EmbeddingVectorCodec
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.component.ComponentRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.embedding.ComponentEmbeddingRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode.EpisodeAccessCondition
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingGeometry
import com.homeassistant.feature.memory.xmemory.domain.group.*
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingSpace
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupChange
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupChangeConflict
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupRebuildRequired
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupSnapshot
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupTarget
import com.homeassistant.feature.memory.xmemory.port.outbound.group.StoredGroup
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.HouseholdId
import org.jetbrains.exposed.exceptions.ExposedSQLException
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.sqlite.SQLiteErrorCode
import org.sqlite.SQLiteException

internal class GroupRepositoryImpl(private val db: SqliteDatabases) : GroupRepository {
    override fun findSnapshot(household: HouseholdId): GroupSnapshot = db.read {
        val memberships = GroupMembershipTable.selectAll().where {
            GroupMembershipTable.groupId inSubQuery GroupTable.select(GroupTable.id).where { GroupTable.householdId eq household.value }
        }.toList()
        val keys = memberships.map { it[GroupMembershipTable.embeddingKey] }
        val embeddings = ComponentEmbeddingTable.selectAll().where { ComponentEmbeddingTable.key inList keys }
            .map { ComponentEmbeddingRepositoryImpl.decode(it) }.associateBy { it.key.componentId }
        val groups = storedGroups(memberships)
        check(memberships.size == embeddings.size) { "group embedding missing" }
        GroupSnapshot(groups, embeddings)
    }

    override fun findGroupedHouseholds(): List<HouseholdId> = db.read {
        GroupTable.select(GroupTable.householdId).withDistinct().orderBy(GroupTable.householdId)
            .map { HouseholdId(it[GroupTable.householdId]) }
    }

    override fun findVisibleTo(viewer: Viewer): List<StoredGroup> = db.read {
        storedGroups(GroupMembershipTable.selectAll().where {
            GroupMembershipTable.componentId inSubQuery ComponentTable.select(ComponentTable.id)
                .where(ComponentRepositoryImpl.sourcedFrom(EpisodeAccessCondition.visibleTo(viewer)))
        }.toList())
    }

    /** The Groups of [memberships], each holding only its Components among them; a Group without one is left out. */
    private fun storedGroups(memberships: List<ResultRow>): List<StoredGroup> {
        val byGroup = memberships.groupBy { it[GroupMembershipTable.groupId] }
        return GroupTable.selectAll().where { GroupTable.id inList byGroup.keys }.orderBy(GroupTable.id).map { row ->
            StoredGroup(
                Group(
                    row[GroupTable.id], byGroup.getValue(row[GroupTable.id])
                    .map { it[GroupMembershipTable.componentId] }.toSet()
                ), row[GroupTable.revision],
                EmbeddingVectorCodec.decode(row[GroupTable.centroid])
            )
        }
    }

    override fun save(change: GroupChange): List<Group> = try {
        db.write {
            verifyRevisionAndPartition(change)
            verifyEmbeddings(change)
            replaceGroups(change).zip(change.resultingGroups) { id, result -> Group(id, result.componentIds) }
        }
    } catch (error: ExposedSQLException) {
        if (!error.isBusy()) throw error
        throw GroupChangeConflict("a concurrent write held the database", error)
    }

    private fun verifyRevisionAndPartition(change: GroupChange) {
        val revisions = GroupTable.selectAll().where {
            (GroupTable.id inList change.expectedGroups.keys) and (GroupTable.householdId eq change.household.value)
        }.associate { it[GroupTable.id] to it[GroupTable.revision] }
        if (revisions != change.expectedGroups) throw concurrentChange()
        val consumed = GroupMembershipTable.selectAll().where { GroupMembershipTable.groupId inList revisions.keys }
            .map { it[GroupMembershipTable.componentId] }.toSet()
        val assignedIncoming = GroupMembershipTable.selectAll().where { GroupMembershipTable.componentId inList change.incomingComponentIds }.any()
        if (assignedIncoming) throw concurrentChange()
        require(consumed.intersect(change.incomingComponentIds).isEmpty())
        ComponentPartition(change.resultingGroups.map { it.componentIds }).requireConserves(consumed + change.incomingComponentIds)
        val components = ComponentTable.select(ComponentTable.id).where { ComponentTable.id inList change.embeddings.keys }
            .map { it[ComponentTable.id] }.toSet()
        require(components == change.embeddings.keys) { "component does not exist" }
        val households = ComponentTable.join(EpisodeTable, JoinType.INNER, ComponentTable.sourceEpisodeId, EpisodeTable.id)
            .select(EpisodeTable.householdId)
            .where { ComponentTable.id inList change.embeddings.keys }
            .withDistinct()
            .map { it[EpisodeTable.householdId] }
        require(households.all { it == change.household.value }) { "a Group holds only Components of its household" }
    }

    private fun verifyEmbeddings(change: GroupChange) {
        val stored = ComponentEmbeddingTable.selectAll().where {
            ComponentEmbeddingTable.key inList change.embeddings.values.map { ComponentEmbeddingRepositoryImpl.key(it.key) }
        }.map { ComponentEmbeddingRepositoryImpl.decode(it) }.associateBy { it.key.componentId }
        require(stored == change.embeddings) { "expected immutable vectors are missing or changed" }
        val versions = ComponentTable.selectAll().where { ComponentTable.id inList stored.keys }
            .associate { it[ComponentTable.id] to ComponentEmbeddingRepositoryImpl.version(it) }
        if (stored.values.any { versions[it.key.componentId] != it.key.version }) throw concurrentChange()
        val incoming = stored.values.map { it.key.space to it.vector.dimension }.toSet()
        if (incoming.size > 1 || incoming.any { (space, dimension) -> holdsOtherEmbeddings(change.household, space, dimension) }) {
            throw GroupRebuildRequired("cannot mix group embedding models, formats or dimensions")
        }
        change.resultingGroups.forEach { result ->
            val centroid = EmbeddingGeometry.centroid(result.componentIds.sorted().map { stored.getValue(it).vector })
            require(centroid == result.centroid) { "centroid does not match membership vectors" }
        }
    }

    /** Whether a Group of [household] already holds a Component whose vector is not of [space] and [dimension]. */
    private fun holdsOtherEmbeddings(household: HouseholdId, space: EmbeddingSpace, dimension: Int): Boolean {
        val storedDimension = CustomFunction("json_array_length", IntegerColumnType(), ComponentEmbeddingTable.vector)
        val other = exists(
            GroupMembershipTable
                .join(GroupTable, JoinType.INNER, GroupMembershipTable.groupId, GroupTable.id)
                .join(ComponentEmbeddingTable, JoinType.INNER, GroupMembershipTable.embeddingKey, ComponentEmbeddingTable.key)
                .select(GroupMembershipTable.componentId)
                .where {
                    (GroupTable.householdId eq household.value) and (
                        (ComponentEmbeddingTable.model neq space.model) or
                            (ComponentEmbeddingTable.inputFormat neq space.inputFormat) or
                            (storedDimension neq dimension)
                        )
                },
        )
        return Table.Dual.select(listOf(other)).single()[other]
    }

    private fun replaceGroups(change: GroupChange): List<Int> {
        GroupMembershipTable.deleteWhere { groupId inList change.expectedGroups.keys }
        val ids = change.resultingGroups.map { result ->
            val id = when (val target = result.target) {
                is GroupTarget.Existing -> {
                    GroupTable.update({ GroupTable.id eq target.id }) {
                        it[revision] = change.expectedGroups.getValue(target.id) + 1
                        it[centroid] = EmbeddingVectorCodec.encode(result.centroid)
                    }
                    target.id
                }
                is GroupTarget.Created -> GroupTable.insert {
                    it[householdId] = change.household.value
                    it[revision] = 1
                    it[centroid] = EmbeddingVectorCodec.encode(result.centroid)
                }[GroupTable.id]
            }
            result.componentIds.sorted().forEach { component ->
                GroupMembershipTable.insert {
                    it[componentId] = component
                    it[groupId] = id
                    it[embeddingKey] = ComponentEmbeddingRepositoryImpl.key(change.embeddings.getValue(component).key)
                }
            }
            id
        }
        GroupTable.deleteWhere { id inList (change.expectedGroups.keys - ids.toSet()) }
        return ids
    }

    private fun concurrentChange() = GroupChangeConflict("a concurrent change updated the expected Groups")

    /** True when SQLite refused the write because another connection held the database lock. */
    private fun ExposedSQLException.isBusy(): Boolean =
        (cause as? SQLiteException)?.resultCode?.let { it.code and 0xFF == SQLiteErrorCode.SQLITE_BUSY.code } == true
}
