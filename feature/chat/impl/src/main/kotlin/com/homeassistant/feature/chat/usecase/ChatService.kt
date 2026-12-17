package com.homeassistant.feature.chat.usecase

import com.homeassistant.feature.chat.api.port.inbound.Chat
import com.homeassistant.feature.chat.api.port.inbound.ChatRequest
import com.homeassistant.feature.chat.api.port.inbound.ChatResult
import com.homeassistant.feature.chat.collaborator.ChatPromptBuilder
import com.homeassistant.feature.chat.port.outbound.ChatGateway
import com.homeassistant.feature.chat.port.outbound.ChatGatewayResult
import com.homeassistant.feature.chat.port.outbound.ChatSession
import com.homeassistant.feature.chat.port.outbound.ChatTurn
import org.slf4j.LoggerFactory
import java.time.Duration

/**
 * Answers a question from what the user can read, in the provider chat session [sessions] keeps for the user. The
 * provider looks the context up itself during the turn with a token [grants] issues for it.
 */
class ChatService(
    private val sessions: ChatSessionService,
    private val grants: ContextGrants,
    private val chatGateway: ChatGateway,
) : Chat {
    private val log = LoggerFactory.getLogger(javaClass)

    /** Lets the provider look up the user's context during the turn with a token that is revoked when the turn ends. */
    override fun answer(request: ChatRequest): ChatResult {
        val session = sessions.resumeOrStart(request.userId) ?: return ChatResult.Failed
        val contextToken = grants.issue(request.userId)
        val prompt = ChatPromptBuilder.build(request.question)
        return try {
            converse(session, ChatTurn(prompt, contextToken))
        } finally {
            grants.revoke(contextToken)
        }
    }

    /** The provider's answer to [turn] in [session]; the session is renewed on success and released on failure. */
    private fun converse(session: ChatSession, turn: ChatTurn): ChatResult {
        val startedAt = System.nanoTime()
        val result = chatGateway.chat(session.chatId, turn)
        log.info(
            "Latency stage=episode-conversation-turn elapsedMs={} result={}",
            elapsedMillis(startedAt),
            if (result is ChatGatewayResult.Success) "success" else "failure",
        )
        return when (result) {
            ChatGatewayResult.Failure -> {
                sessions.release(session)
                ChatResult.Failed
            }
            is ChatGatewayResult.Success -> {
                sessions.renew(session)
                ChatResult.AnswerReady(result.answer)
            }
        }
    }

    private fun elapsedMillis(startedAt: Long): Long =
        Duration.ofNanos(System.nanoTime() - startedAt).toMillis()
}
