package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode

import com.homeassistant.adapter.outbound.persistence.repo.RepositoryFactory
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.adapter.outbound.persistence.repo.memoryRecordsOf
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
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
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class HouseholdVisibilityTest {
    @Test
    fun `a member reads the household episodes and Components of their household`() = withStores { db, stores ->
        join(HOME, listOf(CREATOR, MEMBER))
        val episode = stores.saveEpisode(db, CREATOR, HOME, "보일러 점검은 매년 가을")

        assertEquals(listOf(episode.id), stores.episodes.findVisibleTo(viewerOf(MEMBER)).map { it.id })
        assertEquals(listOf("fact"), stores.components.findVisibleTo(viewerOf(MEMBER)).map { it.statement })
    }

    @Test
    fun `someone in another household reads no household episode or Component`() = withStores { db, stores ->
        join(HOME, listOf(CREATOR, MEMBER))
        join(OTHER_HOME, listOf(NEIGHBOR))
        stores.saveEpisode(db, CREATOR, HOME, "현관 비밀번호는 매달 바뀐다")

        assertTrue(stores.episodes.findVisibleTo(viewerOf(NEIGHBOR)).isEmpty())
        assertTrue(stores.components.findVisibleTo(viewerOf(NEIGHBOR)).isEmpty())
    }

    @Test
    fun `a member who leaves for another household stops reading at once`() = withStores { db, stores ->
        join(HOME, listOf(CREATOR, MEMBER))
        stores.saveEpisode(db, CREATOR, HOME, "월세 이체일은 25일")

        join(OTHER_HOME, listOf(MEMBER))

        assertTrue(stores.episodes.findVisibleTo(viewerOf(MEMBER)).isEmpty())
        assertTrue(stores.components.findVisibleTo(viewerOf(MEMBER)).isEmpty())
    }

    @Test
    fun `what a member wrote stays with the household after they leave`() = withStores { db, stores ->
        join(HOME, listOf(CREATOR, MEMBER))
        val episode = stores.saveEpisode(db, CREATOR, HOME, "보일러 수리비 12만 원")

        join(OTHER_HOME, listOf(CREATOR))

        assertEquals(listOf(episode.id), stores.episodes.findVisibleTo(viewerOf(MEMBER)).map { it.id })
        assertEquals(listOf("fact"), stores.components.findVisibleTo(viewerOf(MEMBER)).map { it.statement })
    }

    @Test
    fun `an episode is covered only by household Components of its own household`() = withStores { db, stores ->
        join(HOME, listOf(CREATOR, MEMBER))
        join(OTHER_HOME, listOf(NEIGHBOR))
        stores.saveEpisode(db, MEMBER, HOME, "우리 집 이야기")
        stores.saveEpisode(db, NEIGHBOR, OTHER_HOME, "이웃 집 이야기")

        assertEquals(
            listOf("우리 집 이야기"),
            stores.components.findCovering(AccessControl.HOUSEHOLD, HOME).map { stores.contentOf(it.sourceEpisodeId) },
        )
    }

    /** The household each user of a test is in now; [join] moves them. */
    private val households = mutableMapOf<UserId, HouseholdId>()

    private fun join(household: HouseholdId, users: List<UserId>) = users.forEach { households[it] = household }

    /** [userId] viewing memory as a member of the household they are in now. */
    private fun viewerOf(userId: UserId) = Viewer(userId, households[userId])

    /** A HOUSEHOLD episode [creator] wrote in [household] holding [content], with one Component stating "fact". */
    private fun RepositoryStores.saveEpisode(db: SqliteDatabases, creator: UserId, household: HouseholdId, content: String): Episode {
        val sourceRecords = SourceRecordRepositoryImpl(db)
        val record = assertIs<SourceRecordSaveResult.Saved>(
            sourceRecords.save(SourceDescriptor("test", content), listOf(SourceRecordDraft(content, content)), creator, household),
        ).newRecords.single()
        val episode = episodes.save(
            EpisodeBatch(creator, listOf(EpisodeProposal("title", content, listOf(record.id))), sourceRecords.memoryRecordsOf(listOf(record.id))),
        ).single()
        components.save(EpisodeComponents(episode.id, listOf("fact")))
        return episode
    }

    private fun RepositoryStores.contentOf(episodeId: Int): String =
        episodes.findVisibleTo(viewerOf(CREATOR)).single { it.id == episodeId }.content

    private fun withStores(test: (SqliteDatabases, RepositoryStores) -> Unit) {
        val path = Files.createTempFile("household-visibility", ".db")
        try {
            val db = DatabaseFactory.init(path.toString())
            test(db, RepositoryFactory.create(db))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    private companion object {
        val HOME = HouseholdId("household-1")
        val OTHER_HOME = HouseholdId("household-2")
        val CREATOR = UserId("creator")
        val MEMBER = UserId("member")
        val NEIGHBOR = UserId("neighbor")
    }
}
