package com.homeassistant.feature.memory.xmemory.adapter.outbound.source

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.feature.memory.xmemory.port.outbound.source.SourceRecordContents
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceRecords

/** Reads source records from sourceimport's [sourceRecords]. */
class SourceImportRecordContents(private val sourceRecords: SourceRecords) : SourceRecordContents {
    override fun findByIds(ids: Collection<Int>): List<MemorySourceRecord> =
        sourceRecords.findByIds(ids).map {
            MemorySourceRecord(
                id = it.id,
                content = it.content,
                access = it.access,
                household = it.household,
                source = MemorySourceDescriptor(it.source.type, it.source.name),
                submittedBy = it.submittedBy,
                recordedAt = it.recordedAt,
            )
        }
}
