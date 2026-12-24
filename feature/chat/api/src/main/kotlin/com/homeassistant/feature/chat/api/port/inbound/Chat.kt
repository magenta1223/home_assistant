package com.homeassistant.feature.chat.api.port.inbound

import com.homeassistant.sharedkernel.UserId

/** Readies a user's conversation before they ask and answers each question using episodes visible to them. */
interface Chat {
    /**
     * Readies [userId]'s conversation before they ask, so their first question does not wait for it to start; an
     * active conversation is kept and returned with what was said in it. [ChatSessionResult.Unavailable] when it cannot
     * be started now.
     */
    fun prepareSession(userId: UserId): ChatSessionResult

    /** The answer to [request], or [ChatResult.Failed] when retrieval or the provider failed. */
    fun answer(request: ChatRequest): ChatResult
}
