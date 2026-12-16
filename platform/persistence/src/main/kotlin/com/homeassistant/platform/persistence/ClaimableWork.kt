package com.homeassistant.platform.persistence

import com.homeassistant.sharedkernel.ClaimWindow
import org.jetbrains.exposed.sql.Column
import org.jetbrains.exposed.sql.Op
import org.jetbrains.exposed.sql.SqlExpressionBuilder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.or

/**
 * Whether a queued row may be claimed in [window], judged from its [status] (PENDING, PROCESSING or FAILED), when the
 * status was last changed ([updatedAt]) and how many times it was claimed ([attempts]).
 */
fun claimable(
    status: Column<String>,
    updatedAt: Column<Long>,
    attempts: Column<Int>,
    window: ClaimWindow
): Op<Boolean> =
    SqlExpressionBuilder.run {
        (status eq PENDING) or
                ((status eq FAILED) and (updatedAt lessEq window.retryBefore) and (attempts less window.maxAttempts)) or
                ((status eq PROCESSING) and (updatedAt lessEq window.staleProcessingBefore))
    }

/** The part of a claim's [error] that is stored with the failed work. */
fun failureReason(error: String): String = error.take(MAX_FAILURE_REASON_LENGTH)

private const val PENDING = "PENDING"
private const val PROCESSING = "PROCESSING"
private const val FAILED = "FAILED"
private const val MAX_FAILURE_REASON_LENGTH = 2_000
