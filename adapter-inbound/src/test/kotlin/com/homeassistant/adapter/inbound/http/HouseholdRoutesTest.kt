package com.homeassistant.adapter.inbound.http

import com.homeassistant.adapter.inbound.common.UnusedAuthentication
import com.homeassistant.adapter.inbound.common.UnusedChat
import com.homeassistant.adapter.inbound.common.UnusedContextAccess
import com.homeassistant.adapter.inbound.common.UnusedFinanceImport
import com.homeassistant.adapter.inbound.common.UnusedFindTransactions
import com.homeassistant.adapter.inbound.common.UnusedImportBacklog
import com.homeassistant.adapter.inbound.common.UnusedMonthlyRoutingFlow
import com.homeassistant.adapter.inbound.common.UnusedMonthlySpending
import com.homeassistant.adapter.inbound.common.UnusedPaymentMethodSettings
import com.homeassistant.adapter.inbound.common.UnusedPushSubscriptions
import com.homeassistant.adapter.inbound.common.UnusedRoutingAccounts
import com.homeassistant.adapter.inbound.common.UnusedSearchMemory
import com.homeassistant.adapter.inbound.common.UnusedTodos
import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.api.port.inbound.AlreadyInHouseholdException
import com.homeassistant.feature.identity.api.port.inbound.HouseholdInvitation
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMembershipCheck
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.identity.api.port.inbound.InvalidInvitationException
import com.homeassistant.feature.identity.api.port.inbound.LastAdminException
import com.homeassistant.feature.identity.api.port.inbound.NotAHouseholdMemberException
import com.homeassistant.feature.identity.api.port.inbound.PendingInvitation
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportJobReport
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportRequest
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportSubmissionResult
import com.homeassistant.platform.config.AppConfig
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.sharedkernel.PermissionDeniedException
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class HouseholdRoutesTest {
    @Test
    fun `household routes need an authenticated user`() = testApplication {
        configure(ScriptedHouseholds())

        assertEquals(HttpStatusCode.Unauthorized, client.get(AppConfig.ROUTE_HOUSEHOLD_MEMBERS).status)
        assertEquals(HttpStatusCode.Unauthorized, client.post(AppConfig.ROUTE_HOUSEHOLD_INVITATIONS).status)
    }

    @Test
    fun `the caller's household members are answered by name`() = testApplication {
        val households = ScriptedHouseholds()
        configure(households)

        val response = client.get(AppConfig.ROUTE_HOUSEHOLD_MEMBERS) { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertJson("""{"members":[{"userId":"member-1","name":"김동훈","role":"ADMIN"},{"userId":"member-2","name":"홍승민","role":"MEMBER"}]}""", response)
        assertEquals(listOf("membersOf operator"), households.calls)
    }

    @Test
    fun `the caller creates a household, unless they share one already`() = testApplication {
        val households = ScriptedHouseholds()
        configure(households)

        val created = client.post(AppConfig.ROUTE_HOUSEHOLD) { bearerAuth(API_TOKEN) }
        households.sharing = true

        assertEquals(HttpStatusCode.Created, created.status)
        assertJson("""{"members":[{"userId":"member-1","name":"김동훈","role":"ADMIN"},{"userId":"member-2","name":"홍승민","role":"MEMBER"}]}""", created)
        assertEquals(HttpStatusCode.Conflict, client.post(AppConfig.ROUTE_HOUSEHOLD) { bearerAuth(API_TOKEN) }.status)
    }

    @Test
    fun `someone who is not an admin is refused issuing invitations`() = testApplication {
        configure(ScriptedHouseholds(admin = false))

        assertEquals(HttpStatusCode.Forbidden, client.post(AppConfig.ROUTE_HOUSEHOLD_INVITATIONS) { bearerAuth(API_TOKEN) }.status)
    }

    @Test
    fun `an invitation is issued for the caller`() = testApplication {
        val households = ScriptedHouseholds()
        configure(households)

        val response = client.post(AppConfig.ROUTE_HOUSEHOLD_INVITATIONS) { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.Created, response.status)
        assertJson("""{"invitationId":"invitation-1","code":"ABCD2345","expiresAt":"2026-11-23T00:00:00Z"}""", response)
        assertEquals(listOf("invite operator"), households.calls)
    }

    @Test
    fun `an admin lists the unused invitations and revokes one`() = testApplication {
        val households = ScriptedHouseholds()
        configure(households)

        val listed = client.get(AppConfig.ROUTE_HOUSEHOLD_INVITATIONS) { bearerAuth(API_TOKEN) }
        val revoked = client.delete(invitationRoute("invitation-1")) { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.OK, listed.status)
        assertJson(
            """{"invitations":[{"invitationId":"invitation-1","invitedBy":"김동훈","expiresAt":"2026-11-23T00:00:00Z"}]}""",
            listed,
        )
        assertEquals(HttpStatusCode.NoContent, revoked.status)
        assertEquals(listOf("pendingInvitations operator", "revokeInvitation operator invitation-1"), households.calls)
    }

    @Test
    fun `someone who is not an admin is refused managing invitations`() = testApplication {
        configure(ScriptedHouseholds(admin = false))

        assertEquals(HttpStatusCode.Forbidden, client.post(AppConfig.ROUTE_HOUSEHOLD_INVITATIONS) { bearerAuth(API_TOKEN) }.status)
        assertEquals(HttpStatusCode.Forbidden, client.get(AppConfig.ROUTE_HOUSEHOLD_INVITATIONS) { bearerAuth(API_TOKEN) }.status)
        assertEquals(HttpStatusCode.Forbidden, client.delete(invitationRoute("invitation-1")) { bearerAuth(API_TOKEN) }.status)
    }

    @Test
    fun `an admin removes a member and changes a role, or learns why not`() = testApplication {
        val households = ScriptedHouseholds()
        configure(households)

        assertEquals(HttpStatusCode.NoContent, client.delete(memberRoute("member-2")) { bearerAuth(API_TOKEN) }.status)
        assertEquals(HttpStatusCode.Conflict, client.delete(memberRoute("member-1")) { bearerAuth(API_TOKEN) }.status)
        assertEquals(HttpStatusCode.NoContent, changeRole("member-2", """{"role":"ADMIN"}""").status)
        assertEquals(HttpStatusCode.NotFound, changeRole("stranger", """{"role":"ADMIN"}""").status)
        assertEquals(HttpStatusCode.BadRequest, changeRole("member-2", """{"role":"OWNER"}""").status)
        assertEquals(listOf("removeMember operator member-2", "changeRole operator member-2 ADMIN"), households.calls)
    }

    @Test
    fun `someone who is not an admin is refused managing members`() = testApplication {
        configure(ScriptedHouseholds(admin = false))

        assertEquals(HttpStatusCode.Forbidden, client.delete(memberRoute("member-2")) { bearerAuth(API_TOKEN) }.status)
        assertEquals(HttpStatusCode.Forbidden, changeRole("member-2", """{"role":"ADMIN"}""").status)
    }

    private fun memberRoute(userId: String) = AppConfig.ROUTE_HOUSEHOLD_MEMBER.replace("{userId}", userId)

    private suspend fun ApplicationTestBuilder.changeRole(userId: String, body: String): HttpResponse =
        client.put(AppConfig.ROUTE_HOUSEHOLD_MEMBER_ROLE.replace("{userId}", userId)) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private fun invitationRoute(invitationId: String) =
        AppConfig.ROUTE_HOUSEHOLD_INVITATION.replace("{invitationId}", invitationId)

    @Test
    fun `joining answers the members, or why the code was refused`() = testApplication {
        val households = ScriptedHouseholds()
        configure(households)

        val joined = join("""{"code":"ABCD2345"}""")
        assertEquals(HttpStatusCode.OK, joined.status)
        assertJson("""{"members":[{"userId":"member-1","name":"김동훈","role":"ADMIN"},{"userId":"member-2","name":"홍승민","role":"MEMBER"}]}""", joined)
        assertEquals(listOf("join operator ABCD2345"), households.calls)

        assertEquals(HttpStatusCode.BadRequest, join("""{"code":"$INVALID"}""").status)
        assertEquals(HttpStatusCode.Conflict, join("""{"code":"$TAKEN"}""").status)
        assertEquals(HttpStatusCode.BadRequest, join("""{}""").status)
    }

    private suspend fun ApplicationTestBuilder.join(body: String): HttpResponse =
        client.post(AppConfig.ROUTE_HOUSEHOLD_JOIN) {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private suspend fun assertJson(expected: String, response: HttpResponse) {
        assertEquals(
            JsonSerializer.json.parseToJsonElement(expected),
            JsonSerializer.json.parseToJsonElement(response.bodyAsText()),
        )
    }

    private fun ApplicationTestBuilder.configure(households: Households) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureRoutes(
                sourceImport = UnusedSourceImport,
                httpApiKeys = mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR),
                households = households,
                householdMembership = NO_ONE_IN_A_HOUSEHOLD,
                authentication = UnusedAuthentication,
                importFinanceTransactions = UnusedFinanceImport,
                findMonthlySpending = UnusedMonthlySpending,
                findMonthlyRoutingFlow = UnusedMonthlyRoutingFlow,
                paymentMethodSettings = UnusedPaymentMethodSettings,
                routingAccounts = UnusedRoutingAccounts,
                importBacklog = UnusedImportBacklog,
                chat = UnusedChat,
                contextAccess = UnusedContextAccess,
                searchMemory = UnusedSearchMemory,
                findTransactions = UnusedFindTransactions,
                todos = UnusedTodos,
                pushSubscriptions = UnusedPushSubscriptions,
            )
        }
    }

    private object UnusedSourceImport : SourceImport {
        override fun submit(request: SourceImportRequest): SourceImportSubmissionResult = error("unused")
        override fun findJob(userId: String, jobId: Int): SourceImportJobReport? = error("unused")
    }

    /** Answers fixed members and invitation, refuses [INVALID] and [TAKEN], and keeps what it was asked. */
    private class ScriptedHouseholds(private val admin: Boolean = true) : Households {
        val calls = mutableListOf<String>()
        var sharing = false

        override fun create(userId: UserId): List<HouseholdMember> {
            if (sharing) throw AlreadyInHouseholdException()
            return MEMBERS
        }

        override fun membersOf(userId: UserId): List<HouseholdMember> {
            calls += "membersOf ${userId.value}"
            return MEMBERS
        }

        override fun invite(userId: UserId): HouseholdInvitation {
            requireAdmin()
            calls += "invite ${userId.value}"
            return HouseholdInvitation("invitation-1", "ABCD2345", EXPIRES_AT)
        }

        override fun pendingInvitations(userId: UserId): List<PendingInvitation> {
            requireAdmin()
            calls += "pendingInvitations ${userId.value}"
            return listOf(PendingInvitation("invitation-1", "김동훈", EXPIRES_AT))
        }

        override fun revokeInvitation(userId: UserId, invitationId: String) {
            requireAdmin()
            calls += "revokeInvitation ${userId.value} $invitationId"
        }

        override fun removeMember(userId: UserId, memberId: UserId) {
            requireAdmin()
            if (memberId.value == "member-1") throw LastAdminException()
            calls += "removeMember ${userId.value} ${memberId.value}"
        }

        override fun changeRole(userId: UserId, memberId: UserId, role: HouseholdRole) {
            requireAdmin()
            if (memberId.value == "stranger") throw NotAHouseholdMemberException()
            calls += "changeRole ${userId.value} ${memberId.value} $role"
        }

        private fun requireAdmin() {
            if (!admin) throw PermissionDeniedException()
        }

        override fun join(userId: UserId, code: String): List<HouseholdMember> = when (code) {
            INVALID -> throw InvalidInvitationException()
            TAKEN -> throw AlreadyInHouseholdException()
            else -> MEMBERS.also { calls += "join ${userId.value} $code" }
        }
    }

    private companion object {
        val EXPIRES_AT: Instant = Instant.parse("2026-11-23T00:00:00Z")
        const val API_TOKEN = "test-token"
        const val INVALID = "INVALID0"
        const val TAKEN = "TAKEN000"
        val OPERATOR = UserId("operator")
        val MEMBERS = listOf(
            HouseholdMember(RegisteredUser(UserId("member-1"), "김동훈"), HouseholdRole.ADMIN),
            HouseholdMember(RegisteredUser(UserId("member-2"), "홍승민"), HouseholdRole.MEMBER),
        )
    }
}

/** The household routes serve callers in no household, so these tests run as one. */
private val NO_ONE_IN_A_HOUSEHOLD = HouseholdMembershipCheck { false }
