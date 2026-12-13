package com.homeassistant.feature.memory.xmemory.adapter.outbound.persistence

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.Viewer
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HouseholdVisibilityTest {
    private val sources = TestSourceRecords()

    @Test
    fun `a member reads the household episodes and Components of their household`() = withDatabase { db ->
        join(HOME, listOf(CREATOR, MEMBER))
        val episode = db.saveEpisode(CREATOR, HOME, "보일러 점검은 매년 가을")

        assertEquals(listOf(episode.id), EpisodeRepositoryImpl(db).findVisibleTo(viewerOf(MEMBER)).map { it.id })
        assertEquals(listOf("fact"), ComponentRepositoryImpl(db).findVisibleTo(viewerOf(MEMBER)).map { it.statement })
    }

    @Test
    fun `someone in another household reads no household episode or Component`() = withDatabase { db ->
        join(HOME, listOf(CREATOR, MEMBER))
        join(OTHER_HOME, listOf(NEIGHBOR))
        db.saveEpisode(CREATOR, HOME, "현관 비밀번호는 매달 바뀐다")

        assertTrue(EpisodeRepositoryImpl(db).findVisibleTo(viewerOf(NEIGHBOR)).isEmpty())
        assertTrue(ComponentRepositoryImpl(db).findVisibleTo(viewerOf(NEIGHBOR)).isEmpty())
    }

    @Test
    fun `a member who leaves for another household stops reading at once`() = withDatabase { db ->
        join(HOME, listOf(CREATOR, MEMBER))
        db.saveEpisode(CREATOR, HOME, "월세 이체일은 25일")

        join(OTHER_HOME, listOf(MEMBER))

        assertTrue(EpisodeRepositoryImpl(db).findVisibleTo(viewerOf(MEMBER)).isEmpty())
        assertTrue(ComponentRepositoryImpl(db).findVisibleTo(viewerOf(MEMBER)).isEmpty())
    }

    @Test
    fun `what a member wrote stays with the household after they leave`() = withDatabase { db ->
        join(HOME, listOf(CREATOR, MEMBER))
        val episode = db.saveEpisode(CREATOR, HOME, "보일러 수리비 12만 원")

        join(OTHER_HOME, listOf(CREATOR))

        assertEquals(listOf(episode.id), EpisodeRepositoryImpl(db).findVisibleTo(viewerOf(MEMBER)).map { it.id })
        assertEquals(listOf("fact"), ComponentRepositoryImpl(db).findVisibleTo(viewerOf(MEMBER)).map { it.statement })
    }

    @Test
    fun `an episode is covered only by household Components of its own household`() = withDatabase { db ->
        join(HOME, listOf(CREATOR, MEMBER))
        join(OTHER_HOME, listOf(NEIGHBOR))
        db.saveEpisode(MEMBER, HOME, "우리 집 이야기")
        db.saveEpisode(NEIGHBOR, OTHER_HOME, "이웃 집 이야기")

        assertEquals(
            listOf("우리 집 이야기"),
            ComponentRepositoryImpl(db).findCovering(AccessControl.HOUSEHOLD, HOME).map { db.contentOf(it.sourceEpisodeId) },
        )
    }

    /** The household each user of a test is in now; [join] moves them. */
    private val households = mutableMapOf<UserId, HouseholdId>()

    private fun join(household: HouseholdId, users: List<UserId>) = users.forEach { households[it] = household }

    /** [userId] viewing memory as a member of the household they are in now. */
    private fun viewerOf(userId: UserId) = Viewer(userId, households[userId])

    /** A HOUSEHOLD episode [creator] wrote in [household] holding [content], with one Component stating "fact". */
    private fun SqliteDatabases.saveEpisode(creator: UserId, household: HouseholdId, content: String): Episode {
        val record = sources.store(content, creator, household = household, source = MemorySourceDescriptor("test", content))
        val episode = EpisodeRepositoryImpl(this).save(
            EpisodeBatch(creator, listOf(EpisodeProposal("title", content, listOf(record.id))), sources.memoryRecordsOf(listOf(record.id))),
        ).single()
        ComponentRepositoryImpl(this).save(EpisodeComponents(episode.id, listOf("fact")))
        return episode
    }

    private fun SqliteDatabases.contentOf(episodeId: Int): String =
        EpisodeRepositoryImpl(this).findVisibleTo(viewerOf(CREATOR)).single { it.id == episodeId }.content

    private fun withDatabase(test: (SqliteDatabases) -> Unit) {
        val path = Files.createTempFile("household-visibility", ".db")
        try {
            val db = DatabaseFactory.init(path.toString())
            test(db)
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
