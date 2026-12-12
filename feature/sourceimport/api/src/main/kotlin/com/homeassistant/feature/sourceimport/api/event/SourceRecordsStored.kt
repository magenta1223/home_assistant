package com.homeassistant.feature.sourceimport.api.event

import com.homeassistant.feature.sourceimport.api.domain.StoredSourceRecord

/** Source records of one completed import job were stored: the [records] the job submitted and those it interpreted. */
data class SourceRecordsStored(val records: List<StoredSourceRecord>)
