package com.homeassistant.feature.chat.usecase

import com.homeassistant.feature.chat.api.port.inbound.Chat
import com.homeassistant.feature.chat.api.port.inbound.ChatRequest
import com.homeassistant.feature.chat.api.port.inbound.ChatResult
import com.homeassistant.feature.chat.api.port.inbound.ChatSessionResult
import com.homeassistant.feature.chat.collaborator.ChatPromptBuilder
import com.homeassistant.feature.chat.port.outbound.ChatGateway
import com.homeassistant.feature.chat.port.outbound.ChatGatewayResult
import com.homeassistant.feature.chat.port.outbound.ChatSession
import com.homeassistant.feature.chat.port.outbound.ChatTurn
import com.homeassistant.sharedkernel.UserId
import org.slf4j.LoggerFactory
import java.time.Duration

/**
 * Answers a question from what the user can read, in the provider chat session [sessions] keeps for the user. The
 * provider looks the context up itself during the turn with the user's token from [grants], which lasts as long as
 * the session.
 */
class ChatService(
    private val sessions: ChatSessionService,
    private val grants: ContextGrants,
    private val chatGateway: ChatGateway,
) : Chat {
    private val log = LoggerFactory.getLogger(javaClass)

    /** Starts the user's session ahead of the first question, or renews the active one. */
    override fun prepareSession(userId: UserId): ChatSessionResult =
        if (sessions.resumeOrStart(userId) == null) ChatSessionResult.Unavailable else ChatSessionResult.Ready

    /** Lets the provider look up the user's context during the turn with the user's token. */
    override fun answer(request: ChatRequest): ChatResult {
        val session = sessions.resumeOrStart(request.userId) ?: return ChatResult.Failed
        val prompt = ChatPromptBuilder.build(request.question)
        return converse(session, ChatTurn(prompt, grants.getOrIssueToken(request.userId)))
    }

    /**
     * The provider's answer to [turn] in [session]; the session is renewed on success, released on failure, and kept as
     * it is while it is still answering an earlier turn, so that answer is not cut off.
     */
    private fun converse(session: ChatSession, turn: ChatTurn): ChatResult {
        val startedAt = System.nanoTime()
        val result = chatGateway.chat(session.chatId, turn)
        log.info(
            "Latency stage=episode-conversation-turn elapsedMs={} result={}",
            elapsedMillis(startedAt),
            result.javaClass.simpleName.lowercase(),
        )
        return when (result) {
            ChatGatewayResult.Busy -> ChatResult.Failed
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
