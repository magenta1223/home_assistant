package com.homeassistant.feature.memory.xmemory.collaborator.component

import com.homeassistant.feature.memory.xmemory.collaborator.reason
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentQueue
import com.homeassistant.feature.memory.xmemory.port.outbound.component.ComponentAssignmentTask
import com.homeassistant.feature.memory.xmemory.port.outbound.component.PendingEpisode
import com.homeassistant.feature.memory.xmemory.port.outbound.source.SourceRecordContents
import com.homeassistant.sharedkernel.RetryPolicy
import org.slf4j.LoggerFactory
import java.time.Clock
import java.util.concurrent.CancellationException

/**
 * Relays the [assignmentQueue] to [assignEpisode], with the messages each Episode was written from read from
 * [sourceRecords]. A failed Episode is recorded on the queue, logged, and never stops the others.
 */
class AssignWaitingEpisodes(
    private val sourceRecords: SourceRecordContents,
    private val assignmentQueue: ComponentAssignmentQueue,
    private val assignEpisode: AssignEpisodeToComponents,
    private val clock: Clock = Clock.systemUTC(),
    private val retryPolicy: RetryPolicy = RetryPolicy.DEFAULT,
) {
    /** True when Episodes can be assigned now. */
    fun isReady(): Boolean = assignEpisode.isReady()

    /**
     * Assigns claimed Episodes [batchSize] at a time until none is ready. Readiness is judged at [roundStartedAt], so an
     * Episode that fails in this round waits for the next one.
     */
    fun execute(batchSize: Int, roundStartedAt: Long) {
        generateSequence { claimReady(batchSize, roundStartedAt) }
            .takeWhile { it.isNotEmpty() }
            .flatten()
            .forEach(::assign)
    }

    /** Up to [batchSize] Episodes that were ready when the round started at [roundStartedAt]. */
    private fun claimReady(batchSize: Int, roundStartedAt: Long): List<ComponentAssignmentTask> =
        assignmentQueue.claimReady(
            limit = batchSize,
            now = clock.millis(),
            window = retryPolicy.claimWindowAt(roundStartedAt),
        )

    /** Assigns [task]'s Episode and records the outcome in the queue; a failure is also logged. */
    private fun assign(task: ComponentAssignmentTask) {
        runCatching { assignEpisode.assign(pendingEpisodeOf(task)) }
            .fold(
                onSuccess = { assignmentQueue.markCompleted(task.taskId, task.attempt, clock.millis()) },
                onFailure = { failure ->
                    if (failure is CancellationException) throw failure
                    log.warn("Episode {} was not assigned to Components: {}", task.episode.id, failure.reason())
                    assignmentQueue.markFailed(task.taskId, task.attempt, failure.reason(), clock.millis())
                },
            )
    }

    /** [task]'s Episode with the messages it was written from, read from [sourceRecords], the earliest first. */
    private fun pendingEpisodeOf(task: ComponentAssignmentTask): PendingEpisode =
        PendingEpisode(
            id = task.episode.id,
            title = task.episode.title,
            content = task.episode.content,
            access = task.episode.access,
            household = task.household,
            messages = sourceRecords.findByIds(task.episode.evidenceRefs).map { it.content },
        )

    private companion object {
        private val log = LoggerFactory.getLogger(AssignWaitingEpisodes::class.java)
    }
}
