package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode

import com.homeassistant.adapter.outbound.persistence.repo.RepositoryFactory
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.adapter.outbound.persistence.repo.memoryRecordsOf
import com.homeassistant.adapter.outbound.persistence.repo.memoryViewerOf
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.memory.xmemory.domain.episode.Episode
import com.homeassistant.feature.memory.xmemory.domain.episode.EpisodeProposal
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.SourceRecordDraft
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordSaveResult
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
    fun `a member reads the household episodes and Components of their household`() = withStores { stores ->
        stores.join(HOME, listOf(CREATOR, MEMBER))
        val episode = stores.saveEpisode(CREATOR, HOME, "보일러 점검은 매년 가을")

        assertEquals(listOf(episode.id), stores.episodes.findVisibleTo(stores.memoryViewerOf(MEMBER)).map { it.id })
        assertEquals(listOf("fact"), stores.components.findVisibleTo(stores.memoryViewerOf(MEMBER)).map { it.statement })
    }

    @Test
    fun `someone in another household reads no household episode or Component`() = withStores { stores ->
        stores.join(HOME, listOf(CREATOR, MEMBER))
        stores.join(OTHER_HOME, listOf(NEIGHBOR))
        stores.saveEpisode(CREATOR, HOME, "현관 비밀번호는 매달 바뀐다")

        assertTrue(stores.episodes.findVisibleTo(stores.memoryViewerOf(NEIGHBOR)).isEmpty())
        assertTrue(stores.components.findVisibleTo(stores.memoryViewerOf(NEIGHBOR)).isEmpty())
    }

    @Test
    fun `a member who leaves for another household stops reading at once`() = withStores { stores ->
        stores.join(HOME, listOf(CREATOR, MEMBER))
        stores.saveEpisode(CREATOR, HOME, "월세 이체일은 25일")

        stores.join(OTHER_HOME, listOf(MEMBER))

        assertTrue(stores.episodes.findVisibleTo(stores.memoryViewerOf(MEMBER)).isEmpty())
        assertTrue(stores.components.findVisibleTo(stores.memoryViewerOf(MEMBER)).isEmpty())
    }

    @Test
    fun `what a member wrote stays with the household after they leave`() = withStores { stores ->
        stores.join(HOME, listOf(CREATOR, MEMBER))
        val episode = stores.saveEpisode(CREATOR, HOME, "보일러 수리비 12만 원")

        stores.join(OTHER_HOME, listOf(CREATOR))

        assertEquals(listOf(episode.id), stores.episodes.findVisibleTo(stores.memoryViewerOf(MEMBER)).map { it.id })
        assertEquals(listOf("fact"), stores.components.findVisibleTo(stores.memoryViewerOf(MEMBER)).map { it.statement })
    }

    @Test
    fun `an episode is covered only by household Components of its own household`() = withStores { stores ->
        stores.join(HOME, listOf(CREATOR, MEMBER))
        stores.join(OTHER_HOME, listOf(NEIGHBOR))
        stores.saveEpisode(MEMBER, HOME, "우리 집 이야기")
        stores.saveEpisode(NEIGHBOR, OTHER_HOME, "이웃 집 이야기")

        assertEquals(
            listOf("우리 집 이야기"),
            stores.components.findCovering(AccessControl.HOUSEHOLD, HOME).map { stores.contentOf(it.sourceEpisodeId) },
        )
    }

    private fun RepositoryStores.join(household: HouseholdId, users: List<UserId>) =
        users.forEach { households.save(HouseholdMembership(household, it, 0, HouseholdRole.MEMBER)) }

    /** A HOUSEHOLD episode [creator] wrote in [household] holding [content], with one Component stating "fact". */
    private fun RepositoryStores.saveEpisode(creator: UserId, household: HouseholdId, content: String): Episode {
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
        episodes.findVisibleTo(memoryViewerOf(CREATOR)).single { it.id == episodeId }.content

    private fun withStores(test: (RepositoryStores) -> Unit) {
        val path = Files.createTempFile("household-visibility", ".db")
        try {
            test(RepositoryFactory.create(path.toString()))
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
