package com.homeassistant.feature.sourceimport.api.domain

import com.homeassistant.sharedkernel.AccessControl
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/**
 * The stored record [id] of [source], which [submittedBy] submitted in [household]: its [content], who may read it as
 * [access], and when it came to be as [recordedAt] in epoch milliseconds.
 */
data class StoredSourceRecord(
    val id: Int,
    val source: SourceDescriptor,
    val submittedBy: UserId,
    val household: HouseholdId,
    val recordedAt: Long,
    val content: String,
    val access: AccessControl,
)
