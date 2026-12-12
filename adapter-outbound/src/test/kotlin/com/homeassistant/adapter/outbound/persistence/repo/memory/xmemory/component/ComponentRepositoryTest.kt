package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.component

import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.ComponentExtractionTable
import com.homeassistant.adapter.outbound.persistence.db.tables.memory.xmemory.ComponentTable
import com.homeassistant.adapter.outbound.persistence.repo.TEST_HOUSEHOLD
import com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode.EpisodeRepositoryImpl
import com.homeassistant.adapter.outbound.persistence.repo.memoryRecordsOf
import com.homeassistant.adapter.outbound.persistence.repo.memoryViewerOf
import com.homeassistant.feature.identity.adapter.outbound.persistence.HouseholdRepositoryImpl
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.memory.xmemory.domain.component.Component
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.sourceimport.adapter.outbound.persistence.SourceRecordRepositoryImpl
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.sql.selectAll
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ComponentRepositoryTest {
    private val ab = AccessControl.restricted(listOf(UserId("a"), UserId("b")))

    @Test
    fun `an extraction stores its statements with the source episode's access across restarts`() = withDatabase { db, path ->
        val episode = createEpisode(db, "a", ab)
        val saved = ComponentRepositoryImpl(db).save(EpisodeComponents(episode, listOf("first fact", "second fact")))

        val expected = listOf(Component(saved[0].id, "first fact", episode, ab, HouseholdId("household-1")), Component(saved[1].id, "second fact", episode, ab, HouseholdId("household-1")))
        assertEquals(expected, saved)
        assertEquals(expected, ComponentRepositoryImpl(DatabaseFactory.init(path)).findVisibleTo(db.memoryViewerOf(UserId("a"))))
    }

    @Test
    fun `access conditions select the Components the domain access rules select`() = withDatabase { db, _ ->
        val repository = ComponentRepositoryImpl(db)
        val household = HouseholdId("household-1")
        listOf(CREATOR, UserId("b")).forEach { HouseholdRepositoryImpl(db).save(HouseholdMembership(household, it, 0, HouseholdRole.MEMBER)) }
        val creatorHousehold = setOf(CREATOR, UserId("b"))
        val accesses = listOf(AccessControl.HOUSEHOLD, ab, AccessControl.restricted(listOf(UserId("a"))))
        val stored = accesses.mapIndexed { index, access ->
            repository.save(EpisodeComponents(createEpisode(db, "e$index", access), listOf("fact $index"))).single()
        }

        listOf(CREATOR, UserId("a"), UserId("b"), UserId("c")).forEach { user ->
            assertEquals(stored.filter { it.isVisibleTo(user, creatorHousehold) }, repository.findVisibleTo(db.memoryViewerOf(user)))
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
        val record = assertIs<SourceRecordSaveResult.Saved>(SourceRecordRepositoryImpl(db).save(
            SourceDescriptor("test", name), listOf(SourceRecordDraft(name, "source-$name")), SUBMITTER, TEST_HOUSEHOLD, access,
        )).newRecords.single()
        return EpisodeRepositoryImpl(db).save(EpisodeBatch(
            CREATOR,
            listOf(EpisodeProposal("title", "fact-$name", listOf(record.id))),
            db.memoryRecordsOf(listOf(record.id)),
        )).single().id
    }

    private fun withDatabase(block: (SqliteDatabases, String) -> Unit) {
        val path = Files.createTempFile("component-store", ".db")
        try {
            val db = DatabaseFactory.init(path.toString())
            HouseholdRepositoryImpl(db).save(HouseholdMembership(HouseholdId("household-1"), CREATOR, 0, HouseholdRole.MEMBER))
            block(db, path.toString())
        } finally {
            Files.deleteIfExists(path)
        }
    }
}

private val SUBMITTER = UserId("submitter")
private val CREATOR = UserId("creator")
