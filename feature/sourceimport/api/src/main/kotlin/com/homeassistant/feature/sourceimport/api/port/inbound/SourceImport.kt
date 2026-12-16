package com.homeassistant.feature.sourceimport.api.port.inbound

import com.homeassistant.sharedkernel.UserId

/** Accepts submitted source records and reports how each submitted import is going. */
interface SourceImport {
    /** Stores the new source records and reference of [request], queues their import job and returns it. */
    fun submit(request: SourceImportRequest): SourceImportSubmissionResult

    /** The import job [jobId] when [userId] submitted it, otherwise null. */
    fun findJob(userId: UserId, jobId: Int): SourceImportJobReport?
}
