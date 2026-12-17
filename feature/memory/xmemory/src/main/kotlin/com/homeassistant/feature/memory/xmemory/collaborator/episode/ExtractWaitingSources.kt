package com.homeassistant.feature.memory.xmemory.collaborator.episode

import com.homeassistant.feature.memory.api.port.inbound.SourceMemorizationOutcome
import com.homeassistant.feature.memory.api.port.inbound.SourceMemorizationResult
import com.homeassistant.feature.memory.xmemory.collaborator.reason
import com.homeassistant.feature.memory.xmemory.domain.source.MemorySource
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionClaim
import com.homeassistant.feature.memory.xmemory.port.outbound.episode.EpisodeExtractionQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.source.SourceRecordContents
import com.homeassistant.sharedkernel.RetryPolicy
import java.time.Clock
import java.util.concurrent.CancellationException

/**
 * Relays the [extractionQueue] to [extractEpisodes], one claimed source at a time, with each claimed record's content
 * read from [sourceRecords]. A failed source is recorded on its claim and never stops the others.
 */
class ExtractWaitingSources(
    private val sourceRecords: SourceRecordContents,
    private val extractionQueue: EpisodeExtractionQueue,
    private val extractEpisodes: ExtractEpisodes,
    private val clock: Clock = Clock.systemUTC(),
    private val retryPolicy: RetryPolicy = RetryPolicy.DEFAULT,
) {
    /**
     * Extracts Episodes from every source whose records were ready when the round started at [roundStartedAt], so a
     * source that fails in this round waits for the next one, and returns how each source ended.
     */
    suspend fun execute(roundStartedAt: Long): List<SourceMemorizationResult> = buildList {
        while (true) {
            val claim = claimSource(roundStartedAt) ?: break
            add(SourceMemorizationResult(claim.source, extract(claim)))
        }
    }

    /** The waiting records of the next source that was ready when the round started at [roundStartedAt]. */
    private fun claimSource(roundStartedAt: Long): EpisodeExtractionClaim? =
        extractionQueue.claimNext(now = clock.millis(), window = retryPolicy.claimWindowAt(roundStartedAt))

    /** Extracts [claim]'s Episodes, memorizing every claimed record; a failure is recorded on the claim. */
    private suspend fun extract(claim: EpisodeExtractionClaim): SourceMemorizationOutcome {
        return runCatching { extractEpisodes.extract(claim.submittedBy, documentOf(claim)) }
            .fold(
                onSuccess = { SourceMemorizationOutcome.Memorized(claim.recordIds.size) },
                onFailure = { failure ->
                    if (failure is CancellationException) throw failure
                    extractionQueue.markFailed(claim.claimId, failure.reason(), clock.millis())
                    SourceMemorizationOutcome.Failed(failure.reason())
                },
            )
    }

    /** The claimed records of [claim] with their content, read from [sourceRecords]. */
    private fun documentOf(claim: EpisodeExtractionClaim): MemorySource =
        MemorySource(
            claim.source,
            sourceRecords.findByIds(claim.recordIds),
        )
}
