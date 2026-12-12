package com.homeassistant.platform.runtime

import kotlin.test.Test
import kotlin.test.assertEquals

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

    /** Counts its rounds and does [work] in each. */
    private class CountingWorker(private val work: () -> Unit) : ScheduledWorker("counting", intervalSeconds = 60) {
        var runs = 0

        override fun execute() {
            runs++
            work()
        }
    }
}
