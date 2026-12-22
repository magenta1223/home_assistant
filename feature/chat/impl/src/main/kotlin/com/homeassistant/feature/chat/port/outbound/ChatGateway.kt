package com.homeassistant.feature.chat.port.outbound

@JvmInline
value class ChatId(val value: String) {
    init {
        require(value.isNotBlank()) { "Conversation id is required" }
    }
}

sealed interface ChatGatewayResult {
    data class Success(val answer: String) : ChatGatewayResult

    /** The chat is still answering an earlier turn, which goes on; the chat stays usable. */
    data object Busy : ChatGatewayResult
    data object Failure : ChatGatewayResult
}

/**
 * One user turn sent to a provider conversation. The provider looks context up itself with the context tools, as
 * the user the chat was begun for; [contextToken] stands for that user when the chat has to be resumed.
 */
data class ChatTurn(val prompt: String, val contextToken: String)

/** Starts, continues, and ends provider-neutral conversations. */
interface ChatGateway {
    /** Starts a chat whose provider looks context up as the user [contextToken] stands for, ready for its first turn. */
    fun begin(contextToken: String): Result<ChatId>

    /** Sends [turn] to [chatId] and returns the provider's answer, resuming the chat with the turn's token if needed. */
    fun chat(
        chatId: ChatId,
        turn: ChatTurn,
    ): ChatGatewayResult

    fun end(chatId: ChatId)
}
