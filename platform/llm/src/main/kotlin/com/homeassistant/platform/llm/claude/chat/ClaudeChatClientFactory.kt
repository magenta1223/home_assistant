package com.homeassistant.platform.llm.claude.chat

import com.homeassistant.platform.llm.ChatClient
import com.homeassistant.platform.llm.claude.cli.ClaudeAvailability
import com.homeassistant.platform.llm.claude.cli.ClaudeCommandLine
import java.nio.file.Path
import java.time.Duration

internal object ClaudeChatClientFactory {
    /** Throws when the chat configuration is invalid or the Claude Code CLI cannot be started. */
    fun create(
        timeout: Duration,
        executable: String = ClaudeCommandLine.executable(),
        temporaryDirectory: Path = Path.of(System.getProperty("java.io.tmpdir")),
        model: String = ClaudeChatConfig.DEFAULT_MODEL,
        effort: String = ClaudeChatConfig.DEFAULT_EFFORT,
    ): ChatClient {
        val config = ClaudeChatConfig.local(timeout, executable, temporaryDirectory, model, effort)
        ClaudeAvailability.verify(executable)
        return ClaudeChatClient(config)
    }
}
