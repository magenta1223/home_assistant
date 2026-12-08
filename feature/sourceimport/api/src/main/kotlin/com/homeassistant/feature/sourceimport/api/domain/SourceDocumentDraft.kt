package com.homeassistant.feature.sourceimport.api.domain

data class SourceDocumentDraft(
    val source: SourceDescriptor,
    val records: List<SourceRecordDraft>,
    val reference: SourceReferenceDraft? = null,
)
