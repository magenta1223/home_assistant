package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.component

import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.ComponentExtractionTable
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.ComponentTable
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.EpisodeTable
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.EpisodeViewerTable
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.GroupMembershipTable
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode.EpisodeAccessCondition
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.component.Component
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.Visibility
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inSubQuery

internal class ComponentRepositoryImpl(private val db: SqliteDatabases) : ComponentRepository {
    override fun findCovering(access: AccessControl, household: HouseholdId): List<Component> = db.read {
        fromEpisodes(EpisodeAccessCondition.covering(access, household))
    }

    override fun findVisibleTo(viewer: Viewer): List<Component> = db.read {
        fromEpisodes(EpisodeAccessCondition.visibleTo(viewer))
    }

    override fun findUngroupedAfter(afterId: Int, limit: Int): List<Component> = db.read {
        require(limit > 0)
        components(ComponentTable.selectAll().where {
            (ComponentTable.id greater afterId) and
                notExists(GroupMembershipTable.selectAll().where { GroupMembershipTable.componentId eq ComponentTable.id })
        }.orderBy(ComponentTable.id).limit(limit))
    }

    /** A second extraction of the same episode violates the extraction key and rolls back the whole write. */
    override fun save(extraction: EpisodeComponents): List<Component> = db.write {
        val episodeId = extraction.episodeId
        require(extraction.statements.none(String::isBlank)) { "a component statement must not be blank" }
        require(EpisodeTable.select(EpisodeTable.id).where { EpisodeTable.id eq episodeId }.any()) { "episode reference does not exist" }
        ComponentExtractionTable.insert { it[ComponentExtractionTable.episodeId] = episodeId }
        withIds(extraction.statements.map { text ->
            ComponentTable.insert {
                it[statement] = text
                it[sourceEpisodeId] = episodeId
            }[ComponentTable.id]
        })
    }

    private fun withIds(ids: Collection<Int>): List<Component> =
        if (ids.isEmpty()) emptyList() else components(ComponentTable.selectAll().where { ComponentTable.id inList ids })

    private fun fromEpisodes(episodes: Op<Boolean>): List<Component> = components(ComponentTable.selectAll().where(sourcedFrom(episodes)))

    private fun components(query: Query): List<Component> {
        val rows = query.orderBy(ComponentTable.id).toList()
        val sources = sourceEpisodes(rows.map { it[ComponentTable.sourceEpisodeId] }.distinct())
        return rows.map { row ->
            val source = sources.getValue(row[ComponentTable.sourceEpisodeId])
            Component(row[ComponentTable.id], row[ComponentTable.statement], source.id, source.access, source.household)
        }
    }

    /** The access and household of each of [episodeIds], which their Components take. */
    private fun sourceEpisodes(episodeIds: List<Int>): Map<Int, SourceEpisode> {
        if (episodeIds.isEmpty()) return emptyMap()
        val viewers = EpisodeViewerTable.selectAll().where { EpisodeViewerTable.episodeId inList episodeIds }
            .groupBy({ it[EpisodeViewerTable.episodeId] }, { it[EpisodeViewerTable.userId] })
        return EpisodeTable.select(EpisodeTable.id, EpisodeTable.visibility, EpisodeTable.householdId)
            .where { EpisodeTable.id inList episodeIds }
            .associate { row ->
                val id = row[EpisodeTable.id]
                val visibility = Visibility.valueOf(row[EpisodeTable.visibility])
                val access = AccessControl(visibility, if (visibility == Visibility.HOUSEHOLD) emptySet() else viewers[id].orEmpty().toSet())
                id to SourceEpisode(id, access, HouseholdId(row[EpisodeTable.householdId]))
            }
    }

    private data class SourceEpisode(val id: Int, val access: AccessControl, val household: HouseholdId)

    companion object {
        /** Components whose source episode matches [episodes]; a Component's access is its source episode's. */
        fun sourcedFrom(episodes: Op<Boolean>): Op<Boolean> =
            ComponentTable.sourceEpisodeId inSubQuery EpisodeTable.select(EpisodeTable.id).where(episodes)
    }
}
