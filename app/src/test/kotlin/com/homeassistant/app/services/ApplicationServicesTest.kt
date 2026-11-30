package com.homeassistant.app.services

import com.homeassistant.application.port.inbound.sourceimport.SourceImport
import com.homeassistant.application.port.inbound.sourceimport.SourceImportRequest
import com.homeassistant.application.port.inbound.household.HouseholdInvitation
import com.homeassistant.application.port.inbound.household.Households
import com.homeassistant.application.port.inbound.household.PendingInvitation
import com.homeassistant.domain.household.HouseholdMember
import com.homeassistant.domain.household.HouseholdRole
import com.homeassistant.domain.identity.UserId
import com.homeassistant.infrastructure.runtime.AbstractRuntime
import com.homeassistant.infrastructure.runtime.RuntimeState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApplicationServicesTest {
    @Test
    fun `starts runtimes in order and stops them in reverse order`() {
        val events = mutableListOf<String>()
        val services = ApplicationServices(
            sourceImport = unusedSourceImport(),
            householdMembership = { true },
            households = unusedHouseholds(),
            runtimes = listOf(
                RecordingRuntime("embedding", events),
                RecordingRuntime("codex", events),
                RecordingRuntime("assignment", events),
                RecordingRuntime("expiry", events),
            ),
        )

        assertFalse(services.isReady)
        services.start()
        assertTrue(services.isReady)
        services.close()

        assertEquals(
            listOf(
                "embedding.start",
                "codex.start",
                "assignment.start",
                "expiry.start",
                "expiry.stop",
                "assignment.stop",
                "codex.stop",
                "embedding.stop",
            ),
            events,
        )
        assertFalse(services.isReady)
    }

    @Test
    fun `stops remaining runtimes when one fails to stop`() {
        val events = mutableListOf<String>()
        val embedding = RecordingRuntime("embedding", events)
        val services = ApplicationServices(
            sourceImport = unusedSourceImport(),
            householdMembership = { true },
            households = unusedHouseholds(),
            runtimes = listOf(
                embedding,
                RecordingRuntime("expiry", events, stopFailure = IllegalStateException("stop failed")),
            ),
        )
        services.start()

        assertFailsWith<IllegalStateException> { services.close() }

        assertEquals(
            listOf("embedding.start", "expiry.start", "expiry.stop", "embedding.stop"),
            events,
        )
        assertEquals(RuntimeState.TERMINATED, embedding.state)
    }

    private fun unusedSourceImport() = object : SourceImport {
        override fun submit(request: SourceImportRequest) = error("unused")
        override fun findJob(userId: String, jobId: Int) = error("unused")
    }

    private fun unusedHouseholds() = object : Households {
        override fun membersOf(userId: UserId): List<HouseholdMember> = error("unused")
        override fun create(userId: UserId): List<HouseholdMember> = error("unused")
        override fun invite(userId: UserId): HouseholdInvitation = error("unused")
        override fun pendingInvitations(userId: UserId): List<PendingInvitation> = error("unused")
        override fun revokeInvitation(userId: UserId, invitationId: String) = error("unused")
        override fun join(userId: UserId, code: String): List<HouseholdMember> = error("unused")
        override fun removeMember(userId: UserId, memberId: UserId) = error("unused")
        override fun changeRole(userId: UserId, memberId: UserId, role: HouseholdRole) = error("unused")
    }

    private class RecordingRuntime(
        private val name: String,
        private val events: MutableList<String>,
        private val stopFailure: Throwable? = null,
    ) : AbstractRuntime() {
        override fun onStart() {
            events += "$name.start"
        }

        override fun onStop() {
            events += "$name.stop"
            stopFailure?.let { throw it }
        }
    }
}
