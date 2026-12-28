package com.homeassistant.app.services

import com.homeassistant.platform.runtime.AbstractRuntime
import com.homeassistant.platform.runtime.RuntimeState
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApplicationServicesTest {
    @Test
    fun `starts runtimes in order and stops them in reverse order`() {
        val events = mutableListOf<String>()
        val services = ApplicationServices(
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
            runtimes = listOf(
                RecordingRuntime("embedding", events),
                RecordingRuntime("chat", events),
                RecordingRuntime("assignment", events),
                RecordingRuntime("expiry", events),
            ),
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
        val services = ApplicationServices(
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
            runtimes = listOf(
                embedding,
                RecordingRuntime("expiry", events, stopFailure = IllegalStateException("stop failed")),
            ),
        )
        services.start()

        assertFailsWith<IllegalStateException> { services.close() }

        assertEquals(
            listOf("embedding.start", "expiry.start", "expiry.stop", "embedding.stop"),
            events,
        )
        assertEquals(RuntimeState.TERMINATED, embedding.state)
    }

    /** An implementation of [T] whose every call fails; the runtimes under test never call it. */
    private inline fun <reified T : Any> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            error("unused: ${method.name}")
        } as T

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
