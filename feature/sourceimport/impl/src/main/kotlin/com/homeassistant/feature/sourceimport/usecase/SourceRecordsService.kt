package com.homeassistant.feature.sourceimport.usecase

import com.homeassistant.feature.sourceimport.api.domain.StoredSourceRecord
import com.homeassistant.feature.sourceimport.api.port.inbound.SourceRecords
import com.homeassistant.feature.sourceimport.port.outbound.SourceRecordRepository

/** Reads the source records stored in [records]. */
class SourceRecordsService(private val records: SourceRecordRepository) : SourceRecords {
    override fun findByIds(ids: Collection<Int>): List<StoredSourceRecord> = records.findByIds(ids)
}
