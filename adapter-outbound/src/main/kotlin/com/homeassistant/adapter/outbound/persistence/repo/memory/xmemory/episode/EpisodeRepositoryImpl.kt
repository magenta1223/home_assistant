package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode

import com.homeassistant.adapter.outbound.persistence.db.tables.SourceRecordTable
import com.homeassistant.adapter.outbound.persistence.db.tables.SourceRecordViewerTable
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.EpisodeEvidenceTable
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.EpisodeTable
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.EpisodeViewerTable
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.component.ComponentAssignmentOutboxRepository
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId
import com.homeassistant.sharedkernel.Visibility
import org.jetbrains.exposed.sql.*
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Clock

internal class EpisodeRepositoryImpl(
    private val db: SqliteDatabases,
    private val clock: Clock = Clock.systemUTC(),
) : EpisodeRepository {

    override fun findVisibleTo(viewer: Viewer): List<Episode> = db.read {
        EpisodeTable.selectAll()
            .where(EpisodeAccessCondition.visibleTo(viewer))
            .orderBy(EpisodeTable.id)
            .map { it.toEpisode() }
    }

    override fun save(batch: EpisodeBatch): List<Episode> = db.write {
        val (createdBy, proposals, analyzedSourceRecordIds) = batch
        val recordIds = analyzedSourceRecordIds.distinct()
        val existingRecordIds = if (recordIds.isEmpty()) emptySet() else {
            SourceRecordTable.select(SourceRecordTable.id)
                .where { SourceRecordTable.id inList recordIds }
                .mapTo(mutableSetOf()) { it[SourceRecordTable.id] }
        }
        require(existingRecordIds.size == recordIds.size) { "Analyzed source records do not all exist" }
        proposals.forEach { item ->
            require(item.evidenceIds.isNotEmpty()) { "episode evidence is required" }
            require(item.evidenceIds.all { it in existingRecordIds }) {
                "Episode evidence must belong to the analyzed source batch"
            }
        }

        val accessByRecordId = existingRecordIds.associateWith(::sourceAccess)

        val now = clock.millis()
        val episodes = proposals.map { item ->
            val existing = EpisodeTable.selectAll()
                .where { EpisodeTable.idempotencyKey eq item.toIdempotencyKey(createdBy) }
                .singleOrNull()
            if (existing != null) {
                ensureOutbox(existing[EpisodeTable.id], now)
                existing.toEpisode()
            } else {
                val access = AccessControl.intersection(
                    item.evidenceIds.distinct().map(accessByRecordId::getValue),
                )
                val household = householdOf(item.evidenceIds)
                val episodeId = EpisodeTable.insert {
                    it[createdByUserId] = createdBy.value
                    it[householdId] = household
                    it[title] = item.title
                    it[content] = item.content
                    it[visibility] = access.visibility.name
                    it[idempotencyKey] = item.toIdempotencyKey(createdBy)
                    it[createdAt] = now
                }[EpisodeTable.id]
                item.evidenceIds.distinct().forEach { sourceRecordId ->
                    EpisodeEvidenceTable.insert {
                        it[EpisodeEvidenceTable.episodeId] = episodeId
                        it[EpisodeEvidenceTable.sourceRecordId] = sourceRecordId
                    }
                }
                access.allowedUserIds.forEach { allowedUserId ->
                    EpisodeViewerTable.insert {
                        it[EpisodeViewerTable.episodeId] = episodeId
                        it[userId] = allowedUserId
                    }
                }
                ensureOutbox(episodeId, now)
                item.toEpisode(createdBy, episodeId, now, access)
            }
        }
        EpisodeExtractionQueueRepository.markExtracted(recordIds, now)
        episodes
    }

    /** The household [evidenceIds] belong to; an episode belongs to the household of its evidence. */
    private fun householdOf(evidenceIds: List<Int>): String {
        val households = SourceRecordTable.select(SourceRecordTable.householdId)
            .where { SourceRecordTable.id inList evidenceIds }
            .withDistinct()
            .map { it[SourceRecordTable.householdId] }
        return households.singleOrNull() ?: throw IllegalArgumentException("episode evidence must belong to one household")
    }

    private fun ensureOutbox(episodeId: Int, now: Long) {
        ComponentAssignmentOutboxRepository.enqueue(episodeId, now)
    }

    internal fun ResultRow.toEpisode(): Episode {
        val episodeId = this[EpisodeTable.id]
        val evidenceRefs = EpisodeEvidenceTable.select(EpisodeEvidenceTable.sourceRecordId)
            .where { EpisodeEvidenceTable.episodeId eq episodeId }
            .map { it[EpisodeEvidenceTable.sourceRecordId] }
        return Episode(
            id = episodeId,
            createdByUserId = this[EpisodeTable.createdByUserId],
            title = this[EpisodeTable.title],
            content = this[EpisodeTable.content],
            access = AccessControl(
                Visibility.valueOf(this[EpisodeTable.visibility]),
                EpisodeViewerTable.select(EpisodeViewerTable.userId)
                    .where { EpisodeViewerTable.episodeId eq episodeId }
                    .mapTo(linkedSetOf()) { it[EpisodeViewerTable.userId] },
            ),
            evidenceRefs = evidenceRefs,
            createdAt = this[EpisodeTable.createdAt],
        )
    }

    private fun EpisodeProposal.toEpisode(
        userId: UserId,
        episodeId: Int,
        createdAt: Long,
        access: AccessControl,
    ): Episode {
        return Episode(
            id = episodeId,
            createdByUserId = userId.value,
            title = title,
            content = content,
            access = access,
            evidenceRefs = evidenceIds,
            createdAt = createdAt,
        )
    }

    private fun sourceAccess(sourceRecordId: Int): AccessControl {
        val visibility = SourceRecordTable.select(SourceRecordTable.visibility)
            .where { SourceRecordTable.id eq sourceRecordId }
            .single()[SourceRecordTable.visibility]
            .let(Visibility::valueOf)
        val viewers = if (visibility == Visibility.HOUSEHOLD) emptySet() else {
            SourceRecordViewerTable.select(SourceRecordViewerTable.userId)
                .where { SourceRecordViewerTable.sourceRecordId eq sourceRecordId }
                .mapTo(linkedSetOf()) { it[SourceRecordViewerTable.userId] }
        }
        return AccessControl(visibility, viewers)
    }

    /**
     * Includes the creator, content and evidence set. Source access is immutable and is
     * resolved from evidence by the atomic writer. Length-prefixing avoids
     * delimiter ambiguity; sorting evidence makes extractor ordering irrelevant across retries.
     */
    private fun EpisodeProposal.toIdempotencyKey(createdBy: UserId): String {
        val digest = MessageDigest.getInstance("SHA-256")
        sequenceOf(
            createdBy.value,
            content.trim(),
            evidenceIds.distinct().sorted().joinToString(","),
        ).forEach { field ->
            val bytes = field.toByteArray(StandardCharsets.UTF_8)
            digest.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(bytes.size).array())
            digest.update(bytes)
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }

}
