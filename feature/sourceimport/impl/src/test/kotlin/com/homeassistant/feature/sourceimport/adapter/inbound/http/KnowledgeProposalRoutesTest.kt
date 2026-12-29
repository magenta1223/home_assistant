package com.homeassistant.feature.sourceimport.adapter.inbound.http

import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposal
import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposalId
import com.homeassistant.feature.sourceimport.port.inbound.KnowledgeProposals
import com.homeassistant.platform.runtime.serialization.JsonSerializer
import com.homeassistant.platform.web.HTTP_AUTHENTICATION_NAMES
import com.homeassistant.platform.web.HttpApiKeyConfig
import com.homeassistant.platform.web.configureHttpAuthentication
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class KnowledgeProposalRoutesTest {
    @Test
    fun `the page reads the words that would be saved`() = testApplication {
        serveRoutes(RecordingProposals())

        val response = client.get("/api/knowledge/proposals") { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(
            Json.parseToJsonElement("""[{"id":"proposal-1","content":"김동훈: 분리수거는 화요일이야"}]"""),
            Json.parseToJsonElement(response.bodyAsText()),
        )
    }

    @Test
    fun `saving passes the viewers the user chose`() = testApplication {
        val proposals = RecordingProposals()
        serveRoutes(proposals)

        val response = accept("""{"householdVisible":false,"allowedUserIds":["operator"]}""")

        assertEquals(HttpStatusCode.NoContent, response.status)
        val onlyOperator = AccessControl.restricted(listOf(OPERATOR))
        assertEquals(listOf(Triple(OPERATOR, PROPOSAL.id, onlyOperator)), proposals.accepted)
    }

    @Test
    fun `saving for no one is refused`() = testApplication {
        val proposals = RecordingProposals()
        serveRoutes(proposals)

        val response = accept("""{"householdVisible":false,"allowedUserIds":[]}""")

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertTrue(proposals.accepted.isEmpty())
    }

    @Test
    fun `dismissing drops the user's proposal`() = testApplication {
        val proposals = RecordingProposals()
        serveRoutes(proposals)

        val response = client.delete("/api/knowledge/proposals/proposal-1") { bearerAuth(API_TOKEN) }

        assertEquals(HttpStatusCode.NoContent, response.status)
        assertEquals(listOf(OPERATOR to PROPOSAL.id), proposals.dismissed)
    }

    private suspend fun ApplicationTestBuilder.accept(body: String) =
        client.post("/api/knowledge/proposals/proposal-1/accept") {
            bearerAuth(API_TOKEN)
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private fun ApplicationTestBuilder.serveRoutes(proposals: KnowledgeProposals) {
        application {
            install(ContentNegotiation) { json(JsonSerializer.json) }
            configureHttpAuthentication(mapOf(HttpApiKeyConfig.hash(API_TOKEN) to OPERATOR)) { null }
            routing {
                authenticate(*HTTP_AUTHENTICATION_NAMES) { knowledgeProposalRoutes(proposals) }
            }
        }
    }

    private class RecordingProposals : KnowledgeProposals {
        val accepted = mutableListOf<Triple<UserId, KnowledgeProposalId, AccessControl>>()
        val dismissed = mutableListOf<Pair<UserId, KnowledgeProposalId>>()

        override fun propose(userId: UserId, title: String, statement: String): KnowledgeProposal = error("unused")
        override fun findWaiting(userId: UserId): List<KnowledgeProposal> = listOf(PROPOSAL)
        override fun accept(userId: UserId, id: KnowledgeProposalId, access: AccessControl) {
            accepted += Triple(userId, id, access)
        }
        override fun dismiss(userId: UserId, id: KnowledgeProposalId) {
            dismissed += userId to id
        }
    }

    private companion object {
        const val API_TOKEN = "test-token"
        val OPERATOR = UserId("operator")
        val PROPOSAL = KnowledgeProposal(
            id = KnowledgeProposalId("proposal-1"),
            title = "분리수거 요일",
            content = "김동훈: 분리수거는 화요일이야",
            proposedAt = 0,
        )
    }
}
