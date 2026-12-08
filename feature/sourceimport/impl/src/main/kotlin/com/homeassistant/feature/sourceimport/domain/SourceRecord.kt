package com.homeassistant.feature.sourceimport.domain

import com.homeassistant.sharedkernel.AccessControl

data class SourceRecord(
    val id: Int,
    val deduplicationKey: String,
    val content: String,
    val access: AccessControl,
    val reference: SourceReference? = null,
)
