package com.homeassistant.llm

import com.homeassistant.llm.claude.completion.ClaudeCliCompletionClient
import com.homeassistant.llm.claude.chat.ClaudeChatClientFactory
import java.time.Duration

/** Builds the completion and conversation clients served by the locally logged-in Claude Code CLI. */
object AgentClientFactory {
    /** Returns a client that runs each completion as one ephemeral Claude Code turn. */
    fun completion(): CompletionClient = ClaudeCliCompletionClient()

    /** Throws when the Claude Code CLI cannot be started or [timeout] is not positive. */
    fun conversation(timeout: Duration): ChatClient = ClaudeChatClientFactory.create(timeout)
}
