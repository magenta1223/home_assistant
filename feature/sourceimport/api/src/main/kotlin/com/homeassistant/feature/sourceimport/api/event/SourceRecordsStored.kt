package com.homeassistant.feature.sourceimport.api.event

/**
 * Source records of one completed import job were stored: [recordIds] are the records the job submitted and those it
 * interpreted. A subscriber reads what it needs of them through `SourceRecords`.
 */
data class SourceRecordsStored(val recordIds: List<Int>)
