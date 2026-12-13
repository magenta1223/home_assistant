package com.homeassistant.feature.memory.xmemory.adapter.inbound.scheduler

import com.homeassistant.feature.memory.api.port.inbound.MemoryUpdateResult
import com.homeassistant.feature.memory.api.port.inbound.UpdateMemory
import com.homeassistant.feature.memory.xmemory.adapter.inbound.UpdateMemoryWorker
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals

class UpdateMemoryWorkerTest {
    @Test
    fun `a started worker updates the hierarchy with the batch size`() {
        val batches = ArrayBlockingQueue<Int>(10)
        val worker = UpdateMemoryWorker(UpdateMemory { batches += it; MemoryUpdateResult.Skipped }, batchSize = 7)

        worker.start()
        try {
            assertEquals(7, batches.poll(5, TimeUnit.SECONDS))
        } finally {
            worker.stop()
        }
    }
}
