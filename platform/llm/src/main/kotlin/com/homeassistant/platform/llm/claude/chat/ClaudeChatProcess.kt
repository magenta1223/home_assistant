package com.homeassistant.platform.llm.claude.chat

import com.homeassistant.platform.llm.claude.cli.ClaudeCommandLine
import com.homeassistant.platform.llm.claude.cli.ClaudeResult
import com.homeassistant.platform.llm.claude.cli.ClaudeStreamJson
import com.homeassistant.platform.llm.claude.cli.destroyTree
import java.io.IOException
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** One chat's running Claude Code CLI process, which answers the user's prompts one by one. */
internal interface ClaudeChatProcess {
    /**
     * Sends [prompt] as the user's message and returns the `result` event of its turn. Throws [ClaudeChatException]
     * `TIMEOUT` when no result arrives within [timeout], leaving the process for the caller to stop, and
     * `PROCESS_EXITED` when the process is gone.
     */
    fun runTurn(prompt: String, timeout: Duration): ClaudeResult

    /** Whether the process is still running, so it can take another turn. */
    fun isAlive(): Boolean

    /** Stops the process and the processes it started. */
    fun stop()
}

/** Starts chat processes. */
internal fun interface ClaudeChatProcessLauncher {
    /** Starts [command] in [workingDirectory]; it keeps reading stream-json input from stdin until it is stopped. */
    fun launch(command: List<String>, workingDirectory: Path): ClaudeChatProcess
}

internal object SystemClaudeChatProcessLauncher : ClaudeChatProcessLauncher {
    override fun launch(command: List<String>, workingDirectory: Path): ClaudeChatProcess =
        SystemClaudeChatProcess(
            ProcessBuilder(ClaudeCommandLine.platformArguments(command))
                .directory(workingDirectory.toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start(),
        )
}

/** Reads a turn's stdout apart from the caller, so the caller stops waiting once the turn's timeout passes. */
private class SystemClaudeChatProcess(private val process: Process) : ClaudeChatProcess {
    private val stdin = process.outputStream.bufferedWriter(Charsets.UTF_8)
    private val stdout = process.inputStream.bufferedReader(Charsets.UTF_8)

    override fun runTurn(prompt: String, timeout: Duration): ClaudeResult {
        try {
            stdin.write(ClaudeStreamJson.userMessage(prompt))
            stdin.flush()
        } catch (_: IOException) {
            throw ClaudeChatException("PROCESS_EXITED")
        }
        return try {
            CompletableFuture.supplyAsync(::readResult).get(timeout.toMillis(), TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            throw ClaudeChatException("TIMEOUT")
        } catch (_: ExecutionException) {
            throw ClaudeChatException("PROCESS_EXITED")
        }
    }

    override fun isAlive(): Boolean = process.isAlive

    override fun stop() {
        process.destroyTree()
    }

    /** The first `result` event on stdout; throws when stdout ends first. */
    private fun readResult(): ClaudeResult =
        generateSequence(stdout::readLine).firstNotNullOfOrNull(ClaudeStreamJson::result)
            ?: throw IOException("Claude Code CLI exited before the turn's result")
}
