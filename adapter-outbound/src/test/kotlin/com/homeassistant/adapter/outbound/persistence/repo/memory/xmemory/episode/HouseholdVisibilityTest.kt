package com.homeassistant.adapter.outbound.persistence.repo.memory.xmemory.episode

import com.homeassistant.adapter.outbound.persistence.repo.RepositoryFactory
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.application.port.outbound.source.SourceRecordSaveResult
import com.homeassistant.domain.access.AccessControl
import com.homeassistant.domain.household.HouseholdId
import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.memory.xmemory.episode.Episode
import com.homeassistant.domain.memory.xmemory.episode.EpisodeProposal
import com.homeassistant.domain.source.SourceDescriptor
import com.homeassistant.domain.source.SourceRecordDraft
import com.homeassistant.feature.identity.port.outbound.HouseholdMembership
import com.homeassistant.feature.memory.xmemory.port.outbound.component.EpisodeComponents
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeBatch
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class HouseholdVisibilityTest {
    @Test
    fun `a member of the creator's household reads its household episodes and Components`() = withStores { stores ->
        stores.join(HOME, listOf(CREATOR, MEMBER))
        val episode = stores.saveEpisode(CREATOR, "보일러 점검은 매년 가을")

        assertEquals(listOf(episode.id), stores.episodes.findVisibleTo(MEMBER).map { it.id })
        assertEquals(listOf("fact"), stores.components.findVisibleTo(MEMBER).map { it.statement })
    }

    @Test
    fun `someone in another household or in none reads no household episode or Component`() = withStores { stores ->
        stores.join(HOME, listOf(CREATOR, MEMBER))
        stores.join(OTHER_HOME, listOf(NEIGHBOR))
        stores.saveEpisode(CREATOR, "현관 비밀번호는 매달 바뀐다")

        listOf(NEIGHBOR, LONER).forEach { requester ->
            assertTrue(stores.episodes.findVisibleTo(requester).isEmpty())
            assertTrue(stores.components.findVisibleTo(requester).isEmpty())
        }
    }

    @Test
    fun `a creator in no household still reads their own household episodes and Components`() = withStores { stores ->
        val episode = stores.saveEpisode(LONER, "화분 물주기는 일요일")

        assertEquals(listOf(episode.id), stores.episodes.findVisibleTo(LONER).map { it.id })
        assertEquals(listOf("fact"), stores.components.findVisibleTo(LONER).map { it.statement })
    }

    @Test
    fun `a member who leaves for another household stops reading at once`() = withStores { stores ->
        stores.join(HOME, listOf(CREATOR, MEMBER))
        stores.saveEpisode(CREATOR, "월세 이체일은 25일")

        stores.join(OTHER_HOME, listOf(MEMBER))

        assertTrue(stores.episodes.findVisibleTo(MEMBER).isEmpty())
        assertTrue(stores.components.findVisibleTo(MEMBER).isEmpty())
    }

    @Test
    fun `an episode is covered only by household Components of the creator's household`() = withStores { stores ->
        stores.join(HOME, listOf(CREATOR, MEMBER))
        stores.join(OTHER_HOME, listOf(NEIGHBOR))
        stores.saveEpisode(MEMBER, "우리 집 이야기")
        stores.saveEpisode(NEIGHBOR, "이웃 집 이야기")

        assertEquals(
            listOf("우리 집 이야기"),
            stores.components.findCovering(AccessControl.PUBLIC, CREATOR).map { stores.contentOf(it.sourceEpisodeId) },
        )
    }

    private fun RepositoryStores.join(household: HouseholdId, users: List<UserId>) =
        users.forEach { households.save(HouseholdMembership(household, it, 0)) }

    /** A PUBLIC episode of [creator] holding [content], with one Component stating "fact". */
    private fun RepositoryStores.saveEpisode(creator: UserId, content: String): Episode {
        val record = assertIs<SourceRecordSaveResult.Saved>(
            sourceRecords.save(SourceDescriptor("test", content), listOf(SourceRecordDraft(content, content)), creator),
        ).newRecords.single()
        val episode = episodes.save(
            EpisodeBatch(creator, listOf(EpisodeProposal("title", content, listOf(record.id))), listOf(record.id)),
        ).single()
        components.save(EpisodeComponents(episode.id, listOf("fact")))
        return episode
    }

    private fun RepositoryStores.contentOf(episodeId: Int): String =
        episodes.findVisibleTo(CREATOR).single { it.id == episodeId }.content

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
        val LONER = UserId("loner")
    }
}
