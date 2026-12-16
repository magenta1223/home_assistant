package com.homeassistant.feature.memory.xmemory.port.outbound.source

import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord

/** Where xMemory reads the source records it works from, with their content. */
interface SourceRecordContents {
    /** The stored records among [ids], the earliest recorded first. */
    fun findByIds(ids: Collection<Int>): List<MemorySourceRecord>
}
