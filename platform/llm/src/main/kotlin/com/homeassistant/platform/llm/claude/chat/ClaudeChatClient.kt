package com.homeassistant.platform.llm.claude.chat

import com.homeassistant.platform.llm.ChatClient
import com.homeassistant.platform.llm.ChatSendResult
import com.homeassistant.platform.llm.McpToolServer
import com.homeassistant.platform.llm.claude.cli.ClaudeCommandLine
import com.homeassistant.platform.runtime.AbstractRuntime
import com.homeassistant.platform.runtime.RuntimeState
import org.slf4j.LoggerFactory
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal class ClaudeChatException(val category: String) : RuntimeException(category)

/**
 * Keeps each chat as a persisted Claude Code session answered by one CLI process that stays up between turns, so a
 * turn does not wait for the CLI to start. A chat id is a session UUID chosen here: opening a chat starts its process
 * with `--session-id`, and a turn for a chat whose process is gone, for example after a restart, starts one that loads
 * the session's history with `--resume`. A failed turn stops its process. It accepts chats only while running; closing
 * a chat or stopping stops their processes.
 */
internal class ClaudeChatClient(
    private val config: ClaudeChatConfig,
    private val launcher: ClaudeChatProcessLauncher = SystemClaudeChatProcessLauncher,
) : AbstractRuntime(), ChatClient {
    private val log = LoggerFactory.getLogger(javaClass)
    private val processes = ConcurrentHashMap<String, ClaudeChatProcess>()
    private val activeTurns = ConcurrentHashMap.newKeySet<String>()

    override fun openChat(toolServer: McpToolServer): Result<String> = runCatching {
        if (state != RuntimeState.RUNNING) throw ClaudeChatException("NOT_RUNNING")
        UUID.randomUUID().toString().also { chatId -> processes[chatId] = launch(toolServer, "--session-id", chatId) }
    }

    override fun closeChat(chatId: String) {
        processes.remove(chatId)?.stop()
    }

    override fun onStart() = Unit

    override fun onStop() {
        processes.keys.forEach(::closeChat)
    }

    override fun send(chatId: String, prompt: String, toolServer: McpToolServer): ChatSendResult {
        if (state != RuntimeState.RUNNING) return ChatSendResult.Failed("NOT_RUNNING")
        if (!SESSION_ID_PATTERN.matches(chatId)) return ChatSendResult.Failed("INVALID_CHAT_ID")
        if (prompt.isBlank()) return ChatSendResult.Failed("EMPTY_PROMPT")
        if (!activeTurns.add(chatId)) return ChatSendResult.Busy
        return try {
            ChatSendResult.Answered(runTurn(chatId, prompt, toolServer))
        } catch (error: ClaudeChatException) {
            ChatSendResult.Failed(error.category)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            ChatSendResult.Failed("INTERRUPTED")
        } catch (_: Exception) {
            ChatSendResult.Failed("CLI_FAILURE")
        } finally {
            activeTurns.remove(chatId)
        }
    }

    /** The answer to [prompt] in chat [id]; a failed turn stops the chat's process. */
    private fun runTurn(id: String, prompt: String, toolServer: McpToolServer): String =
        try {
            answer(id, prompt, toolServer)
        } catch (error: Exception) {
            closeChat(id)
            throw error
        }

    private fun answer(id: String, prompt: String, toolServer: McpToolServer): String {
        val startedAt = System.nanoTime()
        val process = processes[id]?.takeIf(ClaudeChatProcess::isAlive) ?: resume(id, toolServer)
        val result = process.runTurn(prompt, config.timeout)
        if (result.isError) throw ClaudeChatException("TURN_FAILED")
        val answer = result.text?.trim()?.takeIf(String::isNotEmpty)
            ?: throw ClaudeChatException("EMPTY_ANSWER")
        log.info(
            "Latency stage=claude-turn result=completed model={} elapsedMs={}",
            config.model,
            (System.nanoTime() - startedAt) / 1_000_000,
        )
        return answer
    }

    /** A new process that loads session [id]'s history, in place of the chat's previous one, which is gone. */
    private fun resume(id: String, toolServer: McpToolServer): ClaudeChatProcess =
        launch(toolServer, "--resume", id).also { processes[id] = it }

    /** Starts a process for the session [sessionFlag] names as [id], whose agent may call [toolServer]'s tools. */
    private fun launch(toolServer: McpToolServer, sessionFlag: String, id: String): ClaudeChatProcess =
        launcher.launch(
            ClaudeCommandLine.headless(
                executable = config.executable,
                model = config.model,
                effort = config.effort,
                systemPromptFile = config.systemPromptFile.toString(),
                toolServer = toolServer,
            ) + listOf(sessionFlag, id),
            config.workDir,
        )

    private companion object {
        val SESSION_ID_PATTERN =
            Regex("""[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}""")
    }
}
