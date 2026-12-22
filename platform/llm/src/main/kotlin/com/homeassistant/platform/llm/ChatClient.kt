package com.homeassistant.platform.llm

import com.homeassistant.platform.runtime.Runtime

/**
 * Holds multi-turn conversations with the selected agent backend while it is running. Conversation ids are chosen
 * by the backend.
 */
interface ChatClient : Runtime {
    /** Opens a conversation whose agent may call [toolServer]'s tools in its turns and no other tool, and returns its id. */
    fun openChat(toolServer: McpToolServer): Result<String>

    /**
     * Sends one [prompt] to [chatId] and returns how it ended. [toolServer] stands in for the one the conversation was
     * opened with when the client no longer holds the conversation, for example after a restart.
     */
    fun send(chatId: String, prompt: String, toolServer: McpToolServer): ChatSendResult

    /** Closes [chatId], releasing what this client holds for it. */
    fun closeChat(chatId: String)
}

/** How a prompt sent to a conversation ended. */
sealed interface ChatSendResult {
    /** The conversation answered with [text]. */
    data class Answered(val text: String) : ChatSendResult

    /** The prompt was refused because the conversation is still answering an earlier one, which goes on. */
    data object Busy : ChatSendResult

    /** The turn failed; [category] names why. */
    data class Failed(val category: String) : ChatSendResult
}
