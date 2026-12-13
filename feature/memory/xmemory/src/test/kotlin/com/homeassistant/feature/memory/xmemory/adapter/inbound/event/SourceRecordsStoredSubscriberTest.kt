package com.homeassistant.feature.memory.xmemory.adapter.inbound.event

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.api.domain.NewSourceRecord
import com.homeassistant.feature.memory.xmemory.adapter.inbound.event.SourceRecordsStoredSubscriber
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.StoredSourceRecord
import com.homeassistant.feature.sourceimport.api.event.SourceRecordsStored
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceRecordsStoredSubscriberTest {
    @Test
    fun `the stored records are queued with their source, submitter and recorded time`() {
        val queued = mutableListOf<List<NewSourceRecord>>()

        SourceRecordsStoredSubscriber { queued += it }.onStored(
            SourceRecordsStored(
                listOf(
                    StoredSourceRecord(
                        7, SourceDescriptor("kakao", "가족방"), MEMBER, HouseholdId("household-1"), 1_000, "message", AccessControl.HOUSEHOLD,
                    ),
                ),
            ),
        )

        assertEquals(listOf(listOf(NewSourceRecord(7, MemorySourceDescriptor("kakao", "가족방"), MEMBER, 1_000))), queued)
    }

    private companion object {
        val MEMBER = UserId("member")
    }
}
