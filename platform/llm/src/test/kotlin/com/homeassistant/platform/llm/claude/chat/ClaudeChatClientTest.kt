package com.homeassistant.platform.llm.claude.chat

import com.homeassistant.platform.llm.ChatSendResult
import com.homeassistant.platform.llm.McpToolServer
import com.homeassistant.platform.llm.claude.cli.ClaudeResult
import com.homeassistant.platform.llm.claude.cli.ClaudeStreamJson
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.io.path.readText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ClaudeChatClientTest {
    private val temporaryDirectory: Path = Files.createTempDirectory("claude-conversation-test")

    @AfterTest
    fun cleanUp() {
        Files.walk(temporaryDirectory).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
    }

    @Test
    fun `opening a chat starts its session's process, which answers every turn`() {
        val launcher = RecordingLauncher()
        val client = client(launcher)
        val chatId = client.openChat(TOOL_SERVER).getOrThrow()

        assertEquals(ChatSendResult.Answered("first"), client.send(chatId, "hello", TOOL_SERVER))
        assertEquals(ChatSendResult.Answered("first"), client.send(chatId, "again", TOOL_SERVER))

        val command = launcher.commands.single()
        assertEquals(chatId, command.after("--session-id"))
        assertTrue(command.after("--mcp-config").contains("Bearer chat-token"))
        assertEquals(config().workDir, launcher.workingDirectories.single())
        assertTrue(Path.of(command.after("--system-prompt-file")).readText().isNotBlank())
        assertEquals(listOf("hello", "again"), launcher.processes.single().prompts)
    }

    @Test
    fun `a chat this client holds no process for is resumed with the turn's tool server`() {
        val launcher = RecordingLauncher()
        val restored = "3f2b8c1e-6a4d-4e2f-9b1a-7c5d3e2f1a0b"

        client(launcher).send(restored, "hello", TURN_TOOL_SERVER)

        val command = launcher.commands.single()
        assertEquals(restored, command.after("--resume"))
        assertTrue(command.after("--mcp-config").contains("Bearer turn-token"))
    }

    @Test
    fun `a chat whose process died before the turn is resumed in a new process`() {
        val launcher = RecordingLauncher()
        val client = client(launcher)
        val chatId = client.openChat(TOOL_SERVER).getOrThrow()
        launcher.processes.single().alive = false

        assertEquals(ChatSendResult.Answered("first"), client.send(chatId, "hello", TURN_TOOL_SERVER))

        assertEquals(chatId, launcher.commands[1].after("--resume"))
        assertTrue(launcher.processes[0].prompts.isEmpty())
        assertEquals(listOf("hello"), launcher.processes[1].prompts)
    }

    @Test
    fun `a failed turn stops its process and is not sent again`() {
        val launcher = RecordingLauncher(stdout = { throw ClaudeChatException("TIMEOUT") })
        val client = client(launcher)
        val chatId = client.openChat(TOOL_SERVER).getOrThrow()

        assertEquals(ChatSendResult.Failed("TIMEOUT"), client.send(chatId, "hello", TOOL_SERVER))

        assertFalse(launcher.processes.single().alive)
        assertEquals(listOf("hello"), launcher.processes.single().prompts)
    }

    @Test
    fun `closing a chat or stopping the client stops the chat processes`() {
        val launcher = RecordingLauncher()
        val client = client(launcher)
        val closed = client.openChat(TOOL_SERVER).getOrThrow()
        client.openChat(TOOL_SERVER).getOrThrow()

        client.closeChat(closed)
        assertFalse(launcher.processes[0].alive)
        assertTrue(launcher.processes[1].alive)

        client.stop()
        assertFalse(launcher.processes[1].alive)
    }

    @Test
    fun `invalid requests and failed results are reported by category`() {
        val launcher = RecordingLauncher(stdout = { """{"type":"result","is_error":true}""" })
        val client = client(launcher)
        val chatId = client.openChat(TOOL_SERVER).getOrThrow()

        assertEquals(ChatSendResult.Failed("INVALID_CHAT_ID"), client.send("not-a-uuid", "hi", TOOL_SERVER))
        assertEquals(ChatSendResult.Failed("EMPTY_PROMPT"), client.send(chatId, " ", TOOL_SERVER))
        assertEquals(ChatSendResult.Failed("TURN_FAILED"), client.send(chatId, "hi", TOOL_SERVER))
        launcher.stdout = { """{"type":"result","is_error":false,"result":" "}""" }
        assertEquals(ChatSendResult.Failed("EMPTY_ANSWER"), client.send(chatId, "hi", TOOL_SERVER))
        client.stop()
        assertEquals(ChatSendResult.Failed("NOT_RUNNING"), client.send(chatId, "hi", TOOL_SERVER))
        assertTrue(client.openChat(TOOL_SERVER).isFailure)
    }

    @Test
    fun `a chat refuses a turn as busy while answering one, and the answer goes on`() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val launcher = RecordingLauncher(stdout = {
            entered.countDown()
            release.await(5, TimeUnit.SECONDS)
            ANSWER
        })
        val client = client(launcher)
        val chatId = client.openChat(TOOL_SERVER).getOrThrow()
        val first = CompletableFuture.supplyAsync { client.send(chatId, "first", TOOL_SERVER) }

        assertTrue(entered.await(5, TimeUnit.SECONDS))
        assertEquals(ChatSendResult.Busy, client.send(chatId, "second", TOOL_SERVER))
        release.countDown()

        assertEquals(ChatSendResult.Answered("first"), first.get(5, TimeUnit.SECONDS))
        assertTrue(launcher.processes.single().alive)
    }

    private fun config() = ClaudeChatConfig.local(Duration.ofSeconds(5), "claude-test", temporaryDirectory)

    private fun client(launcher: ClaudeChatProcessLauncher) =
        ClaudeChatClient(config(), launcher).also(ClaudeChatClient::start)

    private fun List<String>.after(flag: String): String = this[indexOf(flag) + 1]

    /** Starts [RecordingProcess]es whose turns all end with the `result` event [stdout] returns. */
    private class RecordingLauncher(var stdout: () -> String = { ANSWER }) : ClaudeChatProcessLauncher {
        val commands = mutableListOf<List<String>>()
        val workingDirectories = mutableListOf<Path>()
        val processes = mutableListOf<RecordingProcess>()

        override fun launch(command: List<String>, workingDirectory: Path): ClaudeChatProcess {
            commands.add(command)
            workingDirectories.add(workingDirectory)
            return RecordingProcess { stdout() }.also { processes += it }
        }
    }

    /** Records the prompts it was sent and answers each with the `result` event [stdout] returns. */
    private class RecordingProcess(private val stdout: () -> String) : ClaudeChatProcess {
        val prompts = mutableListOf<String>()
        var alive = true

        override fun runTurn(prompt: String, timeout: Duration): ClaudeResult {
            prompts += prompt
            return assertNotNull(ClaudeStreamJson.result(stdout()))
        }

        override fun isAlive(): Boolean = alive

        override fun stop() {
            alive = false
        }
    }

    private companion object {
        const val ANSWER = """{"type":"result","is_error":false,"result":" first "}"""
        val TOOL_SERVER = McpToolServer("home", "http://127.0.0.1:8080/mcp", "chat-token")
        val TURN_TOOL_SERVER = McpToolServer("home", "http://127.0.0.1:8080/mcp", "turn-token")
    }
}
