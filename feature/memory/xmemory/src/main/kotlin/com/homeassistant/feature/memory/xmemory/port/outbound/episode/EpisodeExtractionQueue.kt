package com.homeassistant.feature.memory.xmemory.port.outbound.episode

import com.homeassistant.feature.memory.api.domain.MemorySourceDescriptor
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySourceRecord
import com.homeassistant.sharedkernel.ClaimWindow
import com.homeassistant.sharedkernel.UserId

/**
 * The records [recordIds] of [source] that [submittedBy] submitted and xMemory has not extracted Episodes from yet, in
 * recorded order. [claimId] fences the claim: once another claim takes the records, this one can no longer fail them.
 */
data class EpisodeExtractionClaim(
    val claimId: String,
    val submittedBy: UserId,
    val source: MemorySourceDescriptor,
    val recordIds: List<Int>,
)

/**
 * Source records waiting for xMemory to extract Episodes from them, kept with their source, submitter and recorded
 * time. A record leaves the queue when [markExtracted] records that its Episodes were stored. Every condition
 * is applied by the storage, so no caller filters what it has already read.
 */
interface EpisodeExtractionQueue {
    /** Queues [records] as never claimed, as of [now]; a record queued before is kept as it is. */
    fun addNew(records: List<MemorySourceRecord>, now: Long)

    /**
     * Claims every ready record of the source and submitter whose ready record was recorded first, and increments each
     * record's attempt count; returns null when no record is ready. A record is ready when it may be claimed in [window].
     */
    fun claimNext(now: Long, window: ClaimWindow): EpisodeExtractionClaim?

    /** Takes [recordIds] off the queue as of [now], since the Episodes extracted from them were stored. */
    fun markExtracted(recordIds: List<Int>, now: Long)

    /** Records [error] on the records of claim [claimId]; returns true only when that claim still held them. */
    fun markFailed(claimId: String, error: String, now: Long): Boolean
}
