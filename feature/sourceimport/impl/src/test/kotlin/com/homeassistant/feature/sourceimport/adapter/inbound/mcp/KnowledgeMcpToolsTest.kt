package com.homeassistant.feature.sourceimport.adapter.inbound.mcp

import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposal
import com.homeassistant.feature.sourceimport.api.domain.KnowledgeProposalId
import com.homeassistant.feature.sourceimport.port.inbound.KnowledgeProposals
import com.homeassistant.platform.llm.mcp.callTool
import com.homeassistant.platform.llm.mcp.isToolError
import com.homeassistant.platform.llm.mcp.serveContextTools
import com.homeassistant.platform.llm.mcp.text
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.UserId
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KnowledgeMcpToolsTest {
    @Test
    fun `propose_knowledge only proposes to its user and tells the agent nothing is saved`() = testApplication {
        val proposals = ProposingOnly()
        application { serveContextTools(OWNER, KnowledgeMcpTools(proposals)) }

        val result = callTool("propose_knowledge", """{"title":"분리수거 요일","statement":"분리수거는 화요일이야"}""")

        assertEquals(listOf(Triple(OWNER, "분리수거 요일", "분리수거는 화요일이야")), proposals.proposed)
        assertContains(result.text(), "not saved")
    }

    @Test
    fun `propose_knowledge with a blank statement proposes nothing`() = testApplication {
        val proposals = ProposingOnly()
        application { serveContextTools(OWNER, KnowledgeMcpTools(proposals)) }

        val result = callTool("propose_knowledge", """{"title":"분리수거 요일","statement":" "}""")

        assertEquals(true, result.isToolError())
        assertTrue(proposals.proposed.isEmpty())
    }

    /** Fails when the agent's tool does anything but propose. */
    private class ProposingOnly : KnowledgeProposals {
        val proposed = mutableListOf<Triple<UserId, String, String>>()

        override fun propose(userId: UserId, title: String, statement: String): KnowledgeProposal {
            proposed += Triple(userId, title, statement)
            return KnowledgeProposal(KnowledgeProposalId("proposal-1"), title, "김동훈: $statement", proposedAt = 0)
        }

        override fun findWaiting(userId: UserId): List<KnowledgeProposal> = error("the agent must not read proposals")
        override fun accept(userId: UserId, id: KnowledgeProposalId, access: AccessControl) =
            error("the agent must not save")
        override fun dismiss(userId: UserId, id: KnowledgeProposalId) = error("the agent must not dismiss")
    }

    private companion object {
        val OWNER = UserId("member-1")
    }
}
