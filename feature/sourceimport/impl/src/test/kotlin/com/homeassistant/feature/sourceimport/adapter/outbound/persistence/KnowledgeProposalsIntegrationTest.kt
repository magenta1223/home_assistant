package com.homeassistant.feature.sourceimport.adapter.outbound.persistence

import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposalId
import com.homeassistant.feature.sourceimport.api.port.inbound.InvalidAllowedUsersException
import com.homeassistant.feature.sourceimport.port.outbound.HouseholdMembers
import com.homeassistant.feature.sourceimport.port.outbound.KnowledgeProposalRepository
import com.homeassistant.feature.sourceimport.port.outbound.ProposalOwner
import com.homeassistant.feature.sourceimport.usecase.KnowledgeProposalsService
import com.homeassistant.feature.sourceimport.usecase.SourceImportService
import com.homeassistant.platform.persistence.DatabaseFactory
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.jetbrains.exposed.v1.jdbc.selectAll

class KnowledgeProposalsIntegrationTest {
    @Test
    fun `a proposal is not saved as a record until its user accepts it`() = withDatabase { db ->
        proposals(db).propose(DONGHOON, "분리수거 요일", "분리수거는 화요일이야")

        assertEquals(listOf("김동훈: 분리수거는 화요일이야"), proposals(db).findWaiting(DONGHOON).map { it.content })
        assertTrue(storedRecords(db).isEmpty())
    }

    @Test
    fun `an accepted proposal is stored verbatim for its viewers, queued, and waits no longer`() = withDatabase { db ->
        val proposal = proposals(db).propose(DONGHOON, "분리수거 요일", "분리수거는 화요일이야")

        proposals(db).accept(DONGHOON, proposal.id, AccessControl.restricted(listOf(DONGHOON)))

        val record = storedRecords(db).single()
        assertEquals(proposal.content, record.content)
        assertEquals("chat" to "분리수거 요일", record.source.type to record.source.name)
        assertEquals(PROPOSED_AT.toEpochMilli(), record.recordedAt)
        assertEquals(AccessControl.restricted(listOf(DONGHOON)), record.access)
        assertEquals(listOf("분리수거 요일"), sourceImport(db).findRecentJobs(DONGHOON).map { it.sourceName })
        assertTrue(proposals(db).findWaiting(DONGHOON).isEmpty())
    }

    @Test
    fun `pressing save twice stores one record`() = withDatabase { db ->
        val proposal = proposals(db).propose(DONGHOON, "분리수거 요일", "분리수거는 화요일이야")

        repeat(2) { proposals(db).accept(DONGHOON, proposal.id, AccessControl.HOUSEHOLD) }

        assertEquals(1, storedRecords(db).size)
    }

    @Test
    fun `the user's open pages are told of a save, and not when nothing was waiting`() = withDatabase { db ->
        val told = mutableListOf<Set<UserId>>()
        val proposals = proposals(db, publishLiveUpdate = { _, viewers -> told += viewers })
        val proposal = proposals.propose(DONGHOON, "분리수거 요일", "분리수거는 화요일이야")

        repeat(2) { proposals.accept(DONGHOON, proposal.id, AccessControl.HOUSEHOLD) }

        assertEquals(listOf(setOf(DONGHOON)), told)
    }

    @Test
    fun `the same words said again are stored as another record`() = withDatabase { db ->
        repeat(2) {
            val proposal = proposals(db).propose(DONGHOON, "저녁", "오늘은 카레 먹자")
            proposals(db).accept(DONGHOON, proposal.id, AccessControl.HOUSEHOLD)
        }

        assertEquals(2, storedRecords(db).size)
    }

    @Test
    fun `a dismissed proposal is gone and stores nothing`() = withDatabase { db ->
        val proposal = proposals(db).propose(DONGHOON, "분리수거 요일", "분리수거는 화요일이야")

        proposals(db).dismiss(DONGHOON, proposal.id)

        assertTrue(proposals(db).findWaiting(DONGHOON).isEmpty())
        assertTrue(storedRecords(db).isEmpty())
    }

    @Test
    fun `another member of the household can neither see nor decide a proposal`() = withDatabase { db ->
        val proposal = proposals(db).propose(DONGHOON, "선물", "승민이 선물은 시계로 정했어")

        proposals(db).accept(SEUNGMIN, proposal.id, AccessControl.HOUSEHOLD)
        proposals(db).dismiss(SEUNGMIN, proposal.id)

        assertTrue(proposals(db).findWaiting(SEUNGMIN).isEmpty())
        assertTrue(storedRecords(db).isEmpty())
        assertEquals(listOf(proposal), proposals(db).findWaiting(DONGHOON))
    }

    @Test
    fun `what was proposed in one household is not saved into the next one the user joins`() = withDatabase { db ->
        val proposal = proposals(db).propose(DONGHOON, "현관 비밀번호", "현관 비밀번호가 바뀌었어")
        val afterMoving = proposals(db, household = Members(HouseholdId("household-2")))

        afterMoving.accept(DONGHOON, proposal.id, AccessControl.HOUSEHOLD)

        assertTrue(afterMoving.findWaiting(DONGHOON).isEmpty())
        assertTrue(storedRecords(db).isEmpty())
    }

    @Test
    fun `a proposal whose viewers are refused stays to be saved again`() = withDatabase { db ->
        val proposal = proposals(db).propose(DONGHOON, "분리수거 요일", "분리수거는 화요일이야")

        assertFailsWith<InvalidAllowedUsersException> {
            proposals(db).accept(DONGHOON, proposal.id, AccessControl.restricted(listOf(UserId("outsider"))))
        }

        assertEquals(listOf(proposal), proposals(db).findWaiting(DONGHOON))
    }

    @Test
    fun `a save that fails halfway stores no record and no import job`() = withDatabase { db ->
        val proposal = proposals(db).propose(DONGHOON, "분리수거 요일", "분리수거는 화요일이야")
        val failingToDelete = object : KnowledgeProposalRepository by KnowledgeProposalRepositoryImpl(db) {
            override fun deleteByOwnerAndId(owner: ProposalOwner, id: KnowledgeProposalId) = error("disk full")
        }

        assertFailsWith<IllegalStateException> {
            proposals(db, repository = failingToDelete).accept(DONGHOON, proposal.id, AccessControl.HOUSEHOLD)
        }

        assertTrue(storedRecords(db).isEmpty())
        assertTrue(sourceImport(db).findRecentJobs(DONGHOON).isEmpty())
        assertEquals(listOf(proposal), proposals(db).findWaiting(DONGHOON))
    }

    private fun proposals(
        db: SqliteDatabases,
        household: HouseholdMembers = Members(TEST_HOUSEHOLD),
        repository: KnowledgeProposalRepository = KnowledgeProposalRepositoryImpl(db),
        publishLiveUpdate: PublishLiveUpdate = PublishLiveUpdate { _, _ -> },
    ) = KnowledgeProposalsService(
        proposals = repository,
        sourceImport = sourceImport(db, household),
        household = household,
        unitOfWork = db,
        publishLiveUpdate = publishLiveUpdate,
        clock = Clock.fixed(PROPOSED_AT, ZoneOffset.UTC),
    )

    private fun sourceImport(
        db: SqliteDatabases,
        household: HouseholdMembers = Members(TEST_HOUSEHOLD),
    ) = SourceImportService(
        sourceRecords = SourceRecordRepositoryImpl(db),
        jobs = SourceImportJobQueueRepository(db),
        household = household,
        publishLiveUpdate = { _, _ -> },
    )

    private fun storedRecords(db: SqliteDatabases) =
        SourceRecordRepositoryImpl(db).findByIds(
            db.read { SourceRecordTable.selectAll().map { it[SourceRecordTable.id] } },
        )

    /** Both members share [home]. */
    private class Members(private val home: HouseholdId) : HouseholdMembers {
        override fun findMembersOf(userId: UserId) =
            listOf(RegisteredUser(DONGHOON, "김동훈"), RegisteredUser(SEUNGMIN, "홍승민"))

        override fun findHouseholdOf(userId: UserId): HouseholdId = home
    }

    private fun withDatabase(block: (SqliteDatabases) -> Unit) {
        val dir = Files.createTempDirectory("knowledge-proposals").toFile()
        try {
            block(DatabaseFactory.init(dir.resolve("home.sqlite").path))
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        val DONGHOON = UserId("member-1")
        val SEUNGMIN = UserId("member-2")
        val PROPOSED_AT: Instant = Instant.parse("2026-12-29T10:00:00Z")
    }
}
