package com.homeassistant.app.services

import com.homeassistant.app.unused
import com.homeassistant.platform.runtime.AbstractRuntime
import com.homeassistant.platform.runtime.Runtime
import com.homeassistant.platform.runtime.RuntimeState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApplicationServicesTest {
    @Test
    fun `starts runtimes in order and stops them in reverse order`() {
        val events = mutableListOf<String>()
        val services = servicesWith(
            RecordingRuntime("embedding", events),
            RecordingRuntime("chat", events),
            RecordingRuntime("assignment", events),
            RecordingRuntime("expiry", events),
        )

        assertFalse(services.isReady)
        services.start()
        assertTrue(services.isReady)
        services.close()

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
        assertFalse(services.isReady)
    }

    @Test
    fun `stops remaining runtimes when one fails to stop`() {
        val events = mutableListOf<String>()
        val embedding = RecordingRuntime("embedding", events)
        val services = servicesWith(
            embedding,
            RecordingRuntime("expiry", events, stopFailure = IllegalStateException("stop failed")),
        )
        services.start()

        assertFailsWith<IllegalStateException> { services.close() }

        assertEquals(
            listOf("embedding.start", "expiry.start", "expiry.stop", "embedding.stop"),
            events,
        )
        assertEquals(RuntimeState.TERMINATED, embedding.state)
    }

    /** Services managing [runtimes], in the order given; the runtimes never reach a use case. */
    private fun servicesWith(vararg runtimes: Runtime) = ApplicationServices(
        sourceImport = unused(),
        householdMemberships = unused(),
        importBacklog = unused(),
        authentication = unused(),
        chat = unused(),
        importFinanceTransactions = unused(),
        findMonthlySpending = unused(),
        findMonthlyRoutingFlow = unused(),
        paymentMethodSettings = unused(),
        routingAccounts = unused(),
        households = unused(),
        contextAccess = unused(),
        searchMemory = unused(),
        findTransactions = unused(),
        todos = unused(),
        nudgeTodo = unused(),
        pushSubscriptions = unused(),
        runtimes = runtimes.asList(),
    )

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
