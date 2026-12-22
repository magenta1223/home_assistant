package com.homeassistant.platform.llm.claude.chat

/**
 * Stands in for the Claude Code CLI in a child JVM: answers each stream-json user message on stdin with an assistant
 * line and a `result` event. A message containing `hang` is never answered, `exit` ends the process without a result,
 * and `last` is answered before the process ends.
 */
object FakeClaudeCli {
    @JvmStatic
    fun main(args: Array<String>) {
        generateSequence(::readLine).forEach { message ->
            when {
                "hang" in message -> Thread.sleep(Long.MAX_VALUE)
                "exit" in message -> return
                else -> answer()
            }
            if ("last" in message) return
        }
    }

    private fun answer() {
        println("""{"type":"assistant"}""")
        println("""{"type":"result","is_error":false,"result":"answer"}""")
        System.out.flush()
    }
}
