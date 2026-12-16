package com.homeassistant.feature.memory.xmemory.adapter.outbound.source

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.feature.sourceimport.api.domain.SourceDescriptor
import com.homeassistant.feature.sourceimport.api.domain.StoredSourceRecord
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceRecords
import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceImportRecordContentsTest {
    @Test
    fun `stored records are read with their content, access, household, source, submitter and recorded time`() {
        val restricted = AccessControl.restricted(listOf(UserId("member")))
        val sourceRecords = object : SourceRecords {
            override fun findByIds(ids: Collection<Int>) = ids.map {
                StoredSourceRecord(it, SourceDescriptor("test", "chat"), UserId("member"), HOUSEHOLD, 1_000, "message $it", restricted)
            }
        }

        assertEquals(
            listOf(
                MemorySourceRecord(3, "message 3", restricted, HOUSEHOLD, MemorySourceDescriptor("test", "chat"), UserId("member"), 1_000),
            ),
            SourceImportRecordContents(sourceRecords).findByIds(listOf(3)),
        )
    }

    private companion object {
        val HOUSEHOLD = HouseholdId("household-1")
    }
}
