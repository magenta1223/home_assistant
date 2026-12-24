package com.homeassistant.feature.chat.api.port.inbound

import com.homeassistant.sharedkernel.UserId

data class ChatRequest(
    val userId: UserId,
    val question: String,
) {
    init {
        require(question.isNotBlank()) { "question is required" }
    }
}

sealed interface ChatResult {
    data class AnswerReady(val answer: String) : ChatResult
    data object Failed : ChatResult
}

/** A question of the user and the answer it got. */
data class ChatExchange(val question: String, val answer: String)

/** Whether the user's conversation could be readied for their questions. */
sealed interface ChatSessionResult {
    /** The conversation continues from [exchanges], oldest first; a new one has none. */
    data class Ready(val exchanges: List<ChatExchange>) : ChatSessionResult
    data object Unavailable : ChatSessionResult
}
