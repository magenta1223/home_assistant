package com.homeassistant.platform.llm.claude.chat

import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration

internal data class ClaudeChatConfig(
    val executable: String,
    /** Claude Code stores sessions per working directory, so every turn must run in this one directory. */
    val workDir: Path,
    val timeout: Duration,
    val model: String = DEFAULT_MODEL,
    val effort: String = DEFAULT_EFFORT,
) {
    val systemPromptFile: Path get() = workDir.resolve(SYSTEM_PROMPT_FILE)

    companion object {
        const val DEFAULT_MODEL = "claude-sonnet-5-5"
        const val DEFAULT_EFFORT = "medium"
        private const val SYSTEM_PROMPT_FILE = "system-prompt.txt"
        private const val SYSTEM_PROMPT =
            "You answer a household member's questions in a private second-brain assistant. " +
                "Follow the instructions and use only the reference material given in each message."

        /**
         * Prepares the chat work directory under [temporaryDirectory] with the system prompt file. Throws when
         * [timeout] is not positive or the work directory cannot be written.
         */
        fun local(
            timeout: Duration,
            executable: String,
            temporaryDirectory: Path = Path.of(System.getProperty("java.io.tmpdir")),
            model: String = DEFAULT_MODEL,
            effort: String = DEFAULT_EFFORT,
        ): ClaudeChatConfig {
            require(!timeout.isZero && !timeout.isNegative) { "Claude chat timeout must be positive: $timeout" }
            val workDir = temporaryDirectory.toAbsolutePath()
                .normalize()
                .resolve("homeassistant-claude-chat")
            val config = ClaudeChatConfig(executable, workDir, timeout, model, effort)
            Files.createDirectories(workDir)
            Files.writeString(config.systemPromptFile, SYSTEM_PROMPT)
            return config
        }
    }
}
