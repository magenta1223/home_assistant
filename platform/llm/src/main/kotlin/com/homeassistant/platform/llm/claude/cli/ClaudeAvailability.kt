package com.homeassistant.platform.llm.claude.cli

import java.io.BufferedReader
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Checks that the Claude Code CLI can be started. It does not check the login. */
internal object ClaudeAvailability {
    /** Throws [IllegalStateException] saying why when [executable] cannot be started as the Claude Code CLI. */
    fun verify(executable: String) {
        val process = try {
            ProcessBuilder(executable, "--version").redirectErrorStream(true).start()
        } catch (error: IOException) {
            throw IllegalStateException("Claude Code CLI '$executable' is not installed or not on PATH", error)
        }
        if (!process.waitFor(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("'$executable --version' did not finish within $PROBE_TIMEOUT_SECONDS seconds")
        }
        val output = process.inputStream.bufferedReader().use(BufferedReader::readText)
        check(process.exitValue() == 0 && output.contains("(Claude Code)")) {
            "'$executable --version' did not report the Claude Code CLI (exit ${process.exitValue()}): ${output.trim()}"
        }
    }

    private const val PROBE_TIMEOUT_SECONDS = 30L
}
