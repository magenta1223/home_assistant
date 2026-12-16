package com.homeassistant.feature.memory.xmemory.adapter.inbound.event

import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStored
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceRecordsStoredSubscriberTest {
    @Test
    fun `the stored records are queued for Episode extraction`() {
        val queued = mutableListOf<List<Int>>()

        SourceRecordsStoredSubscriber { queued += it }.onStored(SourceRecordsStored(listOf(7, 8)))

        assertEquals(listOf(listOf(7, 8)), queued)
    }
}
