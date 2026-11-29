package com.homeassistant.feature.sourceimport.port.outbound

import com.homeassistant.domain.household.HouseholdId
import com.homeassistant.domain.access.AccessControl
import com.homeassistant.domain.identity.UserId
import com.homeassistant.domain.source.SourceDescriptor
import com.homeassistant.domain.source.SourceRecord
import com.homeassistant.domain.source.SourceRecordDraft
import com.homeassistant.domain.source.SourceReference
import com.homeassistant.domain.source.SourceReferenceDraft

/** Stores and retrieves source records while hiding the persistence mechanism. */
interface SourceRecordRepository {

    /**
     * Stores the drafts of [source] whose deduplication key is not stored yet, as submitted by [submittedBy] in
     * [household] with [access], and returns them apart from the records stored before. A record belongs to the
     * household it was submitted in for good; an earlier record keeps its first submitter and household.
     * Nothing is written when a record of [source] was stored before with a different access.
     */
    fun save(
        source: SourceDescriptor,
        records: List<SourceRecordDraft>,
        submittedBy: UserId,
        household: HouseholdId,
        access: AccessControl = AccessControl.HOUSEHOLD,
    ): SourceRecordSaveResult

    /** Stores the file of [reference] once per content hash and returns its stored metadata. */
    fun saveReference(reference: SourceReferenceDraft): SourceReference

    /** The stored file of reference [referenceId], or null when there is none. */
    fun findReferenceContent(referenceId: Int): SourceReferenceDraft?
}

/** How a [SourceRecordRepository.save] ended. */
sealed interface SourceRecordSaveResult {
    /** [newRecords] were stored now and [alreadyStoredRecords] were stored before, each in draft order. */
    data class Saved(
        val newRecords: List<SourceRecord>,
        val alreadyStoredRecords: List<SourceRecord>,
    ) : SourceRecordSaveResult

    /** A record was stored before with [existingAccess], which differs from the submitted access; nothing was written. */
    data class AccessConflict(val existingAccess: AccessControl) : SourceRecordSaveResult
}
