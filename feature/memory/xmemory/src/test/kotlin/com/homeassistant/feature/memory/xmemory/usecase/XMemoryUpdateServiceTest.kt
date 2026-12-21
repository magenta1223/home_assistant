package com.homeassistant.feature.memory.xmemory.usecase

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.api.port.inbound.MemoryUpdateResult
import com.homeassistant.feature.memory.api.port.inbound.SourceMemorizationOutcome
import com.homeassistant.feature.memory.api.port.inbound.SourceMemorizationResult
import com.homeassistant.feature.memory.xmemory.collaborator.component.AssignEpisodeToComponents
import com.homeassistant.feature.memory.xmemory.collaborator.component.AssignWaitingEpisodes
import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareComponentEmbedding
import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareEpisodeEmbedding
import com.homeassistant.feature.memory.xmemory.collaborator.episode.ExtractEpisodes
import com.homeassistant.feature.memory.xmemory.collaborator.episode.ExtractWaitingSources
import com.homeassistant.feature.memory.xmemory.collaborator.group.MergeSmallGroups
import com.homeassistant.feature.memory.xmemory.collaborator.group.OrganizeComponentIntoGroups
import com.homeassistant.feature.memory.xmemory.collaborator.group.PlaceUnplacedComponents
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.component.Component
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.domain.group.Group
import com.homeassistant.feature.memory.xmemory.domain.group.GroupMergePolicy
import com.homeassistant.feature.memory.xmemory.domain.group.GroupOrganizationPlanner
import com.homeassistant.feature.memory.xmemory.domain.group.GroupPlacementPolicy
import com.homeassistant.feature.memory.xmemory.domain.group.GroupPolicySettings
import com.homeassistant.feature.memory.xmemory.domain.group.GroupSplitPolicy
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySource
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentTask
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentExtractor
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.ComponentEmbeddingKey
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.ComponentEmbeddingRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.Embedding
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingSpace
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EpisodeEmbeddingKey
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EpisodeEmbeddingRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionClaim
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractor
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupChange
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupRepository
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupSnapshot
import com.homeassistant.feature.memory.xmemory.port.outbound.group.StoredGroup
import com.homeassistant.feature.memory.xmemory.port.outbound.source.SourceRecordContents
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.ClaimWindow
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UnitOfWork
import com.homeassistant.sharedkernel.UserId
import kotlinx.coroutines.runBlocking
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class XMemoryUpdateServiceTest {
    @Test
    fun `nothing is read or written without the assignment services`() = runBlocking<Unit> {
        val fixture = Fixture(embeddingReady = false)
        assertEquals(MemoryUpdateResult.Skipped, fixture.service.execute(20))
        assertEquals(emptyList(), fixture.queueCalls)
        assertEquals(emptyList(), fixture.extractionCalls)
    }

    @Test
    fun `waiting sources are memorized first and their Episodes are assigned in the same update`() = runBlocking<Unit> {
        val fixture = Fixture(claimable = 0, waitingSources = 2)
        val update = assertIs<MemoryUpdateResult.Completed>(fixture.service.execute(20))
        assertEquals(
            listOf(
                SourceMemorizationResult(source(1), SourceMemorizationOutcome.Memorized(1)),
                SourceMemorizationResult(source(2), SourceMemorizationOutcome.Memorized(1)),
            ),
            update.sources,
        )
        assertEquals(listOf("completed:101:1", "completed:102:1"), fixture.queueOutcomes())
        assertEquals("claim:${NOW - 60_000L}:${NOW - 600_000L}:5", fixture.extractionCalls.first())
    }

    @Test
    fun `a failed source is recorded as failed and the next source is still memorized`() = runBlocking<Unit> {
        val fixture = Fixture(claimable = 0, waitingSources = 2, failingSources = setOf(1))
        val update = assertIs<MemoryUpdateResult.Completed>(fixture.service.execute(20))
        assertEquals(
            listOf(
                SourceMemorizationResult(source(1), SourceMemorizationOutcome.Failed("model unavailable")),
                SourceMemorizationResult(source(2), SourceMemorizationOutcome.Memorized(1)),
            ),
            update.sources,
        )
        assertEquals(listOf("failed:claim-1"), fixture.extractionCalls.filterNot { it.startsWith("claim") })
    }

    @Test
    fun `claims use the batch size, retry delay, processing lease and attempt limit`() = runBlocking<Unit> {
        val fixture = Fixture()
        fixture.service.execute(7)
        assertEquals("claim:7:${NOW - 60_000L}:${NOW - 600_000L}:5", fixture.queueCalls.first())
    }

    @Test
    fun `a failed episode is recorded as failed and the next episode is still assigned`() = runBlocking<Unit> {
        val fixture = Fixture(claimable = 2, failingEpisodes = setOf(1))
        fixture.statements = mapOf(2 to listOf("fact"))
        assertIs<MemoryUpdateResult.Completed>(fixture.service.execute(20))
        assertEquals(listOf("failed:1:1", "completed:2:1"), fixture.queueOutcomes())
    }

    @Test
    fun `every waiting episode is assigned in one update, batch after batch`() = runBlocking<Unit> {
        val fixture = Fixture(claimable = 5)
        fixture.service.execute(2)
        assertEquals((1..5).map { "completed:$it:1" }, fixture.queueOutcomes())
    }

    @Test
    fun `an episode that fails is not retried in the same update even after the retry delay passes`() = runBlocking<Unit> {
        val fixture = Fixture(claimable = 2, failingEpisodes = setOf(1), clock = AdvancingClock(stepMillis = 61_000L))
        fixture.service.execute(1)
        assertEquals(listOf("failed:1:1", "completed:2:1"), fixture.queueOutcomes())
    }

    @Test
    fun `every unplaced component is placed in one update and a failing one is tried only once`() = runBlocking<Unit> {
        val fixture = Fixture(claimable = 0, unplaced = 5, failingComponents = setOf(1))
        assertIs<MemoryUpdateResult.Completed>(fixture.service.execute(2))
        assertEquals((2..5).map(::setOf), fixture.groupWrites.map { it.incomingComponentIds })
        assertEquals(1, fixture.failedPlacements)
    }

    @Test
    fun `a failing component leaves the others placed`() = runBlocking<Unit> {
        val fixture = Fixture(claimable = 0, unplaced = 3, failingComponents = setOf(2))
        assertIs<MemoryUpdateResult.Completed>(fixture.service.execute(20))
        assertEquals(listOf(setOf(1), setOf(3)), fixture.groupWrites.map { it.incomingComponentIds })
    }

    @Test
    fun `outdated group vectors stop the update without placing or merging`() = runBlocking<Unit> {
        val fixture = Fixture(claimable = 0, unplaced = 2, waitingSources = 1)
        fixture.snapshot = GroupSnapshot(
            listOf(StoredGroup(Group(4, setOf(9)), 1, VECTOR)),
            mapOf(9 to Embedding(ComponentEmbeddingKey(9, "9", EmbeddingSpace("old", "v1")), VECTOR)),
        )
        val update = assertIs<MemoryUpdateResult.Stopped>(fixture.service.execute(20))
        assertEquals(listOf(SourceMemorizationResult(source(1), SourceMemorizationOutcome.Memorized(1))), update.sources)
        assertTrue(fixture.groupWrites.isEmpty())
    }

    private class Fixture(
        private val embeddingReady: Boolean = true,
        private val claimable: Int = 1,
        private val failingEpisodes: Set<Int> = emptySet(),
        private val unplaced: Int = 0,
        private val failingComponents: Set<Int> = emptySet(),
        private val waitingSources: Int = 0,
        private val failingSources: Set<Int> = emptySet(),
        private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC),
    ) {
        val queueCalls = mutableListOf<String>()
        var failedPlacements = 0
        val extractionCalls = mutableListOf<String>()
        val groupWrites = mutableListOf<GroupChange>()
        var statements = emptyMap<Int, List<String>>()
        var snapshot = GroupSnapshot(emptyList(), emptyMap())
        private val components = mutableListOf<Component>()
        private val pending = (1..claimable).toMutableList()
        private val failedAt = mutableMapOf<Int, Long>()
        private val sources = (1..waitingSources).toMutableList()

        /** Holds every stored record; each reads as "message <id>". */
        private val sourceRecords = object : SourceRecordContents {
            override fun findByIds(ids: Collection<Int>) = ids.sorted().map(::storedRecord)
        }

        private val extractionQueue = object : EpisodeExtractionQueue {
            override fun addNew(records: List<MemorySourceRecord>, now: Long) = error("an update never queues records")

            override fun claimNext(now: Long, window: ClaimWindow): EpisodeExtractionClaim? {
                extractionCalls += "claim:${window.retryBefore}:${window.staleProcessingBefore}:${window.maxAttempts}"
                val id = sources.removeFirstOrNull() ?: return null
                return EpisodeExtractionClaim("claim-$id", UserId("member"), source(id), listOf(id))
            }

            override fun markExtracted(recordIds: List<Int>, now: Long) = Unit

            override fun markFailed(claimId: String, error: String, now: Long): Boolean = extractionCalls.add("failed:$claimId")
        }

        /** Stores each extracted Episode as id 100 + its record id. */
        private val episodes = object : EpisodeRepository {
            override fun findVisibleTo(viewer: Viewer) = error("extraction never searches Episodes")
            override fun save(batch: EpisodeBatch) = batch.proposals.map { proposal ->
                val id = 100 + proposal.evidenceIds.single()
                Episode(id, batch.createdBy.value, proposal.title, proposal.content, AccessControl.HOUSEHOLD, proposal.evidenceIds, NOW)
            }
        }

        private val assignmentQueue = object : ComponentAssignmentQueue {
            override fun addNew(episodeIds: List<Int>, now: Long) {
                pending += episodeIds
            }

            override fun claimReady(limit: Int, now: Long, window: ClaimWindow): List<ComponentAssignmentTask> {
                queueCalls += "claim:$limit:${window.retryBefore}:${window.staleProcessingBefore}:${window.maxAttempts}"
                val retryable = failedAt.filterValues { it <= window.retryBefore }.keys
                val ready = (pending + retryable).sorted().take(limit)
                pending.removeAll(ready)
                ready.forEach(failedAt::remove)
                return ready.map { ComponentAssignmentTask(it, 1, episode(it), HouseholdId("household-1")) }
            }

            override fun markCompleted(taskId: Int, expectedAttempt: Int, now: Long): Boolean =
                queueCalls.add("completed:$taskId:$expectedAttempt")

            override fun markFailed(taskId: Int, expectedAttempt: Int, error: String, now: Long): Boolean {
                failedAt[taskId] = now
                return queueCalls.add("failed:$taskId:$expectedAttempt")
            }
        }

        private val extractEpisodes = ExtractEpisodes(
            object : EpisodeExtractor {
                override suspend fun analyze(document: MemorySource): List<EpisodeProposal> {
                    val id = document.records.single().id
                    if (id in failingSources) error("model unavailable")
                    return listOf(EpisodeProposal("title $id", "$id", listOf(id)))
                }
            },
            episodes,
            assignmentQueue,
            extractionQueue,
            RunAtOnce,
            clock,
        )

        private val texts = object : EmbeddingGenerator {
            override val space = SPACE
            override fun isAvailable() = embeddingReady
            override fun embedDocument(text: String): EmbeddingVector {
                if (text in failingComponents.map(::placementStatement)) {
                    failedPlacements++
                    error("embedding unavailable")
                }
                return VECTOR
            }
            override fun embedQuery(text: String) = VECTOR
        }
        private val componentRepository = object : ComponentRepository {
            override fun findCovering(access: AccessControl, household: HouseholdId) = components.filter { it.access.covers(access) }
            override fun findVisibleTo(viewer: Viewer) =
                components.filter { it.isVisibleTo(viewer.userId, ownerHousehold = setOf(viewer.userId)) }
            override fun findUngroupedAfter(afterId: Int, limit: Int) = error("assignment never places Components")
            override fun save(extraction: EpisodeComponents) = extraction.statements.map {
                Component(components.size + 1, it, extraction.episodeId, AccessControl.HOUSEHOLD, HouseholdId("household-1")).also(components::add)
            }
        }
        private val assignEpisode = AssignEpisodeToComponents(
            componentRepository,
            PrepareEpisodeEmbedding(texts, EpisodeCache()),
            PrepareComponentEmbedding(texts, ComponentCache()),
            ComponentExtractor { episode, _ ->
                if (episode.id in failingEpisodes) error("model unavailable")
                statements[episode.id].orEmpty()
            },
        )

        private val unplacedComponents = object : ComponentRepository {
            override fun findCovering(access: AccessControl, household: HouseholdId) = (1..unplaced).map(::unplacedComponent)
            override fun findVisibleTo(viewer: Viewer) = (1..unplaced).map(::unplacedComponent)
            override fun findUngroupedAfter(afterId: Int, limit: Int) =
                (afterId + 1..unplaced).take(limit).map(::unplacedComponent)
            override fun save(extraction: EpisodeComponents) = error("organization never saves Components")
        }
        private val groups = object : GroupRepository {
            override fun findVisibleTo(viewer: Viewer) = error("organization never searches Groups")
            override fun findSnapshot(household: HouseholdId) = snapshot
            override fun findGroupedHouseholds() = listOf(HouseholdId("household-1"))
            override fun save(change: GroupChange): List<Group> {
                groupWrites += change
                return change.resultingGroups.map { Group(groupWrites.size, it.componentIds) }
            }
        }
        private val settings = GroupPolicySettings()

        val service = XMemoryUpdateService(
            extractWaitingSources = ExtractWaitingSources(sourceRecords, extractionQueue, extractEpisodes, clock),
            assignWaitingEpisodes = AssignWaitingEpisodes(sourceRecords, assignmentQueue, assignEpisode, clock),
            placeUnplacedComponents = PlaceUnplacedComponents(
                unplacedComponents,
                OrganizeComponentIntoGroups(
                    groups,
                    PrepareComponentEmbedding(texts, ComponentCache()),
                    GroupOrganizationPlanner(GroupPlacementPolicy(settings), GroupSplitPolicy(settings)),
                ),
            ),
            mergeSmallGroups = MergeSmallGroups(groups, GroupMergePolicy(settings)),
            clock = clock,
        )

        /** The completed and failed queue tasks, in the order they were recorded. */
        fun queueOutcomes() = queueCalls.filter { it.startsWith("completed") || it.startsWith("failed") }

        private fun unplacedComponent(id: Int) = Component(id, placementStatement(id), id, AccessControl.HOUSEHOLD, HouseholdId("household-1"))
        private fun placementStatement(id: Int) = "placement $id"
        private fun episode(id: Int) = Episode(id, "member", "title $id", "$id", AccessControl.HOUSEHOLD, listOf(id), NOW)
        private fun storedRecord(id: Int) =
            MemorySourceRecord(id, "message $id", AccessControl.HOUSEHOLD, HouseholdId("household-1"), source(id), UserId("member"), 0)
    }

    /** A clock that moves [stepMillis] forward on every read, like a long round of model calls. */
    private class AdvancingClock(private val stepMillis: Long) : Clock() {
        private var millis = NOW
        override fun getZone(): ZoneOffset = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = Instant.ofEpochMilli(millis).also { millis += stepMillis }
    }

    private class EpisodeCache : EpisodeEmbeddingRepository {
        private val cache = mutableMapOf<EpisodeEmbeddingKey, Embedding<EpisodeEmbeddingKey>>()
        override fun findAll(keys: Collection<EpisodeEmbeddingKey>) = keys.mapNotNull { cache[it] }
        override fun save(embedding: Embedding<EpisodeEmbeddingKey>) = cache.getOrPut(embedding.key) { embedding }
    }

    private class ComponentCache : ComponentEmbeddingRepository {
        private val cache = mutableMapOf<ComponentEmbeddingKey, Embedding<ComponentEmbeddingKey>>()
        override fun findAll(keys: Collection<ComponentEmbeddingKey>) = keys.mapNotNull { cache[it] }
        override fun save(embedding: Embedding<ComponentEmbeddingKey>) = cache.getOrPut(embedding.key) { embedding }
    }

    private companion object {
        fun source(id: Int) = MemorySourceDescriptor("test", "source $id")
        const val NOW = 1_000_000L
        val SPACE = EmbeddingSpace("test", "v1")
        val VECTOR = EmbeddingVector.normalized(listOf(1.0, 0.0))
    }
}

/** Runs each unit of work as it comes; the fakes have no transaction to join. */
private object RunAtOnce : UnitOfWork {
    override fun <T> execute(work: () -> T): T = work()
}
