package com.homeassistant.app.services

import com.homeassistant.platform.runtime.AbstractRuntime
import com.homeassistant.platform.runtime.RuntimeState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApplicationRuntimesTest {
    @Test
    fun `starts runtimes in order and stops them in reverse order`() {
        val events = mutableListOf<String>()
        val runtimes = ApplicationRuntimes(
            listOf(
                RecordingRuntime("embedding", events),
                RecordingRuntime("chat", events),
                RecordingRuntime("assignment", events),
                RecordingRuntime("expiry", events),
            ),
        )

        assertFalse(runtimes.isReady)
        runtimes.start()
        assertTrue(runtimes.isReady)
        runtimes.close()

        assertEquals(
            listOf(
                "embedding.start",
                "chat.start",
                "assignment.start",
                "expiry.start",
                "expiry.stop",
                "assignment.stop",
                "chat.stop",
                "embedding.stop",
            ),
            events,
        )
        assertFalse(runtimes.isReady)
    }

    @Test
    fun `stops remaining runtimes when one fails to stop`() {
        val events = mutableListOf<String>()
        val embedding = RecordingRuntime("embedding", events)
        val runtimes = ApplicationRuntimes(
            listOf(
                embedding,
                RecordingRuntime("expiry", events, stopFailure = IllegalStateException("stop failed")),
            ),
        )
        runtimes.start()

        assertFailsWith<IllegalStateException> { runtimes.close() }

        assertEquals(
            listOf("embedding.start", "expiry.start", "expiry.stop", "embedding.stop"),
            events,
        )
        assertEquals(RuntimeState.TERMINATED, embedding.state)
    }

    private class RecordingRuntime(
        private val name: String,
        private val events: MutableList<String>,
        private val stopFailure: Throwable? = null,
    ) : AbstractRuntime() {
        override fun onStart() {
            events += "$name.start"
        }

        override fun onStop() {
            events += "$name.stop"
            stopFailure?.let { throw it }
        }
    }
}
