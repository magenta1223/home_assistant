package com.homeassistant.feature.sourceimport.adapter.inbound.http

import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposal
import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposalId
import com.homeassistant.feature.sourceimport.api.port.inbound.InvalidAllowedUsersException
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceImportUnavailableException
import com.homeassistant.feature.sourceimport.port.inbound.KnowledgeProposals
import com.homeassistant.platform.web.authenticatedUserId
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.util.getOrFail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal const val ROUTE_KNOWLEDGE_PROPOSALS = "/api/knowledge/proposals"
internal const val ROUTE_KNOWLEDGE_PROPOSAL = "$ROUTE_KNOWLEDGE_PROPOSALS/{id}"
internal const val ROUTE_KNOWLEDGE_PROPOSAL_ACCEPT = "$ROUTE_KNOWLEDGE_PROPOSAL/accept"

/**
 * Lets a household member see what the chat proposed to remember for them, save a proposal for the members they choose,
 * or drop it.
 */
fun Route.knowledgeProposalRoutes(proposals: KnowledgeProposals) {
    get(ROUTE_KNOWLEDGE_PROPOSALS) {
        val userId = call.authenticatedUserId()
        val waiting = withContext(Dispatchers.IO) { proposals.findWaiting(userId) }
        call.respond(HttpStatusCode.OK, waiting.map { it.toResponse() })
    }

    post(ROUTE_KNOWLEDGE_PROPOSAL_ACCEPT) {
        val userId = call.authenticatedUserId()
        val request = call.receive<AcceptProposalRequest>()
        val access = try {
            accessOf(request.householdVisible, request.allowedUserIds)
        } catch (error: IllegalArgumentException) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to (error.message ?: "invalid audience")))
            return@post
        }

        try {
            withContext(Dispatchers.IO) { proposals.accept(userId, call.proposalId(), access) }
            call.respond(HttpStatusCode.NoContent)
        } catch (error: InvalidAllowedUsersException) {
            call.respond(
                HttpStatusCode.BadRequest,
                mapOf("error" to error.message, "userIds" to error.userIds.sorted()),
            )
        } catch (error: SourceImportUnavailableException) {
            call.respond(HttpStatusCode.ServiceUnavailable, mapOf("error" to error.message))
        }
    }

    delete(ROUTE_KNOWLEDGE_PROPOSAL) {
        val userId = call.authenticatedUserId()
        withContext(Dispatchers.IO) { proposals.dismiss(userId, call.proposalId()) }
        call.respond(HttpStatusCode.NoContent)
    }
}

private fun ApplicationCall.proposalId() = KnowledgeProposalId(parameters.getOrFail("id"))

private fun KnowledgeProposal.toResponse() = KnowledgeProposalResponse(id.value, content)

@Serializable
private data class AcceptProposalRequest(
    val householdVisible: Boolean,
    val allowedUserIds: Set<String> = emptySet(),
)

@Serializable
private data class KnowledgeProposalResponse(
    val id: String,
    val content: String,
)
