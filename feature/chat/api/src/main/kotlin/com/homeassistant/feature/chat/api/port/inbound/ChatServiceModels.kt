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

/** Whether the user's conversation could be readied for their questions. */
sealed interface ChatSessionResult {
    data object Ready : ChatSessionResult
    data object Unavailable : ChatSessionResult
}
