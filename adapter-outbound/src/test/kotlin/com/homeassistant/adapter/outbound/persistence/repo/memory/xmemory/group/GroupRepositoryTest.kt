package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.group

import com.homeassistant.domain.household.HouseholdId
import kotlin.test.assertFailsWith
import com.homeassistant.adapter.outbound.persistence.repo.TEST_HOUSEHOLD
import com.homeassistant.adapter.outbound.persistence.db.SqliteDatabases
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.embedding.ComponentEmbeddingRepositoryImpl
import com.homeassistant.domain.embedding.EmbeddingGeometry
import com.homeassistant.feature.memory.xmemory.port.outbound.embedding.ComponentEmbeddingKey
import com.homeassistant.domain.embedding.EmbeddingVector
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.adapter.outbound.persistence.db.DatabaseFactory
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.component.ComponentRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode.EpisodeRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.source.SourceRecordRepositoryImpl
import com.homeassistant.feature.memory.xmemory.usecase.group.ComponentOrganizationOutcome
import com.homeassistant.feature.memory.xmemory.usecase.group.GroupMergeOutcome
import com.homeassistant.application.port.outbound.embedding.Embedding
import com.homeassistant.application.port.outbound.embedding.EmbeddingGenerator
import com.homeassistant.application.port.outbound.embedding.EmbeddingSpace
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupChange
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupRebuildRequired
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupTarget
import com.homeassistant.feature.memory.xmemory.port.outbound.group.GroupChangeConflict
import com.homeassistant.feature.memory.xmemory.port.outbound.group.ResultingGroup
import com.homeassistant.feature.memory.xmemory.usecase.group.MergeSmallGroups
import com.homeassistant.feature.memory.xmemory.usecase.group.OrganizeComponentIntoGroups
import com.homeassistant.feature.memory.xmemory.usecase.embedding.PrepareComponentEmbedding
import com.homeassistant.domain.memory.xmemory.group.*
import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.access.AccessControl
import com.homeassistant.domain.memory.xmemory.episode.EpisodeProposal
import com.homeassistant.domain.source.SourceDescriptor
import com.homeassistant.domain.source.SourceRecordDraft
import org.jetbrains.exposed.sql.*
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.*

class GroupRepositoryTest {
    private val space = EmbeddingSpace("test", "passage:v1")
    private val vector = EmbeddingVector.normalized(listOf(1.0, 0.0))

    @Test
    fun `create attach split restart and repeat preserve all component state`() = withDatabase { db, path ->
        val sources = SourceRecordRepositoryImpl(db)
        val episodes = EpisodeRepositoryImpl(db)
        val source = SourceDescriptor("test", "private")
        val user = UserId("owner")
        val record = assertIs<SourceRecordSaveResult.Saved>(sources.save(source, listOf(SourceRecordDraft("test", "original")), SUBMITTER, TEST_HOUSEHOLD, AccessControl.restricted(listOf(user))))
            .newRecords.single()
        val committed = episodes.save(EpisodeBatch(user, (1..5).map { EpisodeProposal("title", "fact $it", listOf(record.id)) },
            listOf(record.id)))
        val components = ComponentRepositoryImpl(db)
        val ids = committed.map { components.save(EpisodeComponents(it.id, listOf("knowledge of ${it.content}"))).single().id }.toSet()
        val beforeComponents = components.findVisibleTo(user)
        val beforeEpisodes = episodes.findVisibleTo(user)
        val first = organizePending(db, 2, limit = 3)
        assertEquals(3, first.size)
        assertTrue(first.all { it is ComponentOrganizationOutcome.Organized })
        assertTrue(first.any { (it as ComponentOrganizationOutcome.Organized).split is GroupSplit.Divided })
        val restarted = DatabaseFactory.init(path)
        val remaining = organizePending(restarted, 2, limit = 10)
        assertEquals(2, remaining.size)
        assertTrue(remaining.all { it is ComponentOrganizationOutcome.Organized })
        assertTrue(organizePending(restarted, 2, limit = 10).isEmpty())
        val snapshot = GroupRepositoryImpl(restarted).findSnapshot(TEST_HOUSEHOLD)
        assertEquals(ids, snapshot.groups.flatMap { it.group.componentIds }.toSet())
        assertEquals(ids.size, snapshot.groups.sumOf { it.group.componentIds.size })
        assertTrue(snapshot.groups.all { it.group.componentIds.size <= 2 })
        assertEquals(beforeComponents, components.findVisibleTo(user))
        assertEquals(beforeEpisodes, episodes.findVisibleTo(user))
        val resubmitted = assertIs<SourceRecordSaveResult.Saved>(sources.save(source, listOf(SourceRecordDraft("test", "original")), SUBMITTER, TEST_HOUSEHOLD, AccessControl.restricted(listOf(user))))
        assertEquals(1, resubmitted.alreadyStoredRecords.size)
    }

    @Test fun `stale revision and already assigned incoming reject`() = withDatabase { db, _ ->
        val embeddings = seed(db, 2)
        val repository = GroupRepositoryImpl(db)
        val id = repository.save(change(incoming = setOf(1), parts = listOf(setOf(1)), embeddings = embeddings)).single().id
        val stale = change(mapOf(id to 9), setOf(2), listOf(setOf(1, 2)), embeddings, id)
        assertFailsWith<GroupChangeConflict> { repository.save(stale) }
        assertFailsWith<GroupChangeConflict> { repository.save(change(incoming = setOf(1), parts = listOf(setOf(1)), embeddings = embeddings)) }
        repository.save(stale.copy(expectedGroups = mapOf(id to 1)))
    }

    @Test fun `merge storage contract replaces multiple groups atomically, preserves retained id and rejects a replay`() = withDatabase { db, _ ->
        val embeddings = seed(db, 2)
        val repository = GroupRepositoryImpl(db)
        val first = repository.save(change(incoming = setOf(1), parts = listOf(setOf(1)), embeddings = embeddings)).single().id
        val second = repository.save(change(incoming = setOf(2), parts = listOf(setOf(2)), embeddings = embeddings)).single().id
        val merge = change(mapOf(first to 1, second to 1), emptySet(), listOf(setOf(1, 2)), embeddings, first)
        assertEquals(listOf(first), repository.save(merge).map { it.id })
        val group = repository.findSnapshot(TEST_HOUSEHOLD).groups.single()
        assertEquals(Group(first, setOf(1, 2)), group.group)
        assertEquals(2L, group.revision)
        assertFailsWith<GroupChangeConflict> { repository.save(merge) }
    }

    @Test fun `a single-component group merges into its neighbor and is deleted`() = withDatabase { db, _ ->
        val embeddings = seed(db, 3)
        val repository = GroupRepositoryImpl(db)
        val pair = repository.save(change(incoming = setOf(1, 2), parts = listOf(setOf(1, 2)), embeddings = embeddings)).single().id
        val single = repository.save(change(incoming = setOf(3), parts = listOf(setOf(3)), embeddings = embeddings)).single().id

        val outcomes = MergeSmallGroups(repository, GroupMergePolicy(GroupPolicySettings())).execute()

        assertEquals(listOf(GroupMergeOutcome.Merged(pair, single)), outcomes)
        assertEquals(listOf(Group(pair, setOf(1, 2, 3))), repository.findSnapshot(TEST_HOUSEHOLD).groups.map { it.group })
    }

    @Test fun `groups stay within a household and merging never crosses households`() = withDatabase { db, _ ->
        val ours = seed(db, 2)
        val theirs = seed(db, 2, key = "neighbor", household = NEIGHBORS)
        val repository = GroupRepositoryImpl(db)
        val ourGroup = repository.save(change(incoming = setOf(1, 2), parts = listOf(setOf(1, 2)), embeddings = ours)).single().id
        val theirGroup = repository.save(change(incoming = setOf(3), parts = listOf(setOf(3)), embeddings = theirs, household = NEIGHBORS)).single().id

        assertFailsWith<IllegalArgumentException> {
            repository.save(change(incoming = setOf(4), parts = listOf(setOf(4)), embeddings = theirs))
        }
        assertFailsWith<GroupChangeConflict> {
            repository.save(change(expected = mapOf(theirGroup to 1L), incoming = setOf(4), parts = listOf(setOf(3, 4)), embeddings = theirs, retain = theirGroup))
        }
        assertEquals(listOf(TEST_HOUSEHOLD, NEIGHBORS).sortedBy { it.value }, repository.findGroupedHouseholds())
        assertEquals(listOf(Group(ourGroup, setOf(1, 2))), repository.findSnapshot(TEST_HOUSEHOLD).groups.map { it.group })
        assertEquals(emptyList(), MergeSmallGroups(repository, GroupMergePolicy(GroupPolicySettings())).execute())
        assertEquals(listOf(Group(theirGroup, setOf(3))), repository.findSnapshot(NEIGHBORS).groups.map { it.group })
    }

    @Test fun `missing stolen omitted components and incorrect centroid roll back groups`() = withDatabase { db, _ ->
        val embeddings = seed(db, 3)
        val repository = GroupRepositoryImpl(db)
        val id = repository.save(change(incoming = setOf(1), parts = listOf(setOf(1)), embeddings = embeddings)).single().id
        val invalid = listOf(
            change(mapOf(id to 1), setOf(2), listOf(setOf(2)), embeddings, id),
            change(incoming = setOf(2), parts = listOf(setOf(1, 2)), embeddings = embeddings),
            change(incoming = setOf(2), parts = listOf(setOf(2, 3)), embeddings = embeddings),
            change(incoming = setOf(2), parts = listOf(setOf(2)), embeddings = embeddings).let {
                it.copy(resultingGroups = it.resultingGroups.map { result -> result.copy(centroid = EmbeddingVector.normalized(listOf(0.0, 1.0))) })
            },
            change(incoming = setOf(999), parts = listOf(setOf(999)), embeddings =
                mapOf(999 to Embedding(ComponentEmbeddingKey(999, "1", space), vector))),
        )
        invalid.forEach { assertFailsWith<IllegalArgumentException> { repository.save(it) } }
        assertEquals(setOf(1), repository.findSnapshot(TEST_HOUSEHOLD).groups.single().group.componentIds)
    }

    @Test fun `failure during membership replacement rolls back revision and centroid`() = withDatabase { db, _ ->
        val embeddings = seed(db, 2)
        val repository = GroupRepositoryImpl(db)
        val id = repository.save(change(incoming = setOf(1), parts = listOf(setOf(1)), embeddings = embeddings)).single().id
        val before = repository.findSnapshot(TEST_HOUSEHOLD)
        db.write { exec("CREATE TRIGGER fail_group BEFORE INSERT ON component_group_memberships BEGIN SELECT RAISE(ABORT, 'forced'); END") }
        val attach = change(mapOf(id to 1), setOf(2), listOf(setOf(1, 2)), embeddings, id)
        assertFails { repository.save(attach) }
        assertEquals(before, repository.findSnapshot(TEST_HOUSEHOLD))
        db.write { exec("DROP TRIGGER fail_group") }
        repository.save(attach)
    }

    @Test fun `visible groups hold only the members the user can read and leave out groups without one`() = withDatabase { db, _ ->
        val embeddings = seed(db, 1, AccessControl.HOUSEHOLD, "public") +
            seed(db, 1, AccessControl.restricted(listOf(UserId("a"))), "a") +
            seed(db, 1, AccessControl.restricted(listOf(UserId("b"))), "b")
        val repository = GroupRepositoryImpl(db)
        repository.save(change(incoming = setOf(1, 2), parts = listOf(setOf(1, 2)), embeddings = embeddings))
        repository.save(change(incoming = setOf(3), parts = listOf(setOf(3)), embeddings = embeddings))
        val stored = repository.findSnapshot(TEST_HOUSEHOLD).groups
        val components = ComponentRepositoryImpl(db)

        listOf("a", "b", "c").map(::UserId).forEach { user ->
            val readable = components.findVisibleTo(user).map { it.id }.toSet()
            val expected = stored.mapNotNull { group ->
                val visible = group.group.componentIds.filter { it in readable }.toSet()
                if (visible.isEmpty()) null else group.copy(group = Group(group.group.id, visible))
            }
            assertEquals(expected, repository.findVisibleTo(user))
        }
    }

    @Test fun `concurrent assignment of one component has one winner and one conflict`() = withDatabase { db, _ ->
        val embeddings = seed(db, 1)
        val repository = GroupRepositoryImpl(db)
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val futures = (1..2).map { attempt -> pool.submit<Result<List<Group>>> {
                start.await()
                runCatching { repository.save(change(incoming = setOf(1), parts = listOf(setOf(1)), embeddings = embeddings)) }
            } }
            start.countDown()
            val results = futures.map { it.get(20, TimeUnit.SECONDS) }
            assertEquals(1, results.count { it.isSuccess })
            assertEquals(1, results.count { it.exceptionOrNull() is GroupChangeConflict })
            assertEquals(1, repository.findSnapshot(TEST_HOUSEHOLD).groups.size)
        } finally { pool.shutdownNow() }
    }

    @Test fun `embedding cache survives restart and group model mixing requires rebuild`() = withDatabase { db, path ->
        val embeddings = seed(db, 2)
        val repository = GroupRepositoryImpl(db)
        repository.save(change(incoming = setOf(1), parts = listOf(setOf(1)), embeddings = embeddings))
        val restarted = ComponentEmbeddingRepositoryImpl(DatabaseFactory.init(path))
        assertEquals(embeddings.getValue(1), restarted.find(embeddings.getValue(1).key))
        // The first vector for a cache key wins even if another embedding request returns different coordinates.
        assertEquals(embeddings.getValue(1), restarted.save(embeddings.getValue(1).copy(vector = EmbeddingVector.normalized(listOf(0.0, 1.0)))))
        val replacement = restarted.save(embeddings.getValue(2).let { it.copy(key = it.key.copy(space = EmbeddingSpace(
            "new",
            "v1"
        )
        )) })
        assertFailsWith<GroupRebuildRequired> {
            repository.save(change(incoming = setOf(2), parts = listOf(setOf(2)), embeddings = mapOf(2 to replacement)))
        }
        assertEquals(1, repository.findSnapshot(TEST_HOUSEHOLD).groups.size)
    }

    @Test fun `group vectors of another dimension require rebuild`() = withDatabase { db, _ ->
        val embeddings = seed(db, 2)
        val repository = GroupRepositoryImpl(db)
        repository.save(change(incoming = setOf(1), parts = listOf(setOf(1)), embeddings = embeddings))
        db.write { exec("DELETE FROM component_embeddings WHERE component_id = 2") }
        val longer = ComponentEmbeddingRepositoryImpl(db)
            .save(embeddings.getValue(2).copy(vector = EmbeddingVector.normalized(listOf(1.0, 0.0, 0.0))))

        assertFailsWith<GroupRebuildRequired> {
            repository.save(change(incoming = setOf(2), parts = listOf(setOf(2)), embeddings = mapOf(2 to longer)))
        }
        assertEquals(1, repository.findSnapshot(TEST_HOUSEHOLD).groups.size)
    }

    @Test fun `another household's Groups of another model do not block this household`() = withDatabase { db, _ ->
        val repository = GroupRepositoryImpl(db)
        val store = ComponentEmbeddingRepositoryImpl(db)
        val theirs = seed(db, 1, key = "neighbor", household = NEIGHBORS).mapValues { (_, embedding) ->
            store.save(embedding.copy(key = embedding.key.copy(space = EmbeddingSpace("new", "v1"))))
        }
        repository.save(change(incoming = theirs.keys, parts = listOf(theirs.keys), embeddings = theirs, household = NEIGHBORS))
        val ours = seed(db, 1)

        repository.save(change(incoming = ours.keys, parts = listOf(ours.keys), embeddings = ours))

        assertEquals(1, repository.findSnapshot(TEST_HOUSEHOLD).groups.size)
    }

    private fun seed(
        db: SqliteDatabases,
        count: Int,
        access: AccessControl = AccessControl.restricted(listOf(UserId("owner"))),
        key: String = "seed",
        household: HouseholdId = TEST_HOUSEHOLD,
    ): Map<Int, Embedding<ComponentEmbeddingKey>> {
        val user = UserId("owner")
        val record = assertIs<SourceRecordSaveResult.Saved>(SourceRecordRepositoryImpl(db).save(SourceDescriptor("test", key), listOf(SourceRecordDraft(key, key)), SUBMITTER,
            household, access)).newRecords.single()
        val episodes = EpisodeRepositoryImpl(db).save(EpisodeBatch(user, (1..count).map { EpisodeProposal("title", "fact $it", listOf(record.id)) },
            listOf(record.id)))
        val components = ComponentRepositoryImpl(db)
        val store = ComponentEmbeddingRepositoryImpl(db)
        return episodes.associate { episode ->
            val statement = "knowledge of ${episode.content}"
            val id = components.save(EpisodeComponents(episode.id, listOf(statement))).single().id
            id to store.save(Embedding(ComponentEmbeddingKey.of(id, statement, space), vector))
        }
    }

    private fun change(
        expected: Map<Int, Long> = emptyMap(),
        incoming: Set<Int>,
        parts: List<Set<Int>>,
        embeddings: Map<Int, Embedding<ComponentEmbeddingKey>>,
        retain: Int? = null,
        household: HouseholdId = TEST_HOUSEHOLD,
    ): GroupChange = GroupChange(household, expected, incoming, parts.mapIndexed { index, ids ->
        ResultingGroup(
            if (index == 0 && retain != null) GroupTarget.Existing(retain) else GroupTarget.Created,
            ids, EmbeddingGeometry.centroid(ids.sorted().map { embeddings.getValue(it).vector })
        )
    }, embeddings.filterKeys { it in parts.flatten() })

    /** Places up to [limit] unplaced Components one by one, as the assignment worker does. */
    private fun organizePending(db: SqliteDatabases, maxComponents: Int, limit: Int): List<ComponentOrganizationOutcome> {
        val repository = GroupRepositoryImpl(db)
        val generator = object : EmbeddingGenerator {
            override val space = this@GroupRepositoryTest.space
            override fun isAvailable() = true
            override fun embedDocument(text: String) = vector
            override fun embedQuery(text: String) = vector
        }
        val settings = GroupPolicySettings(maxComponents = maxComponents)
        val organizer = OrganizeComponentIntoGroups(
            repository,
            PrepareComponentEmbedding(generator, ComponentEmbeddingRepositoryImpl(db)),
            GroupOrganizationPlanner(GroupPlacementPolicy(settings), GroupSplitPolicy(settings))
        )
        return ComponentRepositoryImpl(db).findUngroupedAfter(0, limit).map(organizer::organize)
    }

    private fun withDatabase(block: (SqliteDatabases, String) -> Unit) {
        val path = Files.createTempFile("group-store", ".db")
        try { block(DatabaseFactory.init(path.toString()), path.toString()) }
        finally { Files.deleteIfExists(path) }
    }
}

private val SUBMITTER = UserId("submitter")

private val NEIGHBORS = HouseholdId("household-2")
