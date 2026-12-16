package com.homeassistant.sharedkernel

/**
 * How work claimed from a durable queue is retried: failed work is claimed again after [retryDelayMillis] until it has
 * been claimed [maxAttempts] times, and work left in progress longer than [processingLeaseMillis] is reclaimed.
 */
data class RetryPolicy(val retryDelayMillis: Long, val processingLeaseMillis: Long, val maxAttempts: Int) {
    init {
        require(retryDelayMillis >= 0) { "retryDelayMillis must not be negative" }
        require(processingLeaseMillis > 0) { "processingLeaseMillis must be positive" }
        require(maxAttempts > 0) { "maxAttempts must be positive" }
    }

    /** Which queued work may be claimed when readiness is judged at [time]. */
    fun claimWindowAt(time: Long): ClaimWindow =
        ClaimWindow(
            retryBefore = time - retryDelayMillis,
            staleProcessingBefore = time - processingLeaseMillis,
            maxAttempts = maxAttempts,
        )

    companion object {
        /** Retries a minute after a failure, reclaims work in progress for ten minutes, and gives up after five claims. */
        val DEFAULT = RetryPolicy(retryDelayMillis = 60_000L, processingLeaseMillis = 10 * 60_000L, maxAttempts = 5)
    }
}

/**
 * Which queued work may be claimed: work never claimed, work whose claim failed at or before [retryBefore] after fewer
 * than [maxAttempts] claims, and work whose claim began at or before [staleProcessingBefore].
 */
data class ClaimWindow(val retryBefore: Long, val staleProcessingBefore: Long, val maxAttempts: Int) {
    init {
        require(maxAttempts > 0) { "maxAttempts must be positive" }
    }
}
