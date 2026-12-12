package com.homeassistant.feature.sourceimport.api.port.inbound

import com.homeassistant.feature.sourceimport.api.domain.StoredSourceRecord

/** Reads the stored source records for the modules that build on them. */
interface SourceRecords {
    /** The stored records among [ids], the earliest recorded first. */
    fun findByIds(ids: Collection<Int>): List<StoredSourceRecord>
}
