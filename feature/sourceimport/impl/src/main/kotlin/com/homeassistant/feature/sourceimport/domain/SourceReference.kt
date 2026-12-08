package com.homeassistant.feature.sourceimport.domain

/** Persisted reference metadata; binary content remains behind the repository boundary. */
data class SourceReference(
    val id: Int,
    val fileName: String,
    val mediaType: String,
    val size: Int,
    val sha256: String,
)
