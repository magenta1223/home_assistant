package com.homeassistant.feature.chat.usecase

import com.homeassistant.feature.chat.api.port.inbound.Chat
import com.homeassistant.feature.chat.api.port.inbound.ChatExchange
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
import java.time.Clock
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Answers a question from what the user can read, in the provider chat session [sessions] keeps for the user. The
 * provider looks the context up itself during the turn with the user's token from [grants], which lasts as long as
 * the session. It is told the current time in [zone], so it takes days such as tomorrow as the user means them.
 */
class ChatService(
    private val sessions: ChatSessionService,
    private val grants: ContextGrants,
    private val chatGateway: ChatGateway,
    private val zone: ZoneId,
    private val clock: Clock = Clock.systemUTC(),
) : Chat {
    private val log = LoggerFactory.getLogger(javaClass)

    /** Starts the user's session ahead of the first question, or renews the active one and returns what was said in it. */
    override fun prepareSession(userId: UserId): ChatSessionResult {
        val session = sessions.resumeOrStart(userId) ?: return ChatSessionResult.Unavailable
        return ChatSessionResult.Ready(sessions.exchangesOf(session))
    }

    /** Lets the provider look up the user's context during the turn with the user's token. */
    override fun answer(request: ChatRequest): ChatResult {
        val session = sessions.resumeOrStart(request.userId) ?: return ChatResult.Failed
        return converse(session, request.question)
    }

    /**
     * The provider's answer to [question] in [session]; the session keeps both on success, is released on failure, and
     * stays as it is while it is still answering an earlier turn, so that answer is not cut off.
     */
    private fun converse(session: ChatSession, question: String): ChatResult {
        val prompt = ChatPromptBuilder.build(question, askedAt = ZonedDateTime.now(clock.withZone(zone)))
        val turn = ChatTurn(prompt, grants.getOrIssueToken(session.userId))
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
                sessions.record(session, ChatExchange(question, result.answer))
                ChatResult.AnswerReady(result.answer)
            }
        }
    }

    private fun elapsedMillis(startedAt: Long): Long =
        Duration.ofNanos(System.nanoTime() - startedAt).toMillis()
}
