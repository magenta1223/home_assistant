package com.homeassistant.platform.notification.usecase

import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.platform.notification.port.outbound.DeliverySignal
import com.homeassistant.platform.notification.port.outbound.NotificationOutbox
import com.homeassistant.platform.notification.port.outbound.WaitingNotification
import com.homeassistant.sharedkernel.UserId
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class EnqueueNotificationsServiceTest {
    @Test
    fun `enqueued notifications are added to the outbox due now, and then delivered`() {
        val outbox = RecordingOutbox()
        val addedWhenSignaled = mutableListOf<Int>()
        val delivery = DeliverySignal { addedWhenSignaled += outbox.added.size }

        EnqueueNotificationsService(outbox, delivery, {}, CLOCK).enqueue(listOf(ASSIGNED))

        assertEquals(listOf(listOf(ASSIGNED) to NOW), outbox.added)
        assertEquals(listOf(1), addedWhenSignaled)
    }

    @Test
    fun `the open pages of every recipient are told of the new notifications`() {
        val told = mutableListOf<Set<UserId>>()
        val assignedToAnother = ASSIGNED.copy(recipient = UserId("donghoon"))

        EnqueueNotificationsService(RecordingOutbox(), {}, { told += it }, CLOCK)
            .enqueue(listOf(ASSIGNED, assignedToAnother))

        assertEquals(listOf(setOf(ASSIGNED.recipient, assignedToAnother.recipient)), told)
    }

    /** Records what was added; nothing is ever waiting. */
    private class RecordingOutbox : NotificationOutbox {
        val added = mutableListOf<Pair<List<Notification>, Instant>>()

        override fun add(notifications: List<Notification>, now: Instant) {
            added += notifications to now
        }

        override fun findWaiting(now: Instant, limit: Int): List<WaitingNotification> = emptyList()
        override fun remove(id: Long) = error("unused")
        override fun markFailed(id: Long, error: String, retryAt: Instant) = error("unused")
        override fun markAbandoned(id: Long, error: String) = error("unused")
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-12-12T00:00:00Z")
        val CLOCK: Clock = Clock.fixed(NOW, ZoneOffset.UTC)
        val ASSIGNED = Notification(UserId("seungmin"), "할 일이 맡겨졌어요", "분리수거", "/todo?id=todo-1")
    }
}
