package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.component.Component
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.v1.jdbc.selectAll
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ComponentRepositoryTest {
    private val sources = TestSourceRecords()

    private val ab = AccessControl.restricted(listOf(UserId("a"), UserId("b")))

    @Test
    fun `an extraction stores its statements with the source episode's access across restarts`() = withDatabase { db, path ->
        val episode = createEpisode(db, "a", ab)
        val saved = ComponentRepositoryImpl(db).save(EpisodeComponents(episode, listOf("first fact", "second fact")))

        val expected = listOf(Component(saved[0].id, "first fact", episode, ab, HouseholdId("household-1")), Component(saved[1].id, "second fact", episode, ab, HouseholdId("household-1")))
        assertEquals(expected, saved)
        assertEquals(expected, ComponentRepositoryImpl(DatabaseFactory.init(path)).findVisibleTo(outsiderViewer(UserId("a"))))
    }

    @Test
    fun `access conditions select the Components the domain access rules select`() = withDatabase { db, _ ->
        val repository = ComponentRepositoryImpl(db)
        val creatorHousehold = setOf(CREATOR, UserId("b"))
        val accesses = listOf(AccessControl.HOUSEHOLD, ab, AccessControl.restricted(listOf(UserId("a"))))
        val stored = accesses.mapIndexed { index, access ->
            repository.save(EpisodeComponents(createEpisode(db, "e$index", access), listOf("fact $index"))).single()
        }

        listOf(CREATOR, UserId("a"), UserId("b"), UserId("c")).forEach { user ->
            assertEquals(stored.filter { it.isVisibleTo(user, creatorHousehold) }, repository.findVisibleTo(if (user in creatorHousehold) householdMemberViewer(user) else outsiderViewer(user)))
        }
        accesses.forEach { access ->
            assertEquals(stored.filter { it.access.covers(access) }, repository.findCovering(access, TEST_HOUSEHOLD))
        }
    }

    @Test
    fun `unplaced Components are paged in id order after the last id read`() = withDatabase { db, _ ->
        val repository = ComponentRepositoryImpl(db)
        val stored = repository.save(EpisodeComponents(createEpisode(db, "a"), listOf("first", "second", "third")))

        val firstPage = repository.findUngroupedAfter(0, 2)
        assertEquals(stored.take(2), firstPage)
        assertEquals(stored.drop(2), repository.findUngroupedAfter(firstPage.last().id, 2))
        assertTrue(repository.findUngroupedAfter(stored.last().id, 2).isEmpty())
    }

    @Test
    fun `an episode without long-term knowledge is still marked extracted`() = withDatabase { db, _ ->
        val episode = createEpisode(db, "a")

        assertTrue(ComponentRepositoryImpl(db).save(EpisodeComponents(episode, emptyList())).isEmpty())
        assertEquals(1L, db.write { ComponentExtractionTable.selectAll().count() })
    }

    @Test
    fun `a second extraction or a missing episode rolls the write back`() = withDatabase { db, _ ->
        val episode = createEpisode(db, "a")
        val repository = ComponentRepositoryImpl(db)
        repository.save(EpisodeComponents(episode, listOf("fact")))

        assertFails { repository.save(EpisodeComponents(episode, listOf("again"))) }
        assertFailsWith<IllegalArgumentException> { repository.save(EpisodeComponents(999, listOf("orphan"))) }
        assertEquals(listOf("fact"), repository.findCovering(AccessControl.HOUSEHOLD, TEST_HOUSEHOLD).map { it.statement })
        assertEquals(1L, db.write { ComponentTable.selectAll().count() })
    }

    private fun createEpisode(db: SqliteDatabases, name: String, access: AccessControl = AccessControl.HOUSEHOLD): Int {
        val record = sources.store("source-$name", SUBMITTER, access, source = MemorySourceDescriptor("test", name))
        return EpisodeRepositoryImpl(db).save(EpisodeBatch(
            CREATOR,
            listOf(EpisodeProposal("title", "fact-$name", listOf(record.id))),
            sources.memoryRecordsOf(listOf(record.id)),
        )).single().id
    }

    private fun withDatabase(block: (SqliteDatabases, String) -> Unit) {
        val path = Files.createTempFile("component-store", ".db")
        try {
            val db = DatabaseFactory.init(path.toString())
            block(db, path.toString())
        } finally {
            Files.deleteIfExists(path)
        }
    }
}

private val SUBMITTER = UserId("submitter")
private val CREATOR = UserId("creator")
