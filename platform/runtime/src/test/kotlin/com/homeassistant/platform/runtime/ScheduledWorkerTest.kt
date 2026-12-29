package com.homeassistant.platform.runtime

import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScheduledWorkerTest {
    @Test
    fun `a round runs the work once`() {
        val worker = CountingWorker { }

        worker.runRound()

        assertEquals(1, worker.runs)
    }

    @Test
    fun `a failing round is contained`() {
        CountingWorker { error("store unavailable") }.runRound()
    }

    @Test
    fun `a running worker asked to run soon does not wait for its interval`() {
        val rounds = Semaphore(0)
        val worker = CountingWorker(rounds::release)
        worker.start()
        try {
            assertTrue(rounds.tryAcquire(10, TimeUnit.SECONDS))

            worker.runSoon()

            assertTrue(rounds.tryAcquire(10, TimeUnit.SECONDS))
        } finally {
            worker.stop()
        }
    }

    @Test
    fun `a worker that is not running is not run soon`() {
        val rounds = Semaphore(0)
        val worker = CountingWorker(rounds::release)

        worker.runSoon()
        worker.stop()
        worker.runSoon()

        assertFalse(rounds.tryAcquire(200, TimeUnit.MILLISECONDS))
    }

    /** Counts its rounds and does [work] in each. */
    private class CountingWorker(private val work: () -> Unit) : ScheduledWorker("counting", intervalSeconds = 60) {
        var runs = 0

        override fun execute() {
            runs++
            work()
        }
    }
}
