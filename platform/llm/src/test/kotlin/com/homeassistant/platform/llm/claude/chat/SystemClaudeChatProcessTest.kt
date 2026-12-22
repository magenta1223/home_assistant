package com.homeassistant.platform.llm.claude.chat

import com.homeassistant.platform.llm.ChatSendResult
import com.homeassistant.platform.llm.McpToolServer
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Runs chat processes as real OS processes: [FakeClaudeCli] in a child JVM. */
class SystemClaudeChatProcessTest {
    private val workingDirectory: Path = Files.createTempDirectory("claude-chat-process-test")
    private val launched = mutableListOf<ClaudeChatProcess>()

    @AfterTest
    fun cleanUp() {
        launched.forEach(ClaudeChatProcess::stop)
        Files.walk(workingDirectory).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
    }

    @Test
    fun `the same running process answers every turn with its result`() {
        val process = launch()

        assertEquals("answer", process.runTurn("one", TIMEOUT).text)
        assertEquals("answer", process.runTurn("two", TIMEOUT).text)
        assertTrue(process.isAlive())
    }

    @Test
    fun `a turn without a result within its timeout fails`() {
        val failure = assertFailsWith<ClaudeChatException> { launch().runTurn("hang", Duration.ofSeconds(1)) }

        assertEquals("TIMEOUT", failure.category)
    }

    @Test
    fun `the client stops a process whose turn timed out`() {
        val config = ClaudeChatConfig.local(Duration.ofSeconds(1), "claude-test", workingDirectory)
        val client = ClaudeChatClient(config) { _, directory -> launch(directory) }.also(ClaudeChatClient::start)
        val chatId = client.openChat(TOOL_SERVER).getOrThrow()

        assertEquals(ChatSendResult.Failed("TIMEOUT"), client.send(chatId, "hang", TOOL_SERVER))

        assertFalse(launched.single().isAlive())
    }

    @Test
    fun `a process that exits during a turn fails the turn`() {
        val process = launch()

        val failure = assertFailsWith<ClaudeChatException> { process.runTurn("exit", TIMEOUT) }

        assertEquals("PROCESS_EXITED", failure.category)
        assertTrue(waitUntil { !process.isAlive() })
    }

    @Test
    fun `a process that exits between turns is no longer alive`() {
        val process = launch()

        process.runTurn("last", TIMEOUT)

        assertTrue(waitUntil { !process.isAlive() })
    }

    private fun launch(directory: Path = workingDirectory): ClaudeChatProcess =
        SystemClaudeChatProcessLauncher.launch(fakeCliCommand(), directory).also { launched += it }

    private fun waitUntil(condition: () -> Boolean): Boolean {
        val deadline = System.nanoTime() + TIMEOUT.toNanos()
        while (System.nanoTime() < deadline) {
            if (condition()) return true
            Thread.sleep(20)
        }
        return condition()
    }

    private fun fakeCliCommand(): List<String> = listOf(
        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
        "-cp",
        System.getProperty("java.class.path"),
        FakeClaudeCli::class.java.name,
    )

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(10)
        val TOOL_SERVER = McpToolServer("home", "http://127.0.0.1:8080/mcp", "chat-token")
    }
}
