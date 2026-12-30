package com.homeassistant.feature.sourceimport.adapter.inbound.mcp

import com.homeassistant.feature.sourceimport.port.inbound.KnowledgeProposals
import com.homeassistant.platform.llm.mcp.McpToolProvider
import com.homeassistant.platform.llm.mcp.string
import com.homeassistant.platform.llm.mcp.stringArgument
import com.homeassistant.platform.llm.mcp.textResult
import com.homeassistant.platform.llm.mcp.toolError
import com.homeassistant.sharedkernel.UserId
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.buildJsonObject

/**
 * The tool with which an agent proposes to remember what the user said, kept in [proposals]. The agent can only
 * propose: saving a proposal and choosing who may see it are left to the user on the chat page.
 */
class KnowledgeMcpTools(private val proposals: KnowledgeProposals) : McpToolProvider {
    /** Registers propose_knowledge on [server], proposing to [owner] what they said. */
    override fun register(server: Server, owner: UserId) = with(server) {
        addTool(
            name = PROPOSE_KNOWLEDGE,
            description = "Proposes to save something the user said to the household's memory. Call it when the user " +
                "asks to remember something, or tells a fact, decision or plan of the household worth knowing later. " +
                "Never call it for a question, small talk, a todo, or what another tool returned, nor for an " +
                "appointment on a set day: ask whether to add that to the calendar instead. Nothing is " +
                "saved yet: the user sees the proposal below the chat, chooses who may see it and presses save " +
                "there. So never say it was saved; say briefly that they can save it below.",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    string(TITLE, "A short name for it, in the user's language.")
                    string(
                        STATEMENT,
                        "What to remember, as the user would say it, in the user's language and in the first person " +
                            "about themselves; the server puts their name in front. It must be understood without " +
                            "the conversation, so name what the user referred to, and add nothing they did not say.",
                    )
                },
                required = listOf(TITLE, STATEMENT),
            ),
            toolAnnotations = ToolAnnotations(readOnlyHint = false, destructiveHint = false),
        ) { request ->
            val title = request.stringArgument(TITLE) ?: return@addTool toolError("$TITLE is required")
            val statement = request.stringArgument(STATEMENT) ?: return@addTool toolError("$STATEMENT is required")
            textResult {
                val proposal = proposals.propose(owner, title, statement)
                "Proposed, not saved until the user presses save: ${proposal.content}"
            }
        }
    }
}

private const val PROPOSE_KNOWLEDGE = "propose_knowledge"
private const val TITLE = "title"
private const val STATEMENT = "statement"
