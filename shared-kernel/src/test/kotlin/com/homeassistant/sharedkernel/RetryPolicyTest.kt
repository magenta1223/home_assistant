package com.homeassistant.sharedkernel

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RetryPolicyTest {
    @Test
    fun `the claim window at a time looks back by the retry delay and the processing lease`() {
        val policy = RetryPolicy(retryDelayMillis = 1_000, processingLeaseMillis = 5_000, maxAttempts = 3)

        assertEquals(ClaimWindow(retryBefore = 9_000, staleProcessingBefore = 5_000, maxAttempts = 3), policy.claimWindowAt(10_000))
    }

    @Test
    fun `a policy that could never claim or never reclaim work is rejected`() {
        assertFailsWith<IllegalArgumentException> { RetryPolicy(retryDelayMillis = -1, processingLeaseMillis = 1, maxAttempts = 1) }
        assertFailsWith<IllegalArgumentException> { RetryPolicy(retryDelayMillis = 0, processingLeaseMillis = 0, maxAttempts = 1) }
        assertFailsWith<IllegalArgumentException> { RetryPolicy(retryDelayMillis = 0, processingLeaseMillis = 1, maxAttempts = 0) }
    }
}
