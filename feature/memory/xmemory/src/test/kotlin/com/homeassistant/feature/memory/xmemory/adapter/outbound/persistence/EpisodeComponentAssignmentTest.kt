package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.collaborator.component.AssignEpisodeToComponents
import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareComponentEmbedding
import com.homeassistant.feature.memory.xmemory.collaborator.embedding.PrepareEpisodeEmbedding
import com.homeassistant.feature.memory.xmemory.collaborator.group.OrganizeComponentIntoGroups
import com.homeassistant.feature.memory.xmemory.domain.component.Component
import com.homeassistant.feature.memory.xmemory.domain.embedding.EmbeddingVector
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.domain.group.*
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentExtractor
import com.homeassistant.feature.memory.xmemory.port.outbound.component.PendingEpisode
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.EmbeddingSpace
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.ClaimWindow
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll
import java.nio.file.Files
import kotlin.test.*

class EpisodeComponentAssignmentTest {
    private val sources = TestSourceRecords()

    private val space = EmbeddingSpace("test", "passage:v1")
    private val east = EmbeddingVector.normalized(listOf(1.0, 0.0))
    private val north = EmbeddingVector.normalized(listOf(0.0, 1.0))
    private val nearEast = EmbeddingVector.normalized(listOf(1.0, 0.2))
    private val user = UserId("owner")
    private val access = AccessControl.restricted(listOf(user))

    @Test
    fun `extracted components are stored and grouped, and an extracted episode is never processed again`() = withDatabase { db, path ->
        val (boiler, rent) = seedEpisodes(db, "first", "보일러 점검 예약", "월세 이체일은 25일")
        val vectors = mutableMapOf(
            "보일러 점검 예약" to east, "보일러는 매년 가을에 점검한다" to east,
            "월세 이체일은 25일" to north, "월세 이체일은 25일이다" to north,
        )
        val extractor = FakeExtractor(mapOf(
            "보일러 점검 예약" to listOf("보일러는 매년 가을에 점검한다"),
            "월세 이체일은 25일" to listOf("월세 이체일은 25일이다"),
        ))
        val first = assignmentRound(db, vectors, extractor)

        assertEquals(listOf(
            Component(1, "보일러는 매년 가을에 점검한다", boiler, access, HouseholdId("household-1")),
            Component(2, "월세 이체일은 25일이다", rent, access, HouseholdId("household-1")),
        ), ComponentRepositoryImpl(db).findCovering(access, TEST_HOUSEHOLD))
        assertEquals(listOf(listOf(1), listOf(2)), first)
        assertEquals(setOf(1, 2), GroupRepositoryImpl(db).findSnapshot(TEST_HOUSEHOLD).groups.flatMap { it.group.componentIds }.toSet())

        seedEpisodes(db, "second", "보일러 수리비 12만 원")
        vectors["보일러 수리비 12만 원"] = nearEast
        val result = assignmentRound(db, vectors, extractor)

        assertEquals(listOf(emptyList()), result)
        assertEquals("보일러는 매년 가을에 점검한다", extractor.known.last().first())
        assertEquals(listOf("보일러 수리비 12만 원"), extractor.messages.last())

        val restarted = DatabaseFactory.init(path)
        assertTrue(assignmentRound(restarted, vectors, extractor).isEmpty())
    }

    //TODO: restore

//    @Test
//    fun `a failed write records the attempt and the retry extracts the episode once`() = withDatabase { db, _ ->
//        val (episode) = seedEpisodes(db, "first", "화분 물주기")
//        val vectors = mapOf("화분 물주기" to east, "화분은 주 1회 물을 준다" to east)
//        val extractor = FakeExtractor(mapOf("화분 물주기" to listOf("화분은 주 1회 물을 준다")))
//        val failing = service(
//            db,
//            vectors,
//            extractor,
//            store = object : ComponentWriter, ComponentReader by ComponentRepository(db) {
//                override fun writeComponents(episodeId: Int, statements: List<String>): List<Int> = error("disk full")
//            }
//        )
//        assertIs<EpisodeAssignmentOutcome.Failed>(failing.execute(10).episodes.single().outcome)
//        assertEquals(QueueRow("FAILED", 1, "disk full"), queueRow(db, episode))
//
//        service(db, vectors, extractor).execute(10)
//        assertEquals(1, ComponentRepository(db).all().size)
//        assertEquals(QueueRow("COMPLETED", 2, null), queueRow(db, episode))
//    }

    private class FakeExtractor(private val statements: Map<String, List<String>>) : ComponentExtractor {
        val known = mutableListOf<List<String>>()
        val messages = mutableListOf<List<String>>()

        override fun extract(episode: PendingEpisode, known: List<String>): List<String> {
            this.known.add(known)
            messages.add(episode.messages)
            return statements[episode.content].orEmpty()
        }
    }

    private fun seedEpisodes(db: SqliteDatabases, key: String, vararg contents: String): List<Int> {
        val record = sources.store(contents.joinToString(), SUBMITTER, access, source = MemorySourceDescriptor("test", key))
        val episodeIds = EpisodeRepositoryImpl(db).save(EpisodeBatch(user, contents.map { content ->
            EpisodeProposal("title", content, listOf(record.id))
        }, sources.memoryRecordsOf(listOf(record.id)))).map { it.id }
        ComponentAssignmentQueueRepository(db).addNew(episodeIds, now = 0)
        return episodeIds
    }

    /** Assigns every claimable episode, completing its queue task, then places the new Components in Groups. */
    private fun assignmentRound(
        db: SqliteDatabases,
        vectors: Map<String, EmbeddingVector>,
        extractor: ComponentExtractor,
    ): List<List<Int>> {
        val groups = GroupRepositoryImpl(db)
        val store = ComponentRepositoryImpl(db)
        val texts = object : EmbeddingGenerator {
            override val space = this@EpisodeComponentAssignmentTest.space
            override fun isAvailable() = true
            override fun embedDocument(text: String) = vectors.getValue(text)
            override fun embedQuery(text: String) = vectors.getValue(text)
        }
        val episodeEmbeddings = PrepareEpisodeEmbedding(texts, EpisodeEmbeddingRepositoryImpl(db))
        val componentEmbeddings = PrepareComponentEmbedding(texts, ComponentEmbeddingRepositoryImpl(db))
        val settings = GroupPolicySettings()
        val assign = AssignEpisodeToComponents(store, episodeEmbeddings, componentEmbeddings, extractor)
        val queue = ComponentAssignmentQueueRepository(db)
        val assigned = queue.claimReady(10, NOW, ClaimWindow(NOW, NOW - 1, 5)).map { task ->
            val messages = sources.memoryRecordsOf(task.episode.evidenceRefs).map { it.content }
            val episode = with(task.episode) { PendingEpisode(id, title, content, access, task.household, messages) }
            assign.assign(episode).also { queue.markCompleted(task.taskId, task.attempt, NOW) }
        }
        val organizer = OrganizeComponentIntoGroups(
            groups, componentEmbeddings,
            GroupOrganizationPlanner(GroupPlacementPolicy(settings), GroupSplitPolicy(settings))
        )
        store.findUngroupedAfter(0, 10).forEach(organizer::organize)
        return assigned
    }

    private data class QueueRow(val status: String, val attempts: Int, val lastError: String?)

    private fun queueRow(db: SqliteDatabases, episodeId: Int): QueueRow? = db.write {
        ComponentAssignmentQueueTable.selectAll().where { ComponentAssignmentQueueTable.episodeId eq episodeId }.singleOrNull()?.let {
            QueueRow(it[ComponentAssignmentQueueTable.status], it[ComponentAssignmentQueueTable.attempts], it[ComponentAssignmentQueueTable.lastError])
        }
    }

    private companion object {
        const val NOW = 1_000_000L
    }

    private fun withDatabase(block: (SqliteDatabases, String) -> Unit) {
        val path = Files.createTempFile("episode-component-assignment", ".db")
        try { block(DatabaseFactory.init(path.toString()), path.toString()) }
        finally { Files.deleteIfExists(path) }
    }
}

private val SUBMITTER = UserId("submitter")
