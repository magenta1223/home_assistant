package com.homeassistant.feature.memory.xmemory.adapter.outbound.source

import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.feature.memory.xmemory.port.outbound.source.SourceRecordContents
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceRecords

/** Reads source record content from sourceimport's [sourceRecords]. */
class SourceImportRecordContents(private val sourceRecords: SourceRecords) : SourceRecordContents {
    override fun findByIds(ids: Collection<Int>): List<MemorySourceRecord> =
        sourceRecords.findByIds(ids).map { MemorySourceRecord(it.id, it.content, it.access, it.household) }
}
